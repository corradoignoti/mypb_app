import MyPBKit
import SwiftUI

@main
struct MyPBApp: App {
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
