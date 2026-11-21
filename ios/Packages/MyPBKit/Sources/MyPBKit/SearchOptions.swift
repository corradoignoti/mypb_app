import Foundation

/// Fuels offered in the search filter (same set as the web app).
public enum Fuel: String, CaseIterable, Sendable, Codable, Identifiable {
    case benzina = "Benzina"
    case gasolio = "Gasolio"
    case gpl = "GPL"
    case metano = "Metano"

    public var id: String { rawValue }
    /// Value sent as `fuel=` and shown in the UI.
    public var displayName: String { rawValue }
}

public enum SortMode: String, CaseIterable, Sendable, Codable {
    case alphabetical = "alpha"
    case price = "price"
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

/// Parameters of a `/aroundme` search. Defaults match the web app.
public struct NearbySearch: Sendable, Hashable, Codable {
    public var latitude: Double
    public var longitude: Double
    public var radiusKm: Double
    public var sort: SortMode
    public var order: SortOrder
    public var fuel: Fuel
    public var service: ServiceType?
    /// Max number of results. Ignored by API versions without `limit`.
    public var limit: Int?

    public init(
        latitude: Double, longitude: Double, radiusKm: Double = 2,
        sort: SortMode = .price, order: SortOrder = .ascending,
        fuel: Fuel = .benzina, service: ServiceType? = nil, limit: Int? = nil
    ) {
        self.latitude = latitude
        self.longitude = longitude
        self.radiusKm = radiusKm
        self.sort = sort
        self.order = order
        self.fuel = fuel
        self.service = service
        self.limit = limit
    }

    var queryItems: [URLQueryItem] {
        var items = [
            URLQueryItem(name: "lat", value: Self.coordinateString(latitude)),
            URLQueryItem(name: "lon", value: Self.coordinateString(longitude)),
            URLQueryItem(name: "radius", value: String(radiusKm)),
            URLQueryItem(name: "sort", value: sort.rawValue),
            URLQueryItem(name: "order", value: order.rawValue),
        ]
        // like the web app: fuel only matters (and is required) for sort=price
        if sort == .price { items.append(URLQueryItem(name: "fuel", value: fuel.rawValue)) }
        if let service { items.append(URLQueryItem(name: "self", value: service.rawValue)) }
        if let limit { items.append(URLQueryItem(name: "limit", value: String(limit))) }
        return items
    }

    /// 6 decimals (~10 cm), locale-independent.
    static func coordinateString(_ value: Double) -> String {
        String(format: "%.6f", locale: Locale(identifier: "en_US_POSIX"), value)
    }
}
