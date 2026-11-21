import MyPBKit
import SwiftUI

/// Temporary root screen: proves the app reaches the API end to end.
/// Replaced by the "Qui attorno" search screen in the next milestone.
struct RootView: View {
    var body: some View {
        NavigationStack {
            ContentUnavailableView(
                "Qui attorno",
                systemImage: "fuelpump",
                description: Text("La ricerca dei distributori vicini arriverà qui.")
            )
            .navigationTitle("MyPB")
            .safeAreaInset(edge: .bottom) {
                PriceStatusFooter()
                    .padding()
            }
        }
    }
}

/// "Prezzi aggiornati al …" line, like the web app footer.
struct PriceStatusFooter: View {
    @Environment(\.mypbClient) private var client
    @State private var text: String?

    var body: some View {
        Group {
            if let text {
                Text(text)
            } else {
                ProgressView()
            }
        }
        .font(.footnote)
        .foregroundStyle(.secondary)
        .multilineTextAlignment(.center)
        .task { await load() }
    }

    private func load() async {
        do {
            let status = try await client.priceStatus()
            text = Self.describe(status)
        } catch {
            text = error.localizedDescription
        }
    }

    static func describe(_ status: PriceStatus) -> String {
        var parts: [String] = []
        if let date = status.extractionDate {
            parts.append("Prezzi aggiornati al \(date.formatted(.dateTime.day().month().year().locale(Locale(identifier: "it_IT"))))")
        } else if let raw = status.extractionDateText {
            parts.append("Prezzi aggiornati al \(raw)")
        }
        if let last = status.lastCommunicationText {
            parts.append("ultima comunicazione \(last)")
        }
        return parts.isEmpty ? "" : parts.joined(separator: " · ") + "\nDati: MIMIT"
    }
}

#Preview {
    RootView()
}
