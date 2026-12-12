import MyPBKit
import SwiftUI

@main
struct MyPBWatchApp: App {
    init() {
        // until the iPhone sends its settings, keep the fuel chosen on the
        // watch before; any setting from the iPhone is newer than this seed
        WatchSettingsSync.shared.start(seed: WatchSearchSettings(
            fuel: SearchFilters.load().fuel, radiusKm: SearchFilters().radiusKm, changedAt: .distantPast))
    }

    var body: some Scene {
        WindowGroup {
            WatchNearbyView()
        }
    }
}

extension EnvironmentValues {
    /// API client used by every screen; previews can swap it.
    @Entry var mypbClient = MyPBClient()
}
