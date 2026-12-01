import Foundation

/// The search defaults the user saves in the iPhone app's Impostazioni:
/// every launch starts from these, and "Ripristina predefiniti" goes back
/// to them. Changes made on the search screen itself last until the app
/// quits; only these are stored.
public struct SearchPreferences: Sendable, Hashable, Codable {
    public var fuel: Fuel
    public var radiusKm: Double

    /// Web app defaults: Benzina, 2 km.
    public init(fuel: Fuel = .benzina, radiusKm: Double = 2) {
        self.fuel = fuel
        self.radiusKm = radiusKm
    }

    /// Filters for a new search: these defaults, everything else as in the web app.
    public var filters: SearchFilters {
        SearchFilters(fuel: fuel, radiusKm: radiusKm)
    }

    // MARK: - Persistence

    static let defaultsKey = "searchPreferences"

    /// Saved preferences. When there are none yet, the fuel and radius of
    /// the filters earlier builds saved after every search, so an update
    /// keeps what the user had chosen; otherwise (or when unreadable) the
    /// defaults.
    public static func load(from defaults: UserDefaults = .standard) -> SearchPreferences {
        if let data = defaults.data(forKey: defaultsKey),
           let preferences = try? JSONDecoder().decode(SearchPreferences.self, from: data) {
            return preferences
        }
        let legacy = SearchFilters.load(from: defaults)
        return SearchPreferences(fuel: legacy.fuel, radiusKm: legacy.radiusKm)
    }

    public func save(to defaults: UserDefaults = .standard) {
        if let data = try? JSONEncoder().encode(self) {
            defaults.set(data, forKey: Self.defaultsKey)
        }
    }
}
