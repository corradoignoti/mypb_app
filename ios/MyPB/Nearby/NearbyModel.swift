import CoreLocation
import MyPBKit

/// Where the search is centered.
enum SearchOrigin: Hashable {
    case currentLocation
    case place(Place)
}

/// State of the "Qui attorno" screen: origin, filters, last results.
@Observable
final class NearbyModel {
    enum Problem: Equatable {
        case locationDenied
        case locationUnavailable
        case message(String)
    }

    /// Everything a search depends on; the view re-runs the search when it changes.
    struct Key: Hashable {
        var origin: SearchOrigin
        var filters: SearchFilters
        var locationDenied: Bool
    }

    var origin: SearchOrigin = .currentLocation
    /// Saved in Impostazioni; a change applies to the current search too,
    /// and to the Apple Watch settings (overwriting a watch-only choice).
    var preferences = SearchPreferences.load() {
        didSet {
            preferences.save()
            WatchSettingsSync.shared.update(WatchSearchSettings(preferences: preferences))
            filters.select(fuel: preferences.fuel)
            filters.radiusKm = preferences.radiusKm
        }
    }
    /// Start from the saved preferences; changes last until the app quits.
    var filters = SearchPreferences.load().filters

    /// Last successful search; kept on screen while a new one runs.
    private(set) var result: NearbySearchResult?
    private(set) var problem: Problem?
    private(set) var isLoading = false

    let location = LocationProvider()

    @ObservationIgnored private var generation = 0

    var key: Key {
        Key(origin: origin, filters: filters,
            locationDenied: origin == .currentLocation && location.isDenied)
    }

    func search(using client: MyPBClient) async {
        generation += 1
        let current = generation
        isLoading = true
        defer { if current == generation { isLoading = false } }

        let latitude: Double, longitude: Double
        switch origin {
        case .currentLocation:
            do {
                let fix = try await location.currentLocation()
                latitude = fix.coordinate.latitude
                longitude = fix.coordinate.longitude
            } catch {
                guard current == generation else { return }
                result = nil
                problem = error == .denied ? .locationDenied : .locationUnavailable
                return
            }
        case .place(let place):
            latitude = place.latitude
            longitude = place.longitude
        }
        guard current == generation, !Task.isCancelled else { return }

        do {
            let response = try await client.nearbyStations(
                filters.search(latitude: latitude, longitude: longitude))
            guard current == generation else { return }
            result = response
            problem = nil
        } catch {
            guard current == generation, !Task.isCancelled else { return }
            problem = .message(error.localizedDescription)
        }
    }
}
