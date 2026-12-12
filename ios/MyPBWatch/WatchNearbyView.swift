import MyPBKit
import SwiftUI

struct WatchNearbyView: View {
    /// The vertical pages: the highlighted station (cheapest, or nearest
    /// for Elettrico), then the full list.
    enum Page: Hashable { case highlighted, list }

    @Environment(\.mypbClient) private var client
    @Environment(\.scenePhase) private var scenePhase
    @State private var model = WatchNearbyModel()
    @State private var page = Page.highlighted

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
                // a new fuel or radius (also from the iPhone) searches again
                .task(id: model.filters) {
                    page = .highlighted
                    await model.search(using: client)
                }
                // watchOS usually resumes the app where it was left rather
                // than relaunching it: opening it again must still show the
                // highlighted station, searched from where the watch is now
                .onChange(of: scenePhase) { old, new in
                    guard new == .active else { return }
                    page = .highlighted
                    if old == .background { Task { await model.search(using: client) } }
                }
        }
    }

    @ViewBuilder private var content: some View {
        if let problem = model.problem, !model.isLoading {
            problemView(problem)
        } else if let result = model.result {
            // first page: the cheapest station (nearest for Elettrico); the
            // Digital Crown pages down to the full list (and the fuel picker)
            let highlighted = result.highlighted
            TabView(selection: highlighted == nil ? .constant(.list) : $page) {
                if let highlighted {
                    WatchHighlightedPage(
                        kind: highlighted.kind, item: highlighted.item, fuel: model.fuel, radiusKm: result.radiusKm)
                        .tag(Page.highlighted)
                }
                list(result)
                    .tag(Page.list)
            }
            .tabViewStyle(.verticalPage)
        } else {
            ProgressView("Ricerca…")
        }
    }

    private func list(_ result: NearbySearchResult) -> some View {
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
                    Text("Entro \(MyPBFormat.number(result.radiusKm)) km · Dati: \(model.fuel.isElectric ? "GSE, PUN" : "MIMIT")")
                }
            }
        }
        .navigationTitle("Qui attorno")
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

/// First page: the cheapest station within the radius, big price first; for
/// Elettrico the nearest charging station, with its power.
private struct WatchHighlightedPage: View {
    let kind: NearbySearchResult.Highlight
    let item: NearbyStation
    let fuel: Fuel
    let radiusKm: Double

    var body: some View {
        VStack(spacing: 8) {
            // the iPhone's highlighted card: light mint, dark text
            VStack(alignment: .leading, spacing: 2) {
                Label(kind.title, systemImage: kind.symbol)
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(Color.cheapest)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                HStack(spacing: 4) {
                    BrandLogoView(station: item.station, height: 16, maxWidth: 40)
                    Text(item.station.brand ?? item.station.displayName)
                        .font(.headline)
                        .lineLimit(1)
                }
                if let price = item.price {
                    Text(MyPBFormat.price(price))
                        .font(.system(size: 32, weight: .bold, design: .rounded))
                        .monospacedDigit()
                        .minimumScaleFactor(0.6)
                        .lineLimit(1)
                } else if let power = MyPBFormat.maxPower(item.maxPowerKw) {
                    Text(power)
                        .font(.system(size: 24, weight: .bold, design: .rounded))
                        .monospacedDigit()
                        .minimumScaleFactor(0.6)
                        .lineLimit(1)
                }
                Text("\(fuel.displayName) · \(details)")
                    .font(.caption2)
                    .foregroundStyle(.black.opacity(0.6))
                    .lineLimit(2)
            }
            .foregroundStyle(.black)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(10)
            .background(Color.cheapestCard, in: .rect(cornerRadius: 18))
            .accessibilityElement(children: .combine)

            NavigationLink(value: item.station) {
                Text(item.station.isChargingStation ? "Dettagli" : "Dettagli e prezzi")
                    .font(.footnote.weight(.semibold))
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.glassProminent)
            .controlSize(.small)
            .tint(Color.cheapest)
        }
        // clear of the page indicator on the trailing edge
        .padding(.trailing, 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .navigationTitle("Qui attorno")
    }

    /// "0,94 km · Via Roma 1"; the radius when the address is unknown.
    private var details: String {
        [MyPBFormat.distance(item.distanceKm),
         item.station.displayAddress ?? "entro \(MyPBFormat.number(radiusKm)) km"]
            .compactMap { $0 }
            .joined(separator: " · ")
    }
}

private struct WatchStationRow: View {
    let item: NearbyStation

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(alignment: .firstTextBaseline) {
                Text(value ?? "–")
                    .font(.title3.weight(.semibold))
                    .monospacedDigit()
                    .foregroundStyle(value == nil ? .secondary : .primary)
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

    /// The price, or the highest power of a charging station ("22 kW").
    private var value: String? {
        if item.station.isChargingStation { return item.maxPowerKw.map(MyPBFormat.power) }
        return item.price.map(MyPBFormat.price)
    }
}

#Preview {
    WatchNearbyView()
}
