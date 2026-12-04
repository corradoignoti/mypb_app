import CoreLocation
import SwiftUI

struct RootView: View {
    @AppStorage(Onboarding.seenVersionKey) private var seenOnboardingVersion = 0

    var body: some View {
        if seenOnboardingVersion >= Onboarding.version {
            NearbyView()
        } else {
            // NearbyView isn't created until the presentation is dismissed,
            // so its search (and the location prompt) waits for "Continua".
            OnboardingView(
                announcesLocationRequest: CLLocationManager().authorizationStatus == .notDetermined
            ) {
                withAnimation { seenOnboardingVersion = Onboarding.version }
            }
        }
    }
}

#Preview {
    RootView()
}
