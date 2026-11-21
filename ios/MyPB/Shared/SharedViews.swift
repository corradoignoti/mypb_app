import MapKit
import MyPBKit
import SwiftUI

extension Station {
    var locationCoordinate: CLLocationCoordinate2D? {
        coordinate.map { CLLocationCoordinate2D(latitude: $0.latitude, longitude: $0.longitude) }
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
