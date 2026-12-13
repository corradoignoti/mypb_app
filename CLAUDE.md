# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Native mobile apps for MyPB (find nearby Italian fuel stations, compare prices). They are clients of the **existing backend in a separate repo**, https://github.com/corradoignoti/mypb (Flask API `mypb-api/app.py`, production at `https://mypb-api.fizban.net`). Feature parity with that repo's web frontend (`frontend/app.js`) is the 1.0 goal; it is the reference for behaviour and defaults.

Plan: iOS first (SwiftUI) with an Apple Watch app in the same 1.0 release, then Android (Jetpack Compose, in progress in `android/`, first version 1.1 to match iOS; Wear OS comes in a later release). UI language is Italian only. 1.0 has no ads, analytics or tracking; keep it that way (privacy labels depend on it).

## Commands

```bash
# Generate ios/MyPB.xcodeproj (gitignored) from ios/project.yml; rerun after editing project.yml
cd ios && xcodegen

# MyPBKit tests on the Mac host (fast; Swift Testing)
cd ios/Packages/MyPBKit && swift test
swift test --filter "FormattingTests/dates"          # single test (Suite/test)

# Build the app + run MyPBKit tests on a simulator (shared scheme "MyPB")
cd ios && xcodebuild -scheme MyPB -destination 'platform=iOS Simulator,name=iPhone 17' test
#   single test: add -only-testing:MyPBKitTests/FormattingTests/dates()

# App Store screenshots (live API) into docs/screenshots/<size>/; 6.3 and watch are required
ios/scripts/screenshots.sh        # or: ios/scripts/screenshots.sh 6.9 | watch

# Android (JAVA_HOME = Android Studio's JBR, e.g. "/Applications/Android Studio.app/Contents/jbr/Contents/Home")
cd android && ./gradlew :core:test                    # core tests on the host (JUnit 5, kotlin.test)
./gradlew :core:test --tests '*FormattingTests.dates'   # single test
./gradlew :app:assembleDebug                          # debug APK
./gradlew :app:installDebug                           # onto the running emulator / connected phone
./gradlew :app:bundleRelease                         # Play bundle; signed only with the upload key in ~/.gradle/gradle.properties (docs/PlayStore.md)

# Google Play assets (live API) into docs/screenshots/android/phone/ and docs/play/
android/scripts/screenshots.sh    # emulator, switched to 1080x1920 while shooting
android/scripts/play-graphics.sh  # 512px icon + 1024x500 feature graphic, via headless Chrome
```

No linter or formatter is configured. Requires Xcode 27+ and XcodeGen; Android needs Android Studio (SDK with platform 37.1).

## Architecture

- **`ios/Packages/MyPBKit`**: local Swift package holding everything that isn't UI: API models, `MyPBClient`, `NearbySearch` query params, Italian number/date formatting, "Portami qui" directions URLs. It must stay UI-free and `Sendable` because the iPhone app, the Watch app and future widgets all link it (the package declares iOS 17 / watchOS 10 / macOS 14; macOS only exists so `swift test` runs on the host).
- **`ios/project.yml`** (XcodeGen) is the source of truth for the Xcode project: targets, build settings and the shared schemes: `MyPB` (iPhone app with the Watch app embedded; its test action runs the `MyPBKitTests` package target), `MyPBWatch` (run the Watch app directly on a watch or watch simulator), `MyPBScreenshots` / `MyPBWatchScreenshots` (UI tests used only by `scripts/screenshots.sh`). `ios/MyPB.xcodeproj` is generated and gitignored; never edit it directly. `ios/MyPB/` and `ios/MyPBWatch/` are `syncedFolder`s (folder-synchronized groups), so new source files there need no regeneration. Add new targets (e.g. widgets) in `project.yml`.
- UI follows Liquid Glass, so both apps require iOS 26 / watchOS 26 (the package keeps its lower minimums). The iPhone app opens on a full-screen map with floating glass controls (origin, fuel) on top and the map/list switch plus address search in the bottom toolbar; the list is the secondary view. Use system glass (`.glass` / `.glassProminent`, `glassEffect`, `safeAreaBar`) only for floating controls, never for content rows.
- iPhone app target settings: Swift 6, `SWIFT_DEFAULT_ACTOR_ISOLATION = MainActor` (app target only, not the package), generated Info.plist (`INFOPLIST_KEY_*` build settings, e.g. the location usage string), iPhone only, bundle id `it.corradoignoti.mypb`, `DEVELOPMENT_TEAM = N2B3NFDH5K` (in `project.yml`).
- **`ios/MyPBWatch`**: watchOS 26+ app (`it.corradoignoti.mypb.watchkitapp`), embedded in the iPhone app but independent (`WKRunsIndependentlyOfCompanionApp`): own location and network. WatchConnectivity carries only its search settings (`WatchSearchSettings`: fuel and radius, via `ios/Common/WatchSettingsSync.swift`, application context both ways, the newer `changedAt` wins): they start as the iPhone's saved defaults, changing those defaults overwrites them, and the "Apple Watch" section of the iPhone's Impostazioni (shown only with the watch app installed; with a paired watch that lacks it, the section instead invites the user to install it and opens the iPhone's Watch app via `itms-watchs://`) or the watch's own fuel picker change only the watch. Scope: cheapest stations near the current position for one fuel, station detail, "Portami qui" via `MKMapItem.openInMaps`. No address search or advanced filters. It has its own `PrivacyInfo.xcprivacy` and Info.plist keys.
- **`ios/Common`**: source files compiled into both apps (e.g. `LocationProvider`). Code that isn't UI-free can't go in MyPBKit, so share it here.
- `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` are project-level in `project.yml` so the iPhone and Watch apps always match; bump the build number for every App Store Connect upload.
- **`android/`**: Gradle project (version catalog `gradle/libs.versions.toml`, AGP 9 with built-in Kotlin). `core` is a pure Kotlin/JVM module, the port of MyPBKit (same rules: UI-free, no Android APIs; OkHttp + kotlinx.serialization, models built by hand from `JsonObject` to keep the lenient parsing); its tests mirror `MyPBKitTests.swift` and read the iOS fixtures directly (test resources point at `ios/Packages/MyPBKit/Tests/MyPBKitTests/Fixtures`, no copy). `app` is the Compose + Material 3 phone app (`it.corradoignoti.mypb`, minSdk 26, phone only). `versionName` follows iOS; bump `versionCode` for every Play upload. Location uses the framework `LocationManager` (no Google Play services), asking every enabled provider at once and taking the first fix (fused may never answer without Wi-Fi/cell, GPS is slow indoors). The map is MapLibre's native `MapView` in an `AndroidView` (`nearby/StationMap.kt`): pins are bitmaps drawn by `PinRenderer` into a `SymbolLayer`, labels are switched to `name:it`. Screens use Navigation Compose with type-safe routes (`MainActivity.kt`); `NearbyViewModel` is activity-scoped so the search survives visits to the other screens. Search defaults and the onboarding version are in SharedPreferences (`settings/AppPreferences.kt`, `Onboarding.VERSION`: same rule as iOS, never bump it without the owner's say-so). Address search is `PhotonClient` in `core`: Italy bbox, no `lang` (Photon rejects `it`; the default gives local names), bias position rounded to 0.1°. Icons are Material Symbols (Rounded, filled) and brand logos are the backend SVGs, both converted to vector drawables with Android Studio's `Svg2Vector` (IP's SVG only wraps a PNG, so it's that PNG). The launcher icon is an adaptive vector rebuilt from `docs/AppIcon.svg` (`ic_launcher_background` / `ic_launcher_foreground`, also used as monochrome); change both if the icon changes. The in-app privacy policy is `info/InfoScreens.kt` (`PrivacyScreen`).
- The client is injected through SwiftUI environment (`@Environment(\.mypbClient)`, defined in `MyPBApp.swift`); tests stub the network via `MyPBClient(baseURL:transport:)`.

## API quirks the models depend on

- Backend db columns are all TEXT, so JSON types are inconsistent: coordinates are strings; `prezzo` is a **number** in `/aroundme` but a **string** in `/gestore`; `isSelf` is `"1"`/`"0"`. Models decode leniently (`decodeLossyDouble` / `decodeLossyString` in `Models.swift`) so a backend switch to proper types won't break shipped apps. Keep that tolerance.
- `/aroundme`: `prezzo` key is absent for `sort=alpha` and `null` for stations with no price for the fuel (they're returned last). `fuel` is sent only when `sort=price`, as in the web app, and always with Elettrico.
- Dates: `dtComu`/`ultimaComunicazione` are `dd/MM/yyyy HH:mm:ss` Italian local time (parsed in Europe/Rome); `dataEstrazione` may be ISO or Italian day format; `dataImportazione` is ISO 8601 UTC.
- API responses use the backend's Italian camelCase keys (`nomeImpianto`, `bandiera`…); Swift models map them to English property names via `CodingKeys`.
- Test fixtures in `Tests/MyPBKitTests/Fixtures/` are real production responses; refresh them from the live API when the backend response shape changes.
- `bandieraLogo` (on every station) names a brand logo SVG served at `/v1/logos/<file>`, or is `null`. iOS/watchOS can't render a downloaded SVG, so the apps **bundle copies** in `ios/Common/BrandLogos.xcassets` (namespace `BrandLogo`, image set = file name without `.svg`) and fall back to a coloured initial (same hue hash as the web, `BrandMark` in MyPBKit). When the backend adds a logo to `BRAND_LOGOS`, add the SVG there too and update the credit in `InfoView`.
- The apps call the `/v1/` routes (the web frontend uses the unprefixed ones) and send `limit` on `/aroundme`. Once an app version is in the stores, backend changes must stay backward compatible.
- **Price history** (`/v1/gestore/<id>/storico`, contract: https://claude.ai/artifact/4STdTAeXoVjF7KVDweVux5): `PriceHistory` in MyPBKit / `core` (`HistoryPeriod` presets `settimana|mese|anno` are rolling windows ending today, Europe/Rome; `custom` needs `dal`/`al` within the last 365 days). One series per (fuel, self/servito) with one point per day. A day without data means the price did not change: the backend carries the last recorded price (also from before the period, no day limit) and sends `dataPrezzo`, the day it comes from; `prezzo` is null only before the first known price. For older backends (no `dataPrezzo`, null on those days) the model carries prices itself within the period (`carryingForward`). Statistics come from the server and cover carried days too (`media` weighs each price by the days it held; `giorniConDati` = recorded days, `giorniCoperti` = recorded + carried). `giorniDisponibili == 0` with no series means MIMIT has no data for the period yet (e.g. the quarter in progress), not a station without prices; it may be absent on older backends. UI: the "Andamento prezzi" section of the station detail (`PriceHistorySection.swift`, `station/PriceHistory.kt`): one fuel at a time, one step line per series with the carried stretches dashed (`lineRuns`), carried prices muted in the day-by-day list, self blue / servito orange fixed per entity (validated palette, light and dark steps, same as the web app), self drawn on top. The chosen period is not persisted (privacy answers unchanged). Fixtures `storico.json` (Sept 2026, 05/09 without data, carried by the backend with `dataPrezzo`), `storico_vecchio.json` (the same range from the backend before `dataPrezzo`, null on 05/09: tests the client-side carrying) and `storico_vuoto.json` (Oct 2026, no data yet) are real production responses. Some stations report placeholder prices (e.g. 2,999 for days at a time): they are real MIMIT data and are shown as they are.
- **Elettrico** (EV charging stations, PUN data imported daily by the backend; contract: https://claude.ai/artifact/B5vwxZkoux1gijQMWFg7Ge): `fuel=Elettrico` on `/aroundme` only accepts `sort=distance` (`alpha`/`price` give 400) and rejects `self`; optional `potenza=ac|dc|hpc` (DC from 150 kW = HPC). Results have no `prezzo` but `potenzaMaxKw`; ids are `ev-<locationId>` (`Station.isChargingStation`), and `nomeImpianto` / `gestore` / `bandiera` all hold the operator (kept as sent, no `displayCase`); `provincia` is the full name. `/gestore/ev-…` has `prezzi: []` and `connettori` (`presa` OCPI code, `corrente` AC/DC, `potenzaKw`, `quanti`); its `/storico` is 404. `/status` adds optional `ricaricaAggiornataAl` (ISO UTC). The clients force `sort=distance` themselves (`effectiveSort`) and highlight the nearest station instead of the cheapest (`NearbySearchResult.highlighted`). Fixtures `aroundme_elettrico.json`, `gestore_elettrico.json`, `status_ricarica.json`. Plan, spike and decisions: `docs/Elettrico.md`.

## Constraints from earlier decisions

- Address autocomplete must **not** use Nominatim (its usage policy forbids autocomplete): iOS uses `MKLocalSearchCompleter`, Android uses Photon (komoot's public instance), which receives the typed address text: the Android privacy policy must say so.
- Maps: MapKit on iOS; on Android **MapLibre with OpenStreetMap tiles (OpenFreeMap)**, not the Google Maps SDK (no API key or billing, and it keeps the Play Data safety answer at "no data collected"); tile requests reach tiles.openfreemap.org, so the Android privacy policy must mention it, like Photon.
- No "search by idImpianto" screen; station detail opens from list/map results.
- App Store metadata, privacy-label answers and review notes live in `docs/AppStore.md`; the Play Console equivalents (listing, Data safety, content rating, signing, the mandatory closed test) in `docs/PlayStore.md`. The privacy story must agree everywhere: both `PrivacyInfo.xcprivacy` files (iPhone and Watch), the in-app `ios/MyPB/Info/PrivacyView.swift`, and the public App Store privacy policy `frontend/privacy-ios.html` in the backend repo (https://mypb.fizban.net/privacy-ios.html): "Data Not Collected", no tracking. The watch settings exchanged with the iPhone stay between the user's devices (not collected), but the privacy texts mention them. A data-handling change means updating all of them (backend via PR). Android has its own story, because Google Play counts as "collected" anything sent off the device (the server's access logs rule out the ephemeral exemption): `docs/PlayStore.md` (Data safety: precise location collected, not shared; in-app search history collected and shared with komoot/Photon), the in-app `PrivacyScreen` and `frontend/privacy-android.html` in the backend repo must agree, and Android texts must not claim "no data collected".
- App icon is rendered from `docs/AppIcon.svg` (1024px, opaque, full-bleed).

## Work in progress

- Version 1.3 (iOS build 6, Android versionCode 1) is on `main`: the "Elettrico" fuel type (EV charging points) and the Apple Watch search settings, tested on iOS; release preparation in progress, what is left is at the end of `docs/Elettrico.md`.
- "What's new" box (`WhatsNew` on iOS, `WhatsNewSheet` / `WhatsNew.VERSION` on Android): shown once, at launch, to users who saw the onboarding in an earlier version; finishing the onboarding marks it seen. Bump `WhatsNew` (not `Onboarding`) for a new box, only with the owner's say-so; screenshot scripts skip it (`-whatsNewSeenVersion 99`, `whatsNewSeenVersion` in `screenshots.sh`).
