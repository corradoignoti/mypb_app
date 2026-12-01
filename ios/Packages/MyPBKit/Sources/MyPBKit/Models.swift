import Foundation

// Swift mirrors of the MyPB API responses (see mypb-api/app.py).
//
// The API is loosely typed: every db column is TEXT, so coordinates and the
// prices in /gestore arrive as strings, while /aroundme returns `prezzo` and
// `distanceKm` as numbers. Decoding here is tolerant (string or number) so a
// backend fix to proper numbers won't break shipped apps.

/// Registry data for one fuel station ("impianto").
public struct Station: Sendable, Hashable, Identifiable {
    public let id: String
    public let operatorName: String?   // gestore
    public let brand: String?          // bandiera
    /// bandieraLogo: file name of the brand logo ("eni.svg"), nil when the
    /// brand has none. See `BrandMark`.
    public let logoFile: String?
    public let kind: String?           // tipoImpianto (Stradale, Autostradale, ...)
    public let name: String?           // nomeImpianto
    public let address: String?        // indirizzo
    public let city: String?           // comune
    public let province: String?       // provincia
    public let latitude: Double?
    public let longitude: Double?

    public init(
        id: String, operatorName: String? = nil, brand: String? = nil, logoFile: String? = nil, kind: String? = nil,
        name: String? = nil, address: String? = nil, city: String? = nil, province: String? = nil,
        latitude: Double? = nil, longitude: Double? = nil
    ) {
        self.id = id
        self.operatorName = operatorName
        self.brand = brand
        self.logoFile = logoFile
        self.kind = kind
        self.name = name
        self.address = address
        self.city = city
        self.province = province
        self.latitude = latitude
        self.longitude = longitude
    }

    /// Both coordinates, when present and valid.
    public var coordinate: (latitude: Double, longitude: Double)? {
        guard let latitude, let longitude else { return nil }
        return (latitude, longitude)
    }
}

extension Station: Decodable {
    enum CodingKeys: String, CodingKey {
        case idImpianto, gestore, bandiera, bandieraLogo, tipoImpianto, nomeImpianto
        case indirizzo, comune, provincia, latitudine, longitudine
    }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeLossyString(forKey: .idImpianto)
        operatorName = try c.decodeIfPresent(String.self, forKey: .gestore)
        brand = try c.decodeIfPresent(String.self, forKey: .bandiera)
        // optional extra: never fail a station over it (absent before the API added it)
        logoFile = (try? c.decodeIfPresent(String.self, forKey: .bandieraLogo)) ?? nil
        kind = try c.decodeIfPresent(String.self, forKey: .tipoImpianto)
        name = try c.decodeIfPresent(String.self, forKey: .nomeImpianto)
        address = try c.decodeIfPresent(String.self, forKey: .indirizzo)
        city = try c.decodeIfPresent(String.self, forKey: .comune)
        province = try c.decodeIfPresent(String.self, forKey: .provincia)
        latitude = c.decodeLossyDouble(forKey: .latitudine)
        longitude = c.decodeLossyDouble(forKey: .longitudine)
    }
}

/// One result of `/aroundme`: a station plus its distance and (for
/// `sort=price`) its lowest price for the requested fuel.
public struct NearbyStation: Sendable, Hashable, Identifiable, Decodable {
    public let station: Station
    public let distanceKm: Double
    /// Lowest price for the requested fuel; `nil` when the station has no
    /// price for it, or when the search was sorted alphabetically.
    public let price: Double?

    public var id: String { station.id }

    enum CodingKeys: String, CodingKey { case distanceKm, prezzo }

    public init(station: Station, distanceKm: Double, price: Double?) {
        self.station = station
        self.distanceKm = distanceKm
        self.price = price
    }

    public init(from decoder: any Decoder) throws {
        station = try Station(from: decoder)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        guard let distance = c.decodeLossyDouble(forKey: .distanceKm) else {
            throw DecodingError.dataCorruptedError(
                forKey: .distanceKm, in: c, debugDescription: "distanceKm missing or not a number")
        }
        distanceKm = distance
        price = c.decodeLossyDouble(forKey: .prezzo)
    }
}

public struct NearbySearchResult: Sendable, Hashable, Decodable {
    public struct Center: Sendable, Hashable, Decodable {
        public let lat: Double
        public let lon: Double
    }

    public let center: Center
    public let radiusKm: Double
    public let sort: SortMode
    public let order: SortOrder
    /// Number of results returned.
    public let count: Int
    /// Stations within the radius before `limit`; nil from API versions
    /// without `limit`.
    public let total: Int?
    public let results: [NearbyStation]

    /// True when `limit` dropped some stations within the radius.
    public var isTruncated: Bool { (total ?? count) > count }

    /// The station with the lowest price for the searched fuel, with its
    /// 1-based position in `results` (the rank shown on list rows and pins).
    /// Ties go to the nearest. `nil` when no result has a price (alphabetical
    /// sort, or no station sells the fuel), and when the results are the
    /// most expensive ones cut by `limit`: the real cheapest isn't among them.
    public var cheapest: (rank: Int, item: NearbyStation)? {
        if isTruncated && order == .descending { return nil }
        return results.enumerated()
            .compactMap { index, item in item.price.map { (rank: index + 1, item: item, price: $0) } }
            .min { ($0.price, $0.item.distanceKm) < ($1.price, $1.item.distanceKm) }
            .map { (rank: $0.rank, item: $0.item) }
    }
}

/// A single price line of a station (`/gestore` → `prezzi[]`).
public struct FuelPrice: Sendable, Hashable, Decodable {
    /// descCarburante as sent by MIMIT (e.g. "Benzina", "Gasolio", "HiQ Perform+").
    public let fuel: String
    public let price: Double?
    public let isSelfService: Bool
    /// Raw "dd/MM/yyyy HH:mm:ss" (Italian local time) as sent by the API.
    public let communicatedAtText: String?

    public var communicatedAt: Date? { communicatedAtText.flatMap(MyPBDate.parseItalianDateTime) }

    enum CodingKeys: String, CodingKey { case carburante, prezzo, isSelf, dataComunicazione }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        fuel = try c.decode(String.self, forKey: .carburante)
        price = c.decodeLossyDouble(forKey: .prezzo)
        isSelfService = (try? c.decodeLossyString(forKey: .isSelf)) == "1"
        communicatedAtText = try c.decodeIfPresent(String.self, forKey: .dataComunicazione)
    }
}

/// `/gestore/<id>`: registry data + every price of one station.
public struct StationDetail: Sendable, Hashable, Decodable {
    public let station: Station
    public let prices: [FuelPrice]

    enum CodingKeys: String, CodingKey { case prezzi }

    public init(from decoder: any Decoder) throws {
        station = try Station(from: decoder)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        prices = try c.decodeIfPresent([FuelPrice].self, forKey: .prezzi) ?? []
    }
}

/// `/status`: when prices were last updated. Every field may be null.
public struct PriceStatus: Sendable, Hashable, Decodable {
    /// MIMIT extraction date, as found in the CSV banner (ISO or Italian format).
    public let extractionDateText: String?
    /// ISO 8601 UTC timestamp of the import into mypb.db.
    public let importedAtText: String?
    /// Most recent dtComu among prices ("dd/MM/yyyy HH:mm:ss").
    public let lastCommunicationText: String?

    public var extractionDate: Date? { extractionDateText.flatMap(MyPBDate.parseDay) }
    public var importedAt: Date? { importedAtText.flatMap(MyPBDate.parseISO8601) }
    public var lastCommunication: Date? { lastCommunicationText.flatMap(MyPBDate.parseItalianDateTime) }

    enum CodingKeys: String, CodingKey {
        case extractionDateText = "dataEstrazione"
        case importedAtText = "dataImportazione"
        case lastCommunicationText = "ultimaComunicazione"
    }
}

/// Error body returned by the API on 4xx: `{"error": "..."}`.
struct APIErrorBody: Decodable {
    let error: String
}

// MARK: - Lossy decoding helpers

extension KeyedDecodingContainer {
    /// Decodes a Double sent either as a JSON number or as a numeric string.
    /// Returns nil for missing, null, empty or non-numeric values.
    func decodeLossyDouble(forKey key: Key) -> Double? {
        if let d = try? decodeIfPresent(Double.self, forKey: key) { return d }
        if let s = try? decodeIfPresent(String.self, forKey: key) {
            return Double(s.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: "."))
        }
        return nil
    }

    /// Decodes a String sent either as a JSON string or as a number.
    func decodeLossyString(forKey key: Key) throws -> String {
        if let s = try? decode(String.self, forKey: key) { return s }
        if let i = try? decode(Int.self, forKey: key) { return String(i) }
        return try decode(String.self, forKey: key) // rethrows the original error
    }
}
