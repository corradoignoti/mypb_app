import MapKit

/// A place the user picked as search center instead of their position.
struct Place: Hashable {
    let title: String
    let latitude: Double
    let longitude: Double
}

/// Address autocomplete with MKLocalSearchCompleter (not Nominatim: its
/// usage policy forbids autocomplete), biased towards Italy.
@Observable
final class AddressCompleter: NSObject, MKLocalSearchCompleterDelegate {
    enum Failure: Error { case notFound }

    var query = "" {
        didSet { queryChanged() }
    }
    private(set) var suggestions: [MKLocalSearchCompletion] = []

    @ObservationIgnored private let completer = MKLocalSearchCompleter()

    /// Roughly mainland Italy plus the islands.
    static let italy = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 41.9, longitude: 12.6),
        span: MKCoordinateSpan(latitudeDelta: 11, longitudeDelta: 12))

    override init() {
        super.init()
        completer.delegate = self
        completer.resultTypes = [.address, .pointOfInterest]
        completer.region = Self.italy
    }

    private func queryChanged() {
        let text = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if text.count < 3 {
            completer.cancel()
            suggestions = []
        } else {
            completer.queryFragment = text
        }
    }

    /// Coordinates of a suggestion the user tapped.
    func resolve(_ completion: MKLocalSearchCompletion) async throws -> Place {
        let title = [completion.title, completion.subtitle]
            .filter { !$0.isEmpty }
            .joined(separator: ", ")
        return try await search(MKLocalSearch.Request(completion: completion), title: title)
    }

    /// Free-text search, for when the user submits without picking a suggestion.
    func resolve(text: String) async throws -> Place {
        let request = MKLocalSearch.Request()
        request.naturalLanguageQuery = text
        request.region = Self.italy
        return try await search(request, title: nil)
    }

    private func search(_ request: MKLocalSearch.Request, title: String?) async throws -> Place {
        let response = try await MKLocalSearch(request: request).start()
        guard let item = response.mapItems.first else { throw Failure.notFound }
        let coordinate = item.placemark.coordinate
        return Place(
            title: title ?? item.name ?? query,
            latitude: coordinate.latitude,
            longitude: coordinate.longitude)
    }

    // MARK: - MKLocalSearchCompleterDelegate

    nonisolated func completerDidUpdateResults(_ completer: MKLocalSearchCompleter) {
        MainActor.assumeIsolated { suggestions = self.completer.results }
    }

    nonisolated func completer(_ completer: MKLocalSearchCompleter, didFailWithError error: any Error) {
        MainActor.assumeIsolated { suggestions = [] }
    }
}
