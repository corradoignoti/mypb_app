import Foundation

/// Fuels offered in the search filter (the web app's set plus Elettrico).
public enum Fuel: String, CaseIterable, Sendable, Codable, Identifiable {
    case benzina = "Benzina"
    case gasolio = "Gasolio"
    case gpl = "GPL"
    case metano = "Metano"
    /// EV charging stations (PUN data): no prices, sorted by distance.
    case elettrico = "Elettrico"

    public var id: String { rawValue }
    /// Value sent as `fuel=` and shown in the UI.
    public var displayName: String { rawValue }
    /// True for charging stations, which have no prices and no self/servito.
    public var isElectric: Bool { self == .elettrico }
}

public enum SortMode: String, CaseIterable, Sendable, Codable {
    case alphabetical = "alpha"
    case price = "price"
    /// Nearest first, no prices. The only sort the API accepts with Elettrico.
    case distance = "distance"
}

public enum SortOrder: String, CaseIterable, Sendable, Codable {
    case ascending = "asc"
    case descending = "desc"
}

/// Self-service vs attended pumps. `nil` in a query means "Tutti".
public enum ServiceType: String, CaseIterable, Sendable, Codable {
    case selfService = "1"
    case attended = "0"   // servito
}

/// Charging power class sent as `potenza=` with Elettrico. `nil` in a query
/// means "Tutte". It replaces `ServiceType` for charging stations.
public enum ChargingPower: String, CaseIterable, Sendable, Codable {
    /// Alternating current.
    case ac
    /// Direct current below 150 kW.
    case dc
    /// Direct current from 150 kW up.
    case hpc

    /// DC power from which a connector counts as HPC, in kW.
    public static let hpcThresholdKw = 150.0

    public var displayName: String { rawValue.uppercased() }
}

/// Parameters of a `/aroundme` search. Defaults match the web app.
public struct NearbySearch: Sendable, Hashable, Codable {
    public var latitude: Double
    public var longitude: Double
    public var radiusKm: Double
    public var sort: SortMode
    public var order: SortOrder
    public var fuel: Fuel
    public var service: ServiceType?
    /// Charging power filter; only sent with Elettrico.
    public var power: ChargingPower?
    /// Max number of results. Ignored by API versions without `limit`.
    public var limit: Int?

    public init(
        latitude: Double, longitude: Double, radiusKm: Double = 2,
        sort: SortMode = .price, order: SortOrder = .ascending,
        fuel: Fuel = .benzina, service: ServiceType? = nil, power: ChargingPower? = nil, limit: Int? = nil
    ) {
        self.latitude = latitude
        self.longitude = longitude
        self.radiusKm = radiusKm
        self.sort = sort
        self.order = order
        self.fuel = fuel
        self.service = service
        self.power = power
        self.limit = limit
    }

    var queryItems: [URLQueryItem] {
        var items = [
            URLQueryItem(name: "lat", value: Self.coordinateString(latitude)),
            URLQueryItem(name: "lon", value: Self.coordinateString(longitude)),
            URLQueryItem(name: "radius", value: String(radiusKm)),
            URLQueryItem(name: "sort", value: effectiveSort.rawValue),
            URLQueryItem(name: "order", value: order.rawValue),
        ]
        // like the web app: fuel only matters (and is required) for sort=price;
        // Elettrico always needs it, or the API returns fuel stations
        if effectiveSort == .price || fuel.isElectric {
            items.append(URLQueryItem(name: "fuel", value: fuel.rawValue))
        }
        // the API rejects self with Elettrico and potenza without it
        if fuel.isElectric {
            if let power { items.append(URLQueryItem(name: "potenza", value: power.rawValue)) }
        } else if let service {
            items.append(URLQueryItem(name: "self", value: service.rawValue))
        }
        if let limit { items.append(URLQueryItem(name: "limit", value: String(limit))) }
        return items
    }

    /// The sort actually requested: Elettrico only accepts `distance`.
    public var effectiveSort: SortMode { fuel.isElectric ? .distance : sort }

    /// 6 decimals (~10 cm), locale-independent.
    static func coordinateString(_ value: Double) -> String {
        String(format: "%.6f", locale: Locale(identifier: "en_US_POSIX"), value)
    }
}
