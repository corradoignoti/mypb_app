import Foundation

/// Number formatting matching the web app: Italian decimals, up to 3 digits
/// (`1,959`, `0,933`), "-" for missing values.
public enum MyPBFormat {
    private static let italian = Locale(identifier: "it_IT")

    public static func number(_ value: Double?, maxFractionDigits: Int = 3) -> String {
        guard let value else { return "-" }
        return value.formatted(
            .number.locale(italian).precision(.fractionLength(0...maxFractionDigits)))
    }

    /// "1,898 €/l"-style price; always 3 decimals, as fuel prices are quoted.
    public static func price(_ value: Double?) -> String {
        guard let value else { return "-" }
        return value.formatted(.number.locale(italian).precision(.fractionLength(3))) + " €"
    }

    /// "0,93 km" / "12,5 km".
    public static func distance(_ km: Double) -> String {
        number(km, maxFractionDigits: km < 10 ? 2 : 1) + " km"
    }

    /// MIMIT registry strings are mostly ALL CAPS ("VIA ROMA 1", "SANT'ANGELO").
    /// Those become "Via Roma 1" / "Sant'Angelo"; mixed-case strings (brands
    /// like "Api-Ip") are returned untouched.
    public static func displayCase(_ text: String) -> String {
        guard text == text.uppercased(with: italian) else { return text }
        var result = ""
        var capitalizeNext = true
        for ch in text.lowercased(with: italian) {
            result += capitalizeNext ? String(ch).uppercased(with: italian) : String(ch)
            capitalizeNext = !ch.isLetter
        }
        return result
    }

    /// "1,967": a price without currency or unit, always 3 decimals.
    public static func priceValue(_ value: Double?) -> String {
        guard let value else { return "-" }
        return value.formatted(.number.locale(italian).precision(.fractionLength(3)))
    }

    /// "€/l", or "€/kg" for the fuels MIMIT prices by weight (Metano, GNL).
    public static func unit(forFuel fuel: String) -> String {
        let f = fuel.lowercased()
        return f.contains("metano") || f.contains("gnl") || f.contains("lng") ? "€/kg" : "€/l"
    }

    /// "1,967 €/l" / "1,439 €/kg"; "-" for a missing value.
    public static func price(_ value: Double?, fuel: String) -> String {
        guard let value else { return "-" }
        return value.formatted(.number.locale(italian).precision(.fractionLength(3))) + " " + unit(forFuel: fuel)
    }

    /// Price change with its sign: "+0,020", "−0,015" (true minus), "0,000".
    public static func signedPrice(_ value: Double) -> String {
        let digits = abs(value).formatted(.number.locale(italian).precision(.fractionLength(3)))
        return value > 0 ? "+" + digits : value < 0 ? "−" + digits : digits
    }

    /// Percent change with its sign: "+1,05%", "−0,4%".
    public static func signedPercent(_ value: Double) -> String {
        let digits = abs(value).formatted(.number.locale(italian).precision(.fractionLength(0...2)))
        return (value > 0 ? "+" : value < 0 ? "−" : "") + digits + "%"
    }

    /// "05/09/2026", Italian time.
    public static func day(_ date: Date) -> String { dayFormatter("dd/MM/yyyy").string(from: date) }

    /// "05/09", Italian time.
    public static func shortDay(_ date: Date) -> String { dayFormatter("dd/MM").string(from: date) }

    private static func dayFormatter(_ format: String) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = MyPBDate.rome
        f.dateFormat = format
        return f
    }

    /// "16/11/2026 07:22", shown in Italian time like the source data.
    public static func dateTime(_ date: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = MyPBDate.rome
        f.dateFormat = "dd/MM/yyyy HH:mm"
        return f.string(from: date)
    }
}

extension Station {
    /// "Union - Trionfale"; falls back to the brand, then the id.
    public var displayName: String {
        if let name, !name.isEmpty { return MyPBFormat.displayCase(name) }
        if let brand, !brand.isEmpty { return brand }
        return "Impianto \(id)"
    }

    /// "Trionfale 10019 00136, Roma".
    public var displayAddress: String? {
        let parts = [address, city]
            .compactMap { $0?.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
            .map(MyPBFormat.displayCase)
        return parts.isEmpty ? nil : parts.joined(separator: ", ")
    }

    /// "Roma (RM)".
    public var displayCity: String? {
        guard let city, !city.isEmpty else { return nil }
        let name = MyPBFormat.displayCase(city)
        guard let province, !province.isEmpty else { return name }
        return "\(name) (\(province))"
    }
}

/// Date parsing for the formats the API emits. Italian local times are
/// interpreted in Europe/Rome.
public enum MyPBDate {
    static let rome = TimeZone(identifier: "Europe/Rome")!

    private static func formatter(_ format: String, timeZone: TimeZone) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = timeZone
        f.dateFormat = format
        return f
    }

    /// "19/11/2026 08:01:17"
    public static func parseItalianDateTime(_ text: String) -> Date? {
        formatter("dd/MM/yyyy HH:mm:ss", timeZone: rome).date(from: text.trimmingCharacters(in: .whitespaces))
    }

    /// "2026-11-19" or "19/11/2026" (the MIMIT banner format has varied).
    public static func parseDay(_ text: String) -> Date? {
        let t = text.trimmingCharacters(in: .whitespaces)
        return formatter("yyyy-MM-dd", timeZone: rome).date(from: t)
            ?? formatter("dd/MM/yyyy", timeZone: rome).date(from: t)
    }

    /// "2026-09-05": the API's day format, in Italian time.
    public static func isoDay(_ date: Date) -> String {
        formatter("yyyy-MM-dd", timeZone: rome).string(from: date)
    }

    /// "2026-11-21T07:55:02+00:00"
    public static func parseISO8601(_ text: String) -> Date? {
        ISO8601DateFormatter().date(from: text)
    }
}
