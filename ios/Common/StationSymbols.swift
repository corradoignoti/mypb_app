import MyPBKit

/// SF Symbols for fuel and charging stations, shared by iPhone and Watch.
extension Fuel {
    var symbol: String { isElectric ? "ev.charger.fill" : "fuelpump.fill" }
}

extension Station {
    var symbol: String { isChargingStation ? "ev.charger.fill" : "fuelpump.fill" }
}
