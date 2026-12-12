import SwiftUI

/// Which "what's new" box the user has seen, stored in UserDefaults.
enum WhatsNew {
    /// Bump with a new box. 1 = Elettrico (MyPB 1.3).
    static let version = 1
    /// UserDefaults key of the last version seen (0 = never).
    /// UI tests skip the box with `-whatsNewSeenVersion 99`.
    static let seenVersionKey = "whatsNewSeenVersion"
}

/// "Novità": a half sheet over the map, shown once to users who update from
/// a version whose presentation didn't have the feature. See `RootView`.
struct WhatsNewView: View {
    var onDismiss: () -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                Image(systemName: "ev.charger.fill")
                    .font(.system(size: 48))
                    .foregroundStyle(.tint)
                    .accessibilityHidden(true)
                Text("Novità: colonnine di ricarica")
                    .font(.title2.bold())
                    .multilineTextAlignment(.center)
                    .accessibilityAddTraits(.isHeader)
                Text("Ora MyPB trova anche le stazioni di ricarica per auto elettriche. Scegli «Elettrico» al posto del carburante: vedrai le colonnine attorno a te, dalla più vicina, con la potenza massima e i connettori. Nei Filtri puoi scegliere la potenza: AC, DC o HPC (ricarica veloce).")
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.horizontal, 28)
            .padding(.top, 32)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaBar(edge: .bottom) {
            Button(action: onDismiss) {
                Text("Ho capito")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.glassProminent)
            .controlSize(.extraLarge)
            .padding(.horizontal, 28)
            .padding(.bottom, 8)
            .frame(maxWidth: 560)
        }
        .presentationDetents([.medium, .large])
    }
}

#Preview {
    Text("Mappa").sheet(isPresented: .constant(true)) { WhatsNewView {} }
}
