import MapKit
import MyPBKit
import SwiftUI

/// Registry data and every price of one station (`/gestore/<id>`).
/// Shows what the list already knows right away, then loads the prices.
struct StationDetailView: View {
    let station: Station

    @Environment(\.mypbClient) private var client
    @State private var detail: StationDetail?
    @State private var error: String?

    private var shown: Station { detail?.station ?? station }

    var body: some View {
        List {
            if let coordinate = shown.locationCoordinate {
                Section {
                    Map(initialPosition: .region(MKCoordinateRegion(
                        center: coordinate, latitudinalMeters: 700, longitudinalMeters: 700))) {
                        Marker(shown.brand ?? shown.displayName, systemImage: "fuelpump.fill", coordinate: coordinate)
                    }
                    .frame(height: 220)
                    .listRowInsets(EdgeInsets())
                }
            }

            Section("Prezzi") {
                prices
            }

            PriceHistorySection(stationID: station.id)

            Section("Impianto") {
                row("Nome", shown.displayName)
                if let brand = shown.brand, !brand.isEmpty {
                    LabeledContent("Bandiera") {
                        HStack(spacing: 8) {
                            BrandLogoView(station: shown)
                            Text(brand)
                        }
                    }
                }
                row("Gestore", shown.operatorName.map(MyPBFormat.displayCase))
                row("Tipo impianto", shown.kind)
                row("Indirizzo", shown.address.map(MyPBFormat.displayCase))
                row("Comune", shown.displayCity)
            }
        }
        .navigationTitle(shown.brand ?? shown.displayName)
        .navigationBarTitleDisplayMode(.inline)
        // floating over the list rather than in the toolbar: the navigation
        // bar draws its own glass and ignores the prominent style on a Menu
        .safeAreaBar(edge: .bottom) {
            DirectionsMenu(station: shown)
                .buttonStyle(.glassProminent)
                .controlSize(.large)
                .padding(.bottom, 8)
        }
        .task { await load() }
        .refreshable { await load() }
    }

    @ViewBuilder private var prices: some View {
        if let detail {
            if detail.prices.isEmpty {
                Text("Nessun prezzo disponibile.")
                    .foregroundStyle(.secondary)
            } else {
                ForEach(Array(detail.prices.enumerated()), id: \.offset) { _, price in
                    PriceRow(price: price)
                }
            }
        } else if let error {
            VStack(alignment: .leading, spacing: 8) {
                Label(error, systemImage: "exclamationmark.triangle")
                    .foregroundStyle(.secondary)
                Button("Riprova") { Task { await load() } }
                    .buttonStyle(.glass)
            }
        } else {
            ProgressView()
                .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder private func row(_ label: String, _ value: String?) -> some View {
        if let value, !value.isEmpty {
            LabeledContent(label, value: value)
        }
    }

    private func load() async {
        do {
            detail = try await client.stationDetail(id: station.id)
            error = nil
        } catch {
            if detail == nil { self.error = error.localizedDescription }
        }
    }
}

private struct PriceRow: View {
    let price: FuelPrice

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(price.fuel)
                    .font(.headline)
                Text(subtitle)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Text(MyPBFormat.price(price.price))
                .font(.title3.weight(.semibold))
                .monospacedDigit()
        }
        .accessibilityElement(children: .combine)
    }

    private var subtitle: String {
        let service = price.isSelfService ? "Self" : "Servito"
        if let date = price.communicatedAt {
            return "\(service) · comunicato il \(MyPBFormat.dateTime(date))"
        }
        if let raw = price.communicatedAtText { return "\(service) · comunicato il \(raw)" }
        return service
    }
}
