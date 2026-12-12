import CoreLocation
import MyPBKit

/// Watch "Qui attorno": always from the current position, cheapest first
/// (nearest first for Elettrico).
/// Fuel and radius come from the Apple Watch settings chosen on the iPhone
/// (`WatchSettingsSync`); the fuel can also be changed here. Sort keeps the
/// app default.
@Observable
final class WatchNearbyModel {
    enum Problem: Equatable {
        case locationDenied
        case locationUnavailable
        case message(String)
    }

    @ObservationIgnored private let sync = WatchSettingsSync.shared

    /// Changing it here is a watch-only change: it goes back to the iPhone's
    /// Apple Watch settings, never to the iPhone's own search defaults.
    var fuel: Fuel {
        get { sync.current.fuel }
        set {
            var settings = sync.current
            settings.fuel = newValue
            settings.changedAt = .now
            sync.update(settings)
        }
    }

    private(set) var result: NearbySearchResult?
    private(set) var problem: Problem?
    private(set) var isLoading = false

    let location = LocationProvider()

    @ObservationIgnored private var generation = 0

    /// Filters actually sent: the watch fuel and radius, everything else default.
    var filters: SearchFilters { sync.current.filters }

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
