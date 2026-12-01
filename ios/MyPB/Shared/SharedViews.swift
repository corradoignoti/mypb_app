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

/// Colour marking the cheapest station, on its card and its map pin.
extension Color {
    static let cheapest = Color.green
}

/// "Il più economico in zona": the cheapest result, shown on top of the
/// list and floating over the map. The caller adds the container (list row
/// or glass card) and the action.
struct CheapestStationCard: View {
    let rank: Int
    let item: NearbyStation

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Label("Il più economico in zona", systemImage: "tag.fill")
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
        .frame(maxWidth: .infinity)
        .task { await load() }
    }

    private func load() async {
        do {
            let status = try await client.priceStatus()
            text = Self.describe(status)
        } catch {
            text = "Stato aggiornamento prezzi non disponibile"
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
        return parts.isEmpty ? "Dati: MIMIT" : parts.joined(separator: " · ") + "\nDati: MIMIT"
    }
}
