# MyPB app

Native mobile apps for [MyPB](https://github.com/corradoignoti/mypb): find
nearby Italian fuel stations and compare prices. They use the same backend
as the web app (`https://mypb-api.fizban.net`).

```
mypb_app/
├── ios/
│   ├── MyPB.xcodeproj         iPhone app (SwiftUI, iOS 17+); Apple Watch target later
│   ├── MyPB/                  app sources + assets (folder synced with the project)
│   └── Packages/MyPBKit/      models, API client, formatting — shared by iPhone, Watch, widgets
├── android/                   Jetpack Compose app (to do)
└── docs/                      icon source, API notes, store checklists
```

## iOS

Requirements: Xcode 27+.

```bash
open ios/MyPB.xcodeproj           # pick your Team under Signing & Capabilities to run on a device

# package tests only (fast, runs on the Mac)
cd ios/Packages/MyPBKit && swift test

# build the app + run the tests on a simulator
cd ios && xcodebuild -scheme MyPB -destination 'platform=iOS Simulator,name=iPhone 17' test
```

- Bundle id: `net.fizban.mypb`. iPhone only for 1.0, Italian UI.
- Swift 6 language mode, main-actor default isolation in the app target.
  `MyPBKit` is UI-free and `Sendable` so the Watch app and widgets can reuse it.
- The project uses Xcode folder-synchronized groups: new files added under
  `ios/MyPB/` are picked up automatically, no project-file edits needed.
- `MyPBKit` decodes the API leniently: coordinates and `/gestore` prices
  arrive as strings, `/aroundme` prices as numbers; both are accepted.
  Test fixtures in `Tests/MyPBKitTests/Fixtures/` are real production responses.
- The app icon is rendered from `docs/AppIcon.svg` (the web icon, full-bleed).
