import SwiftUI

/// Which presentation the user has seen, stored in UserDefaults.
enum Onboarding {
    /// Bump to show the presentation again to users who update from an
    /// older version. New installs always see it. 1 = MyPB 1.1.
    static let version = 1
    /// UserDefaults key of the last version seen (0 = never).
    /// UI tests skip the presentation with `-onboardingSeenVersion 99`.
    static let seenVersionKey = "onboardingSeenVersion"
}

/// "Benvenuto in MyPB": what the app does and how to use it, in the style
/// of Apple's own welcome screens. Shown by `RootView` before anything
/// else (so before the location prompt), and again from Impostazioni.
struct OnboardingView: View {
    /// Mention the location prompt that follows; only true when it will
    /// actually appear (first launch, permission not yet asked).
    var announcesLocationRequest = false
    var onContinue: () -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 32) {
                header
                VStack(alignment: .leading, spacing: 24) {
                    ForEach(Self.features) { FeatureRow(feature: $0) }
                }
            }
            .padding(.horizontal, 28)
            .padding(.top, 48)
            .padding(.bottom, 16)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaBar(edge: .bottom) { footer }
    }

    private var header: some View {
        VStack(spacing: 16) {
            Image("WelcomeIcon")
                .resizable()
                .frame(width: 96, height: 96)
                .clipShape(.rect(cornerRadius: 22, style: .continuous))
                .accessibilityHidden(true)
            Text("Benvenuto in MyPB")
                .font(.largeTitle.bold())
                .multilineTextAlignment(.center)
            Text("Trova il distributore più conveniente vicino a te.")
                .font(.title3)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }

    private var footer: some View {
        VStack(spacing: 12) {
            if announcesLocationRequest {
                Text("Ora MyPB ti chiederà di usare la posizione, solo mentre usi l'app. Se preferisci, puoi rifiutare e cercare un indirizzo.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            Button(action: onContinue) {
                Text("Continua")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.glassProminent)
            .controlSize(.extraLarge)
        }
        .padding(.horizontal, 28)
        .padding(.bottom, 8)
        .frame(maxWidth: 560)
    }

    struct Feature: Identifiable {
        let symbol: String
        let title: LocalizedStringKey
        let text: LocalizedStringKey
        var id: String { symbol }
    }

    static let features = [
        Feature(
            symbol: "fuelpump.fill",
            title: "Prezzi ufficiali",
            text: "I prezzi comunicati dai gestori al Ministero delle Imprese e del Made in Italy, aggiornati ogni giorno."),
        Feature(
            symbol: "tag.fill",
            title: "Il più economico in zona",
            text: "Sulla mappa trovi i distributori attorno a te, con il più economico in evidenza. Tocca «Elenco», in basso, per vederli in ordine di prezzo."),
        Feature(
            symbol: "ev.charger.fill",
            title: "Colonnine di ricarica",
            text: "Scegli «Elettrico» per vedere le stazioni di ricarica attorno a te, dalla più vicina, con potenza e connettori."),
        Feature(
            symbol: "magnifyingglass",
            title: "Cerca dove vuoi",
            text: "Parti dalla tua posizione o cerca un indirizzo. In alto scegli il carburante, o Elettrico; raggio e ordinamento sono nei Filtri."),
        Feature(
            symbol: "arrow.triangle.turn.up.right.diamond.fill",
            title: "Portami qui",
            text: "Tocca un distributore per vedere tutti i prezzi e partire con le indicazioni stradali."),
        Feature(
            symbol: "applewatch",
            title: "Anche su Apple Watch",
            text: "Il più economico vicino a te, direttamente al polso."),
        Feature(
            symbol: "hand.raised.fill",
            title: "Nessun dato raccolto",
            text: "Gratuita, senza account, pubblicità o tracciamento. Carburante e raggio predefiniti si cambiano in Impostazioni."),
    ]
}

private struct FeatureRow: View {
    let feature: OnboardingView.Feature

    var body: some View {
        HStack(alignment: .top, spacing: 16) {
            Image(systemName: feature.symbol)
                .font(.title)
                .foregroundStyle(.tint)
                .frame(width: 44)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(feature.title)
                    .font(.headline)
                Text(feature.text)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

#Preview("Primo avvio") {
    OnboardingView(announcesLocationRequest: true) {}
}

#Preview("Da Impostazioni") {
    OnboardingView {}
}
