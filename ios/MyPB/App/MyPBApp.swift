import MyPBKit
import SwiftUI

@main
struct MyPBApp: App {
    init() {
        // the watch starts from the saved search defaults; the seed's date
        // is older than any real change, so one made later always wins
        WatchSettingsSync.shared.start(seed: WatchSearchSettings(
            preferences: SearchPreferences.load(), changedAt: Date(timeIntervalSince1970: 0)))
    }

    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}

extension EnvironmentValues {
    /// API client used by every screen; previews and tests can swap it.
    @Entry var mypbClient = MyPBClient()
}
