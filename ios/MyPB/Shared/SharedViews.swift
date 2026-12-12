import MapKit
import MyPBKit
import SwiftUI

extension Station {
    var locationCoordinate: CLLocationCoordinate2D? {
        coordinate.map { CLLocationCoordinate2D(latitude: $0.latitude, longitude: $0.longitude) }
    }

    /// Name for lists: the brand, except for unbranded ("Pompe Bianche")
    /// stations, where every row would read the same: those show the name.
    var listTitle: String {
        if let brand, !brand.isEmpty, brand.caseInsensitiveCompare("Pompe Bianche") != .orderedSame {
            return brand
        }
        return displayName
    }
}

extension NearbySearchResult.Highlight {
    var title: String {
        switch self {
        case .cheapest: "Il più economico in zona"
        case .nearest: "Il più vicino"
        }
    }

    var symbol: String {
        switch self {
        case .cheapest: "tag.fill"
        case .nearest: "location.fill"
        }
    }
}

extension NearbySearchResult {
    /// Results are charging stations: they show their power, not a price.
    var showsPower: Bool { sort == .distance }
}

/// "Il più economico in zona" (or "Il più vicino" for Elettrico): the
/// highlighted result, shown on top of the list and floating over the map.
/// The caller adds the container (list row or glass card) and the action.
struct HighlightedStationCard: View {
    let kind: NearbySearchResult.Highlight
    let rank: Int
    let item: NearbyStation

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Label(kind.title, systemImage: kind.symbol)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(Color.cheapest)
                HStack(spacing: 8) {
                    BrandLogoView(station: item.station, height: 20, maxWidth: 44)
                    Text(item.station.listTitle)
                        .font(.headline)
                        .lineLimit(1)
                }
                Text(details)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer(minLength: 8)
            if let price = item.price {
                Text(MyPBFormat.price(price))
                    .font(.title2.weight(.bold))
                    .monospacedDigit()
            } else if let power = item.maxPowerKw {
                VStack(alignment: .trailing, spacing: 0) {
                    Text("fino a")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Text(MyPBFormat.power(power))
                        .font(.title2.weight(.bold))
                        .monospacedDigit()
                }
            }
        }
        .accessibilityElement(children: .combine)
    }

    /// "N. 1 · 0,94 km · Via Roma 1"
    private var details: String {
        var parts = ["N. \(rank)", MyPBFormat.distance(item.distanceKm)]
        if let address = item.station.displayAddress { parts.append(address) }
        return parts.joined(separator: " · ")
    }
}

/// Numbered circle matching the map pins, like the web app's "#" column.
struct RankBadge: View {
    let rank: Int

    var body: some View {
        Text("\(rank)")
            .font(.footnote.bold())
            .monospacedDigit()
            .foregroundStyle(.white)
            .frame(minWidth: 26, minHeight: 26)
            .background(Circle().fill(.tint))
            .accessibilityLabel("Numero \(rank)")
    }
}

/// "Portami qui": driving directions in Apple Maps or Google Maps.
struct DirectionsMenu: View {
    let station: Station
    @Environment(\.openURL) private var openURL

    var body: some View {
        if let c = station.coordinate {
            Menu {
                Button("Apple Maps") {
                    openURL(Directions.appleMaps(latitude: c.latitude, longitude: c.longitude))
                }
                Button("Google Maps") {
                    openURL(Directions.googleMaps(latitude: c.latitude, longitude: c.longitude))
                }
            } label: {
                Label("Portami qui", systemImage: "arrow.triangle.turn.up.right.diamond")
            }
        }
    }
}

/// "Prezzi aggiornati al …" line, like the web app footer; "Colonnine
/// aggiornate al …" for charging stations.
struct PriceStatusFooter: View {
    enum Source { case fuels, charging, all }

    var source = Source.fuels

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
        .frame(maxWidth: .infinity)
        .task(id: source) { await load() }
    }

    private func load() async {
        do {
            let status = try await client.priceStatus()
            switch source {
            case .fuels: text = Self.describe(status)
            case .charging: text = Self.describeCharging(status)
            case .all: text = Self.describe(status) + "\n" + Self.describeCharging(status)
            }
        } catch {
            text = source == .charging
                ? "Stato aggiornamento colonnine non disponibile"
                : "Stato aggiornamento prezzi non disponibile"
        }
    }

    /// "Colonnine aggiornate al 12 dic 2026 · Dati: GSE, PUN"; only the
    /// source when the backend has no charging date.
    static func describeCharging(_ status: PriceStatus) -> String {
        let source = "Dati colonnine: GSE, Piattaforma Unica Nazionale"
        guard let date = status.chargingUpdatedAt else { return source }
        let day = date.formatted(.dateTime.day().month().year().locale(Locale(identifier: "it_IT")))
        return "Colonnine aggiornate al \(day)\n\(source)"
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
        return parts.isEmpty ? "Dati: MIMIT" : parts.joined(separator: " · ") + "\nDati: MIMIT"
    }
}
