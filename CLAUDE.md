# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Native mobile apps for MyPB (find nearby Italian fuel stations, compare prices). They are clients of the **existing backend in a separate repo**, https://github.com/corradoignoti/mypb (Flask API `mypb-api/app.py`, production at `https://mypb-api.fizban.net`). Feature parity with that repo's web frontend (`frontend/app.js`) is the 1.0 goal; it is the reference for behaviour and defaults.

Plan: iOS first (SwiftUI), then Android (Jetpack Compose, `android/` is still empty), then an Apple Watch app after 1.0. UI language is Italian only. 1.0 has no ads, analytics or tracking; keep it that way (privacy labels depend on it).

## Commands

```bash
# MyPBKit tests on the Mac host (fast; Swift Testing)
cd ios/Packages/MyPBKit && swift test
swift test --filter "FormattingTests/dates"          # single test (Suite/test)

# Build the app + run MyPBKit tests on a simulator (shared scheme "MyPB")
cd ios && xcodebuild -scheme MyPB -destination 'platform=iOS Simulator,name=iPhone 17' test
#   single test: add -only-testing:MyPBKitTests/FormattingTests/dates()
```

No linter or formatter is configured. Requires Xcode 27+.

## Architecture

- **`ios/Packages/MyPBKit`**: local Swift package holding everything that isn't UI: API models, `MyPBClient`, `NearbySearch` query params, Italian number/date formatting, "Portami qui" directions URLs. It must stay UI-free and `Sendable` because the future watchOS app and widgets will link it too (the package already declares iOS 17 / watchOS 10 / macOS 14; macOS only exists so `swift test` runs on the host).
- **`ios/MyPB.xcodeproj`**: uses **folder-synchronized groups** (objectVersion 77). Files added under `ios/MyPB/` are picked up automatically; don't add PBXFileReference/PBXBuildFile entries for them. The project file was hand-written with fixed `A1B2C3D4…` object IDs; when adding targets (e.g. Watch) keep IDs unique.
- App target settings: Swift 6, `SWIFT_DEFAULT_ACTOR_ISOLATION = MainActor` (app target only, not the package), generated Info.plist (`INFOPLIST_KEY_*` build settings, e.g. the location usage string), iPhone only, bundle id `net.fizban.mypb`, `DEVELOPMENT_TEAM` left empty.
- The client is injected through SwiftUI environment (`@Environment(\.mypbClient)`, defined in `MyPBApp.swift`); tests stub the network via `MyPBClient(baseURL:transport:)`.

## API quirks the models depend on

- Backend db columns are all TEXT, so JSON types are inconsistent: coordinates are strings; `prezzo` is a **number** in `/aroundme` but a **string** in `/gestore`; `isSelf` is `"1"`/`"0"`. Models decode leniently (`decodeLossyDouble` / `decodeLossyString` in `Models.swift`) so a backend switch to proper types won't break shipped apps. Keep that tolerance.
- `/aroundme`: `prezzo` key is absent for `sort=alpha` and `null` for stations with no price for the fuel (they're returned last). `fuel` is sent only when `sort=price`, as in the web app.
- Dates: `dtComu`/`ultimaComunicazione` are `dd/MM/yyyy HH:mm:ss` Italian local time (parsed in Europe/Rome); `dataEstrazione` may be ISO or Italian day format; `dataImportazione` is ISO 8601 UTC.
- API responses use the backend's Italian camelCase keys (`nomeImpianto`, `bandiera`…); Swift models map them to English property names via `CodingKeys`.
- Test fixtures in `Tests/MyPBKitTests/Fixtures/` are real production responses; refresh them from the live API when the backend response shape changes.
- Once an app version is in the stores, backend changes must stay backward compatible (planned: `/v1/` prefix and `limit` on `/aroundme`, done in the backend repo).

## Constraints from earlier decisions

- Address autocomplete must **not** use Nominatim (its usage policy forbids autocomplete): iOS uses `MKLocalSearchCompleter`, Android will use Photon (komoot).
- Maps: MapKit on iOS, Google Maps SDK on Android.
- No "search by idImpianto" screen; station detail opens from list/map results.
- App icon is rendered from `docs/AppIcon.svg` (1024px, opaque, full-bleed).
