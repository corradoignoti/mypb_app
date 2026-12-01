import MyPBKit
import SwiftUI

struct WatchNearbyView: View {
    @Environment(\.mypbClient) private var client
    @State private var model = WatchNearbyModel()

    var body: some View {
        NavigationStack {
            content
                .navigationTitle("Qui attorno")
                .navigationDestination(for: Station.self) { WatchStationDetailView(station: $0) }
                .toolbar {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("Aggiorna", systemImage: "arrow.clockwise") {
                            Task { await model.search(using: client) }
                        }
                        .disabled(model.isLoading)
                    }
                }
                .task(id: model.fuel) { await model.search(using: client) }
        }
    }

    @ViewBuilder private var content: some View {
        if let problem = model.problem, !model.isLoading {
            problemView(problem)
        } else if let result = model.result {
            List {
                Picker("Carburante", selection: $model.fuel) {
                    ForEach(Fuel.allCases) { Text($0.displayName).tag($0) }
                }

                if result.results.isEmpty {
                    Text("Nessun impianto entro \(MyPBFormat.number(result.radiusKm)) km.")
                        .foregroundStyle(.secondary)
                } else {
                    Section {
                        ForEach(result.results) { item in
                            NavigationLink(value: item.station) {
                                WatchStationRow(item: item)
                            }
                        }
                    } footer: {
                        Text("Entro \(MyPBFormat.number(result.radiusKm)) km · Dati: MIMIT")
                    }
                }
            }
        } else {
            ProgressView("Ricerca…")
        }
    }

    @ViewBuilder private func problemView(_ problem: WatchNearbyModel.Problem) -> some View {
        ScrollView {
            VStack(spacing: 8) {
                switch problem {
                case .locationDenied:
                    Image(systemName: "location.slash").font(.title2)
                    Text("Posizione non disponibile").font(.headline)
                    Text("Consenti a MyPB di usare la posizione da Impostazioni › Privacy › Localizzazione.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                case .locationUnavailable:
                    Image(systemName: "location.slash").font(.title2)
                    Text("Non siamo riusciti a determinare la tua posizione.")
                        .font(.footnote)
                case .message(let message):
                    Image(systemName: "wifi.exclamationmark").font(.title2)
                    Text("Ricerca non riuscita").font(.headline)
                    Text(message).font(.footnote).foregroundStyle(.secondary)
                }
                if problem != .locationDenied {
                    Button("Riprova") { Task { await model.search(using: client) } }
                        .buttonStyle(.glassProminent)
                }
            }
            .multilineTextAlignment(.center)
        }
    }
}

private struct WatchStationRow: View {
    let item: NearbyStation

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(alignment: .firstTextBaseline) {
                Text(item.price.map(MyPBFormat.price) ?? "–")
                    .font(.title3.weight(.semibold))
                    .monospacedDigit()
                    .foregroundStyle(item.price == nil ? .secondary : .primary)
                Spacer()
                Text(MyPBFormat.distance(item.distanceKm))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            HStack(spacing: 4) {
                BrandLogoView(station: item.station, height: 16, maxWidth: 40)
                Text(item.station.brand ?? item.station.displayName)
                    .font(.footnote)
                    .lineLimit(1)
            }
            if let address = item.station.displayAddress {
                Text(address)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

#Preview {
    WatchNearbyView()
}
