---
name: release
description: Prepare an iOS and/or Android release of MyPB up to the store upload (versions, release notes, screenshots, privacy consistency); the user uploads and submits. Use when the user asks to prepare a version.
---
Ask first: platforms, new version name, what's in it. Then propose each change before making it.

1. Versions: iOS MARKETING_VERSION / CURRENT_PROJECT_VERSION in ios/project.yml (project-level, iPhone and Watch match; build +1 for every upload); Android versionName (= iOS) and versionCode (+1 for every Play upload) in android/app/build.gradle.kts.
2. Release notes: docs/AppStore.md "Novità di questa versione" (max 4000), docs/PlayStore.md "Note di rilascio" (max 500); Italian; review notes in AppStore.md if a new screen needs explaining.
3. Privacy: if data handling changed, the iOS story ("Data Not Collected": both PrivacyInfo.xcprivacy, PrivacyView.swift, AppStore.md labels, backend privacy-ios.html) and the Android one (PlayStore.md Data safety, PrivacyScreen, backend privacy-android.html) must agree; never claim "no data collected" on Android. Backend pages: PR, with permission.
4. Screenshots if the UI changed: ios/scripts/screenshots.sh (6.3 and watch required), android/scripts/screenshots.sh, play-graphics.sh. Live API.
5. Run the `verify` skill; Android bundle `./gradlew :app:bundleRelease` (signed with the upload key in ~/.gradle/gradle.properties).
6. Never bump Onboarding.version without the user's say-so. No commit, push, upload or submission: list what the user has to do in App Store Connect / Play Console.
