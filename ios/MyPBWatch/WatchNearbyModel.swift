import CoreLocation
import MyPBKit

/// Watch "Qui attorno": always from the current position, cheapest first
/// (nearest first for Elettrico).
/// Only the fuel is user-tunable; radius and sort keep the app defaults.
@Observable
final class WatchNearbyModel {
    enum Problem: Equatable {
        case locationDenied
        case locationUnavailable
        case message(String)
    }

    var fuel: Fuel {
        didSet {
            var saved = SearchFilters.load()
            saved.fuel = fuel
            saved.save()
        }
    }

    private(set) var result: NearbySearchResult?
    private(set) var problem: Problem?
    private(set) var isLoading = false

    let location = LocationProvider()

    @ObservationIgnored private var generation = 0

    init() {
        fuel = SearchFilters.load().fuel
    }

    /// Filters actually sent: the saved fuel, everything else default.
    var filters: SearchFilters { SearchFilters(fuel: fuel) }

    func search(using client: MyPBClient) async {
        generation += 1
        let current = generation
        isLoading = true
        defer { if current == generation { isLoading = false } }

        let fix: CLLocation
        do {
            fix = try await location.currentLocation()
        } catch {
            guard current == generation else { return }
            result = nil
            problem = error == .denied ? .locationDenied : .locationUnavailable
            return
        }
        guard current == generation, !Task.isCancelled else { return }

        do {
            let response = try await client.nearbyStations(
                filters.search(latitude: fix.coordinate.latitude, longitude: fix.coordinate.longitude))
            guard current == generation else { return }
            result = response
            problem = nil
        } catch {
            guard current == generation, !Task.isCancelled else { return }
            problem = .message(error.localizedDescription)
        }
    }
}
