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

    /// "2026-11-21T07:55:02+00:00"
    public static func parseISO8601(_ text: String) -> Date? {
        ISO8601DateFormatter().date(from: text)
    }
}
