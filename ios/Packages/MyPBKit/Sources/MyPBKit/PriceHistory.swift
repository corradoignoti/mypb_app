import Foundation

// Price history of one station: `/gestore/<id>/storico` (backend repo,
// mypb-api/app.py). One series per (fuel, self/servito), one point per day of
// the period with the 8 a.m. MIMIT price, or nil on days without data, plus
// statistics computed by the server so every client shows the same numbers.

/// Period of the price history. The presets are rolling windows ending today
/// (Italian time); a custom range must lie within the last 365 days.
public enum HistoryPeriod: Sendable, Hashable {
    case week
    case month
    case year
    case custom(from: Date, to: Date)

    /// How far back a custom range may start, as the API enforces.
    public static let maxDaysBack = 365

    /// The days a custom range may span: from 365 days ago to today, Italian time.
    public static func customRange(now: Date = .now) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = MyPBDate.rome
        let today = calendar.startOfDay(for: now)
        let first = calendar.date(byAdding: .day, value: -maxDaysBack, to: today)!
        return first...today
    }

    var queryItems: [URLQueryItem] {
        switch self {
        case .week: [URLQueryItem(name: "periodo", value: "settimana")]
        case .month: [URLQueryItem(name: "periodo", value: "mese")]
        case .year: [URLQueryItem(name: "periodo", value: "anno")]
        case .custom(let from, let to): [
            URLQueryItem(name: "periodo", value: "custom"),
            URLQueryItem(name: "dal", value: MyPBDate.isoDay(from)),
            URLQueryItem(name: "al", value: MyPBDate.isoDay(to)),
        ]
        }
    }
}

/// `/gestore/<id>/storico`: the price history of one station over a period.
public struct PriceHistory: Sendable, Hashable {
    public let stationID: String
    /// First and last day of the period (midnight, Italian time).
    public let from: Date
    public let to: Date
    /// giorniDisponibili: days of the period loaded for any station; 0 means
    /// MIMIT has not published data for the period yet. Nil from backends
    /// that don't send it.
    public let availableDays: Int?
    public let series: [PriceSeries]

    public init(stationID: String, from: Date, to: Date, availableDays: Int?, series: [PriceSeries]) {
        self.stationID = stationID
        self.from = from
        self.to = to
        self.availableDays = availableDays
        self.series = series
    }

    /// No data for anyone in the period (e.g. a quarter MIMIT hasn't
    /// published yet), as opposed to a station without prices.
    public var isPeriodWithoutData: Bool { series.isEmpty && availableDays == 0 }

    /// Fuels with a series: Benzina, Gasolio, GPL, Metano first, then alphabetical.
    public var fuels: [String] {
        Array(Set(series.map(\.fuel))).sorted(by: Self.fuelOrder)
    }

    /// The series of one fuel, self first.
    public func series(fuel: String) -> [PriceSeries] {
        series.filter { $0.fuel == fuel }.sorted { $0.isSelfService && !$1.isSelfService }
    }

    static func fuelOrder(_ a: String, _ b: String) -> Bool {
        let preferred = ["Benzina", "Gasolio", "GPL", "Metano"]
        let ia = preferred.firstIndex(of: a) ?? preferred.count
        let ib = preferred.firstIndex(of: b) ?? preferred.count
        if ia != ib { return ia < ib }
        return a.localizedStandardCompare(b) == .orderedAscending
    }
}

/// The daily prices of one fuel, self or servito, over the period.
public struct PriceSeries: Sendable, Hashable, Identifiable {
    public let fuel: String
    public let isSelfService: Bool
    /// One point per day of the period, in date order.
    public let points: [PricePoint]
    public let stats: PriceStats

    public init(fuel: String, isSelfService: Bool, points: [PricePoint], stats: PriceStats) {
        self.fuel = fuel
        self.isSelfService = isSelfService
        self.points = points
        self.stats = stats
    }

    public var id: String { "\(fuel)|\(isSelfService ? 1 : 0)" }

    /// "Self" / "Servito".
    public var serviceName: String { isSelfService ? "Self" : "Servito" }

    /// Runs of consecutive days with a price: a chart draws each as its own
    /// line, so a day without data breaks it instead of being bridged.
    public var segments: [[PricePoint]] {
        var runs: [[PricePoint]] = []
        var current: [PricePoint] = []
        for point in points {
            if point.price == nil {
                if !current.isEmpty { runs.append(current) }
                current = []
            } else {
                current.append(point)
            }
        }
        if !current.isEmpty { runs.append(current) }
        return runs
    }

    /// The most recent point with a price.
    public var lastPriced: PricePoint? { points.last { $0.price != nil } }
}

/// The 8 a.m. price of one day; nil when there is no data for that day.
public struct PricePoint: Sendable, Hashable, Identifiable {
    /// Midnight of the day, Italian time.
    public let day: Date
    public let price: Double?

    public init(day: Date, price: Double?) {
        self.day = day
        self.price = price
    }

    public var id: Date { day }
}

/// Statistics of one series over the period, as computed by the API.
/// Every value is nil when the series has no price in the period.
public struct PriceStats: Sendable, Hashable {
    public let minimum: Double?
    /// First day with the minimum price.
    public let minimumDay: Date?
    public let maximum: Double?
    /// First day with the maximum price.
    public let maximumDay: Date?
    /// Mean of the daily prices, over the days with data.
    public let average: Double?
    public let first: Double?
    public let last: Double?
    /// last - first.
    public let change: Double?
    /// (last - first) / first * 100.
    public let changePercent: Double?
    public let daysWithData: Int
    public let totalDays: Int

    /// Some days of the period have no price.
    public var isPartial: Bool { daysWithData < totalDays }
}

// MARK: - Decoding

extension PriceHistory: Decodable {
    enum CodingKeys: String, CodingKey {
        case idImpianto, dal, al, giorniDisponibili, serie
    }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        stationID = try c.decodeLossyString(forKey: .idImpianto)
        from = try c.decodeDay(forKey: .dal)
        to = try c.decodeDay(forKey: .al)
        availableDays = c.decodeLossyInt(forKey: .giorniDisponibili)
        series = try c.decodeIfPresent([PriceSeries].self, forKey: .serie) ?? []
    }
}

extension PriceSeries: Decodable {
    enum CodingKeys: String, CodingKey {
        case carburante, isSelf, punti, statistiche
    }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        fuel = try c.decode(String.self, forKey: .carburante)
        isSelfService = (try? c.decodeLossyString(forKey: .isSelf)) == "1"
        points = try c.decodeIfPresent([PricePoint].self, forKey: .punti) ?? []
        stats = try c.decode(PriceStats.self, forKey: .statistiche)
    }
}

extension PricePoint: Decodable {
    enum CodingKeys: String, CodingKey { case data, prezzo }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        day = try c.decodeDay(forKey: .data)
        price = c.decodeLossyDouble(forKey: .prezzo)
    }
}

extension PriceStats: Decodable {
    enum CodingKeys: String, CodingKey {
        case min, dataMin, max, dataMax, media, primo, ultimo
        case variazioneAssoluta, variazionePerc, giorniConDati, giorniTotali
    }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        minimum = c.decodeLossyDouble(forKey: .min)
        minimumDay = c.decodeOptionalDay(forKey: .dataMin)
        maximum = c.decodeLossyDouble(forKey: .max)
        maximumDay = c.decodeOptionalDay(forKey: .dataMax)
        average = c.decodeLossyDouble(forKey: .media)
        first = c.decodeLossyDouble(forKey: .primo)
        last = c.decodeLossyDouble(forKey: .ultimo)
        change = c.decodeLossyDouble(forKey: .variazioneAssoluta)
        changePercent = c.decodeLossyDouble(forKey: .variazionePerc)
        daysWithData = c.decodeLossyInt(forKey: .giorniConDati) ?? 0
        totalDays = c.decodeLossyInt(forKey: .giorniTotali) ?? 0
    }
}

extension KeyedDecodingContainer {
    /// An integer sent as a JSON number (possibly with decimals) or a numeric string.
    func decodeLossyInt(forKey key: Key) -> Int? {
        if let i = try? decodeIfPresent(Int.self, forKey: key) { return i }
        return decodeLossyDouble(forKey: key).map { Int($0) }
    }

    /// A "yyyy-MM-dd" day, or nil when missing, null or not a day.
    func decodeOptionalDay(forKey key: Key) -> Date? {
        guard let text = try? decodeIfPresent(String.self, forKey: key) else { return nil }
        return MyPBDate.parseDay(text)
    }

    /// A "yyyy-MM-dd" day, as midnight in Italian time.
    func decodeDay(forKey key: Key) throws -> Date {
        let text = try decode(String.self, forKey: key)
        guard let day = MyPBDate.parseDay(text) else {
            throw DecodingError.dataCorruptedError(forKey: key, in: self, debugDescription: "not a day: \(text)")
        }
        return day
    }
}
