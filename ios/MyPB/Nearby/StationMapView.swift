import MapKit
import MyPBKit
import SwiftUI

struct StationMapView: View {
    let result: NearbySearchResult
    /// Show the user's dot instead of a pin for the search center.
    let centeredOnUser: Bool

    @State private var position: MapCameraPosition
    @State private var selection: String?

    init(result: NearbySearchResult, centeredOnUser: Bool) {
        self.result = result
        self.centeredOnUser = centeredOnUser
        _position = State(initialValue: Self.camera(for: result))
    }

    private var center: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: result.center.lat, longitude: result.center.lon)
    }

    private var ranked: [(rank: Int, item: NearbyStation, coordinate: CLLocationCoordinate2D)] {
        result.results.enumerated().compactMap { index, item in
            item.station.locationCoordinate.map { (index + 1, item, $0) }
        }
    }

    var body: some View {
        let highlighted = result.highlighted  // once per body: it walks all the results
        return Map(position: $position, selection: $selection) {
            MapCircle(center: center, radius: result.radiusKm * 1000)
                .foregroundStyle(.blue.opacity(0.06))
                .stroke(.blue.opacity(0.35), lineWidth: 1)

            if centeredOnUser {
                UserAnnotation()
            } else {
                Marker("Posizione di ricerca", systemImage: "mappin", coordinate: center)
                    .tint(.blue)
            }

            ForEach(ranked, id: \.item.id) { entry in
                Annotation(title(for: entry.item), coordinate: entry.coordinate, anchor: .bottom) {
                    StationPin(rank: entry.rank, station: entry.item.station,
                               isSelected: selection == entry.item.id,
                               highlight: highlighted?.item.id == entry.item.id ? highlighted?.kind : nil)
                }
                .tag(entry.item.id)
            }
        }
        .mapControls {
            MapUserLocationButton()
            MapCompass()
            MapScaleView()
        }
        .onChange(of: result) {
            selection = nil
            withAnimation { position = Self.camera(for: result) }
        }
        .safeAreaInset(edge: .bottom) {
            if let selected = ranked.first(where: { $0.item.id == selection }) {
                StationCallout(rank: selected.rank, item: selected.item, showsPrice: result.sort == .price,
                               showsPower: result.showsPower)
                    .padding(.horizontal)
                    .padding(.bottom, 8)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            } else if let highlighted {
                // tap: select its pin, whose callout has details and directions
                Button {
                    selection = highlighted.item.id
                } label: {
                    HighlightedStationCard(kind: highlighted.kind, rank: highlighted.rank, item: highlighted.item)
                        .padding(18)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .glassEffect(.regular.interactive(), in: .rect(cornerRadius: 32))
                .accessibilityHint("Mostra sulla mappa")
                .padding(.horizontal)
                .padding(.bottom, 8)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: selection)
    }

    /// Price under the pin when sorting by price, power for charging
    /// stations, brand otherwise.
    private func title(for item: NearbyStation) -> String {
        if result.sort == .price, let price = item.price { return MyPBFormat.price(price) }
        if result.showsPower, let power = item.maxPowerKw { return MyPBFormat.power(power) }
        return item.station.brand ?? ""
    }

    /// Frames the whole search circle.
    private static func camera(for result: NearbySearchResult) -> MapCameraPosition {
        let meters = result.radiusKm * 1000 * 2.3
        return .region(MKCoordinateRegion(
            center: CLLocationCoordinate2D(latitude: result.center.lat, longitude: result.center.lon),
            latitudinalMeters: meters, longitudinalMeters: meters))
    }
}

/// Map pin for a station: its brand logo (or initial) in a bubble pointing at
/// the station, with the result's rank as a badge.
private struct StationPin: View {
    let rank: Int
    let station: Station
    let isSelected: Bool
    /// The highlighted station ("Il più economico" or "Il più vicino"),
    /// drawn in `Color.cheapest` like its card.
    var highlight: NearbySearchResult.Highlight?

    private var isHighlighted: Bool { highlight != nil }
    private var color: Color { isHighlighted ? .cheapest : .accentColor }

    var body: some View {
        VStack(spacing: 0) {
            BrandLogoView(station: station, height: 22, maxWidth: 52)
                .padding(5)
                .background(.background, in: .rect(cornerRadius: 11))
                .overlay(RoundedRectangle(cornerRadius: 11)
                    .strokeBorder(color, lineWidth: isSelected || isHighlighted ? 2.5 : 1.5))
            Triangle()
                .fill(color)
                .frame(width: 10, height: 6)
        }
        .overlay(alignment: .topLeading) {
            Text("\(rank)")
                .font(.caption2.bold())
                .monospacedDigit()
                .foregroundStyle(.white)
                .padding(.horizontal, 4)
                .frame(minWidth: 18, minHeight: 18)
                .background(color, in: Capsule())
                .overlay(Capsule().strokeBorder(.background, lineWidth: 1.5))
                .offset(x: -7, y: -7)
        }
        .shadow(color: .black.opacity(0.18), radius: 6, y: 3)
        .scaleEffect(isSelected ? 1.2 : 1, anchor: .bottom)
        .animation(.snappy, value: isSelected)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(rank). \(station.brand ?? station.name ?? "")\(accessibilitySuffix)")
    }
}

extension StationPin {
    fileprivate var accessibilitySuffix: String {
        switch highlight {
        case .cheapest: ", il più economico"
        case .nearest: ", il più vicino"
        case nil: ""
        }
    }
}

/// Downward-pointing tip under the pin bubble.
private struct Triangle: Shape {
    nonisolated func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: rect.minX, y: rect.minY))
            path.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
            path.addLine(to: CGPoint(x: rect.midX, y: rect.maxY))
            path.closeSubpath()
        }
    }
}

/// Glass card floating over the map for the selected pin (the web app's popup).
private struct StationCallout: View {
    let rank: Int
    let item: NearbyStation
    let showsPrice: Bool
    var showsPower = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            StationRow(rank: rank, item: item, showsPrice: showsPrice, showsPower: showsPower)
            HStack(spacing: 10) {
                NavigationLink(value: item.station) {
                    Label(item.station.isChargingStation ? "Dettagli" : "Dettagli e prezzi",
                          systemImage: "info.circle")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                DirectionsMenu(station: item.station)
                    .buttonStyle(.glass)
            }
            .controlSize(.large)
        }
        .padding(18)
        .glassEffect(.regular, in: .rect(cornerRadius: 32))
    }
}
