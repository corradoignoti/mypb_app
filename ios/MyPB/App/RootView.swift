import CoreLocation
import SwiftUI

struct RootView: View {
    @AppStorage(Onboarding.seenVersionKey) private var seenOnboardingVersion = 0
    @AppStorage(WhatsNew.seenVersionKey) private var seenWhatsNewVersion = 0

    /// Only users who saw the presentation in an earlier version get the
    /// "what's new" box: new installs learn the same from the presentation.
    private var showsWhatsNew: Binding<Bool> {
        Binding(
            get: { seenOnboardingVersion >= 1 && seenWhatsNewVersion < WhatsNew.version },
            set: { if !$0 { seenWhatsNewVersion = WhatsNew.version } })
    }

    var body: some View {
        if seenOnboardingVersion >= Onboarding.version {
            NearbyView()
                .sheet(isPresented: showsWhatsNew) {
                    WhatsNewView { seenWhatsNewVersion = WhatsNew.version }
                }
        } else {
            // NearbyView isn't created until the presentation is dismissed,
            // so its search (and the location prompt) waits for "Continua".
            OnboardingView(
                announcesLocationRequest: CLLocationManager().authorizationStatus == .notDetermined
            ) {
                // the presentation already covers what's new
                seenWhatsNewVersion = WhatsNew.version
                withAnimation { seenOnboardingVersion = Onboarding.version }
            }
        }
    }
}

#Preview {
    RootView()
}
