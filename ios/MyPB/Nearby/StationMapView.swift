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
        Map(position: $position, selection: $selection) {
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
                Marker(title(for: entry.item), monogram: Text("\(entry.rank)"), coordinate: entry.coordinate)
                    .tint(Color.accentColor)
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
                StationCallout(rank: selected.rank, item: selected.item, showsPrice: result.sort == .price)
                    .padding()
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: selection)
    }

    /// Price under the pin when sorting by price, brand otherwise.
    private func title(for item: NearbyStation) -> String {
        if result.sort == .price, let price = item.price { return MyPBFormat.price(price) }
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

/// Card shown over the map for the selected pin (the web app's popup).
private struct StationCallout: View {
    let rank: Int
    let item: NearbyStation
    let showsPrice: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            StationRow(rank: rank, item: item, showsPrice: showsPrice)
            HStack {
                NavigationLink(value: item.station) {
                    Label("Dettagli e prezzi", systemImage: "info.circle")
                }
                .buttonStyle(.borderedProminent)
                DirectionsMenu(station: item.station)
                    .buttonStyle(.bordered)
            }
            .controlSize(.small)
        }
        .padding()
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16))
    }
}
