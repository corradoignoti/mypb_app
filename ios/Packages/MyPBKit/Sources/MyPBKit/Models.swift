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

    /// EV charging stations (PUN data) have ids starting with "ev-"; MIMIT
    /// fuel station ids are numeric.
    public var isChargingStation: Bool { id.hasPrefix("ev-") }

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
/// `sort=price`) its lowest price for the requested fuel, or (for
/// Elettrico) its highest charging power.
public struct NearbyStation: Sendable, Hashable, Identifiable, Decodable {
    public let station: Station
    public let distanceKm: Double
    /// Lowest price for the requested fuel; `nil` when the station has no
    /// price for it, or when the search was sorted alphabetically.
    public let price: Double?
    /// Highest power among the station's connectors (of the requested power
    /// class, when filtered), in kW. Charging stations only; `nil` when no
    /// connector declares it.
    public let maxPowerKw: Double?

    public var id: String { station.id }

    enum CodingKeys: String, CodingKey { case distanceKm, prezzo, potenzaMaxKw }

    public init(station: Station, distanceKm: Double, price: Double?, maxPowerKw: Double? = nil) {
        self.station = station
        self.distanceKm = distanceKm
        self.price = price
        self.maxPowerKw = maxPowerKw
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
        maxPowerKw = c.decodeLossyDouble(forKey: .potenzaMaxKw)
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

    /// The nearest station, with its 1-based position in `results`. `nil`
    /// when there are no results, and when the results are the farthest ones
    /// cut by `limit`: the real nearest isn't among them.
    public var nearest: (rank: Int, item: NearbyStation)? {
        if isTruncated && order == .descending { return nil }
        return results.enumerated()
            .min { $0.element.distanceKm < $1.element.distanceKm }
            .map { (rank: $0.offset + 1, item: $0.element) }
    }

    /// What the highlighted result stands for.
    public enum Highlight: Sendable { case cheapest, nearest }

    /// The result shown on top of the list and map: the nearest for
    /// `sort=distance` (Elettrico, no prices), the cheapest otherwise.
    public var highlighted: (kind: Highlight, rank: Int, item: NearbyStation)? {
        if sort == .distance {
            return nearest.map { (kind: .nearest, rank: $0.rank, item: $0.item) }
        }
        return cheapest.map { (kind: .cheapest, rank: $0.rank, item: $0.item) }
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

/// One kind of connector of a charging station (`/gestore` → `connettori[]`):
/// the connectors with the same plug, current and power, and how many.
public struct Connector: Sendable, Hashable, Decodable {
    /// OCPI connector standard ("IEC_62196_T2", "CHADEMO"…). See `plugName`.
    public let plug: String
    /// "AC" or "DC".
    public let current: String
    public let powerKw: Double?
    public let count: Int

    public var isDC: Bool { current.uppercased() == "DC" }

    /// The power class the API's `potenza` filter puts this connector in.
    public var powerClass: ChargingPower {
        guard isDC else { return .ac }
        return (powerKw ?? 0) >= ChargingPower.hpcThresholdKw ? .hpc : .dc
    }

    enum CodingKeys: String, CodingKey { case presa, corrente, potenzaKw, quanti }

    public init(plug: String, current: String, powerKw: Double?, count: Int = 1) {
        self.plug = plug
        self.current = current
        self.powerKw = powerKw
        self.count = count
    }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        plug = (try? c.decodeLossyString(forKey: .presa)) ?? ""
        current = (try? c.decodeLossyString(forKey: .corrente)) ?? ""
        powerKw = c.decodeLossyDouble(forKey: .potenzaKw)
        count = c.decodeLossyDouble(forKey: .quanti).map { max(Int($0), 1) } ?? 1
    }
}

/// `/gestore/<id>`: registry data + every price of one station, or the
/// connectors of a charging station (which has no prices).
public struct StationDetail: Sendable, Hashable, Decodable {
    public let station: Station
    public let prices: [FuelPrice]
    /// Charging stations only, highest power first (as sent); empty otherwise.
    public let connectors: [Connector]

    enum CodingKeys: String, CodingKey { case prezzi, connettori }

    public init(from decoder: any Decoder) throws {
        station = try Station(from: decoder)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        prices = try c.decodeIfPresent([FuelPrice].self, forKey: .prezzi) ?? []
        // optional extra: a malformed list never fails the station
        connectors = (try? c.decodeIfPresent([Connector].self, forKey: .connettori)) ?? []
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
    /// ISO 8601 UTC timestamp of the last successful charging data (PUN)
    /// import; absent on backends before Elettrico.
    public let chargingUpdatedAtText: String?

    public var extractionDate: Date? { extractionDateText.flatMap(MyPBDate.parseDay) }
    public var importedAt: Date? { importedAtText.flatMap(MyPBDate.parseISO8601) }
    public var lastCommunication: Date? { lastCommunicationText.flatMap(MyPBDate.parseItalianDateTime) }
    public var chargingUpdatedAt: Date? { chargingUpdatedAtText.flatMap(MyPBDate.parseISO8601) }

    enum CodingKeys: String, CodingKey {
        case extractionDateText = "dataEstrazione"
        case importedAtText = "dataImportazione"
        case lastCommunicationText = "ultimaComunicazione"
        case chargingUpdatedAtText = "ricaricaAggiornataAl"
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
