import MyPBKit

/// SF Symbols and labels for fuel and charging stations, shared by iPhone
/// and Watch.
extension Fuel {
    var symbol: String { isElectric ? "ev.charger.fill" : "fuelpump.fill" }
}

extension Station {
    var symbol: String { isChargingStation ? "ev.charger.fill" : "fuelpump.fill" }
}

extension NearbySearchResult.Highlight {
    var title: String {
        switch self {
        case .cheapest: "Il più economico in zona"
        case .nearest: "Il più vicino"
        }
    }

    var symbol: String {
        switch self {
        case .cheapest: "tag.fill"
        case .nearest: "location.fill"
        }
    }
}
