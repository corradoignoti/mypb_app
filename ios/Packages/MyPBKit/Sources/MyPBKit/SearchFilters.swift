import Foundation

/// The user-tunable part of a nearby search (everything but the position).
/// The watch app persists these between launches so its fuel sticks; the
/// iPhone app keeps them for the session and stores `SearchPreferences`.
public struct SearchFilters: Sendable, Hashable, Codable {
    public var fuel: Fuel
    public var radiusKm: Double
    public var sort: SortMode
    public var order: SortOrder
    public var service: ServiceType?
    /// Charging power filter, used instead of `service` with Elettrico.
    public var power: ChargingPower?

    /// Radius choices offered in the UI (the web app takes any number;
    /// the backend has no cap, so stay reasonable).
    public static let radiusChoices: [Double] = [1, 2, 5, 10, 20]

    /// Max results per search: a 20 km radius in a city returns hundreds
    /// of stations, more than a list or map can usefully show.
    public static let resultLimit = 50

    /// Web app defaults: Benzina, 2 km, cheapest first, any service type.
    public init(
        fuel: Fuel = .benzina, radiusKm: Double = 2, sort: SortMode = .price,
        order: SortOrder = .ascending, service: ServiceType? = nil, power: ChargingPower? = nil
    ) {
        self.fuel = fuel
        self.radiusKm = radiusKm
        self.sort = sort
        self.order = order
        self.service = service
        self.power = power
    }

    /// Changes the fuel. Moving between fuels and Elettrico clears the
    /// self/servito and power filters, which only apply to one side.
    public mutating func select(fuel newFuel: Fuel) {
        if newFuel.isElectric != fuel.isElectric {
            service = nil
            power = nil
        }
        fuel = newFuel
    }

    public func search(latitude: Double, longitude: Double) -> NearbySearch {
        NearbySearch(
            latitude: latitude, longitude: longitude, radiusKm: radiusKm,
            sort: sort, order: order, fuel: fuel, service: service,
            power: power, limit: Self.resultLimit)
    }

    // MARK: - Persistence

    static let defaultsKey = "searchFilters"

    /// Saved filters, or the defaults when nothing (or something unreadable,
    /// e.g. from a future app version) is stored.
    public static func load(from defaults: UserDefaults = .standard) -> SearchFilters {
        guard let data = defaults.data(forKey: defaultsKey),
              let filters = try? JSONDecoder().decode(SearchFilters.self, from: data)
        else { return SearchFilters() }
        return filters
    }

    public func save(to defaults: UserDefaults = .standard) {
        if let data = try? JSONEncoder().encode(self) {
            defaults.set(data, forKey: Self.defaultsKey)
        }
    }
}
