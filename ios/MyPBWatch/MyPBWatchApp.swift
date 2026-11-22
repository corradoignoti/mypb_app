import MyPBKit
import SwiftUI

@main
struct MyPBWatchApp: App {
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
