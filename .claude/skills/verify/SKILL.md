---
name: verify
description: Run every check of the MyPB apps (iOS package + simulator, Android core + debug build) and report pass/fail. Use after changing code in ios/ or android/, before proposing a commit.
---
Read-only: never edits files, never commits. Run the steps in order and report each result; on failure show the failing test or compiler error, not the whole log.

1. `cd ios && xcodegen` (only if ios/project.yml changed since the last generation)
2. `cd ios/Packages/MyPBKit && swift test` → count passed / failed
3. `cd ios && xcodebuild -scheme MyPB -destination 'platform=iOS Simulator,name=iPhone 17' test` → "TEST SUCCEEDED" or the errors
4. Android, with JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home":
   - `./gradlew :core:test` → read android/core/build/test-results/test/*.xml for counts (gradle -q prints nothing on success)
   - `./gradlew :app:assembleDebug`

Skip the platform the user names as out of scope. Summary: one line per step, then what failed and where (file:line).
