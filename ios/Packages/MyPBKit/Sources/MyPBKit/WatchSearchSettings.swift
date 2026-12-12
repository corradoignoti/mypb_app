import Foundation

/// The Apple Watch search settings (fuel and radius), chosen in the iPhone
/// app's Impostazioni and sent to the watch (and back, when the fuel is
/// changed on the watch).
///
/// Rules: they start as the iPhone's saved defaults; changing those defaults
/// changes these too; changing only these leaves the iPhone alone. Both
/// devices keep a copy and exchange it whenever it changes, so `changedAt`
/// decides which copy wins: a late delivery of an older change never
/// overwrites a newer one.
public struct WatchSearchSettings: Sendable, Hashable, Codable {
    public var fuel: Fuel
    public var radiusKm: Double
    /// When these values were chosen, on whichever device.
    public var changedAt: Date

    public init(fuel: Fuel = .benzina, radiusKm: Double = 2, changedAt: Date = .distantPast) {
        self.fuel = fuel
        self.radiusKm = radiusKm
        self.changedAt = changedAt
    }

    /// The same values as the iPhone's saved defaults.
    public init(preferences: SearchPreferences, changedAt: Date = .now) {
        self.init(fuel: preferences.fuel, radiusKm: preferences.radiusKm, changedAt: changedAt)
    }

    /// Filters for a watch search: this fuel and radius, everything else default.
    public var filters: SearchFilters { SearchFilters(fuel: fuel, radiusKm: radiusKm) }

    /// `other` if it is a newer change than `self`, otherwise `self`.
    public func merged(with other: WatchSearchSettings) -> WatchSearchSettings {
        other.changedAt > changedAt ? other : self
    }

    // MARK: - Transfer between the devices

    /// Key of the encoded settings in the WatchConnectivity application context.
    public static let contextKey = "watchSearchSettings"

    /// JSON for the application context (property-list safe as `Data`).
    public func encoded() -> Data? { try? JSONEncoder().encode(self) }

    /// Settings sent by the other device; nil when missing or unreadable
    /// (e.g. a fuel this app version doesn't know).
    public init?(encoded data: Data?) {
        guard let data, let settings = try? JSONDecoder().decode(Self.self, from: data) else { return nil }
        self = settings
    }

    // MARK: - Persistence

    static let defaultsKey = "watchSearchSettings"

    /// Saved settings, or nil when there are none yet (or unreadable).
    public static func load(from defaults: UserDefaults = .standard) -> WatchSearchSettings? {
        WatchSearchSettings(encoded: defaults.data(forKey: defaultsKey))
    }

    public func save(to defaults: UserDefaults = .standard) {
        if let data = encoded() { defaults.set(data, forKey: Self.defaultsKey) }
    }
}
