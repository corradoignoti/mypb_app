import MapKit
import MyPBKit
import SwiftUI

/// Every price of one station (`/gestore/<id>`), or the connectors of a
/// charging station, a small map and "Portami qui" in Maps on the watch.
struct WatchStationDetailView: View {
    let station: Station

    @Environment(\.mypbClient) private var client
    @State private var detail: StationDetail?
    @State private var error: String?

    private var shown: Station { detail?.station ?? station }

    var body: some View {
        List {
            Section {
                if station.isChargingStation { connectors } else { prices }
            }

            if let coordinate = shown.locationCoordinate {
                Section {
                    Map(initialPosition: .region(MKCoordinateRegion(
                        center: coordinate, latitudinalMeters: 600, longitudinalMeters: 600))) {
                        Marker(shown.brand ?? shown.displayName, systemImage: shown.symbol, coordinate: coordinate)
                    }
                    .frame(height: 110)
                    .allowsHitTesting(false)
                    .listRowInsets(EdgeInsets())

                    Button {
                        openInMaps(coordinate)
                    } label: {
                        Label("Portami qui", systemImage: "arrow.triangle.turn.up.right.diamond.fill")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.glassProminent)
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
                }
            }

            Section {
                VStack(alignment: .leading, spacing: 2) {
                    // a charging station's brand is its operator, already the name
                    if !shown.isChargingStation, let brand = shown.brand, !brand.isEmpty {
                        HStack(spacing: 4) {
                            BrandLogoView(station: shown, height: 16, maxWidth: 40)
                            Text(brand).font(.footnote)
                        }
                        .padding(.bottom, 2)
                    }
                    Text(shown.displayName).font(.footnote)
                    if let address = shown.address.map(MyPBFormat.displayCase), !address.isEmpty {
                        Text(address).font(.caption2).foregroundStyle(.secondary)
                    }
                    if let city = shown.displayCity {
                        Text(city).font(.caption2).foregroundStyle(.secondary)
                    }
                }
            }
        }
        .navigationTitle(shown.brand ?? shown.displayName)
        .task { await load() }
    }

    @ViewBuilder private var prices: some View {
        if let detail {
            if detail.prices.isEmpty {
                Text("Nessun prezzo disponibile.")
                    .foregroundStyle(.secondary)
            } else {
                ForEach(Array(detail.prices.enumerated()), id: \.offset) { _, price in
                    WatchPriceRow(price: price)
                }
            }
        } else if let error {
            VStack(alignment: .leading, spacing: 4) {
                Text(error).font(.footnote).foregroundStyle(.secondary)
                Button("Riprova") { Task { await load() } }
            }
        } else {
            ProgressView()
                .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder private var connectors: some View {
        if let detail {
            if detail.connectors.isEmpty {
                Text("Nessun connettore indicato.")
                    .foregroundStyle(.secondary)
            } else {
                ForEach(Array(detail.connectors.enumerated()), id: \.offset) { _, connector in
                    WatchConnectorRow(connector: connector)
                }
            }
        } else if let error {
            VStack(alignment: .leading, spacing: 4) {
                Text(error).font(.footnote).foregroundStyle(.secondary)
                Button("Riprova") { Task { await load() } }
            }
        } else {
            ProgressView()
                .frame(maxWidth: .infinity)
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

    private func openInMaps(_ coordinate: CLLocationCoordinate2D) {
        let item = MKMapItem(
            location: CLLocation(latitude: coordinate.latitude, longitude: coordinate.longitude),
            address: nil)
        item.name = shown.brand ?? shown.displayName
        item.openInMaps(launchOptions: [MKLaunchOptionsDirectionsModeKey: MKLaunchOptionsDirectionsModeDriving])
    }
}

private struct WatchConnectorRow: View {
    let connector: Connector

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            VStack(alignment: .leading, spacing: 0) {
                Text(connector.plugName)
                    .font(.footnote)
                    .lineLimit(2)
                Text(connector.powerText)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 4)
            Text("× \(connector.count)")
                .font(.headline)
                .monospacedDigit()
                .accessibilityLabel(connector.count == 1 ? "1 connettore" : "\(connector.count) connettori")
        }
        .accessibilityElement(children: .combine)
    }
}

private struct WatchPriceRow: View {
    let price: FuelPrice

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            VStack(alignment: .leading, spacing: 0) {
                Text(price.fuel)
                    .font(.footnote)
                    .lineLimit(2)
                Text(price.isSelfService ? "Self" : "Servito")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 4)
            Text(MyPBFormat.price(price.price))
                .font(.headline)
                .monospacedDigit()
        }
        .accessibilityElement(children: .combine)
    }
}

extension Station {
    var locationCoordinate: CLLocationCoordinate2D? {
        coordinate.map { CLLocationCoordinate2D(latitude: $0.latitude, longitude: $0.longitude) }
    }
}
