import SwiftUI

/// Colours of the highlighted station ("Il più economico in zona", or "Il più
/// vicino" for Elettrico), shared by iPhone and Watch.
extension Color {
    /// Marks the highlighted station: its label, card and map pin.
    static let cheapest = Color.green

    /// The light mint of the iPhone's cheapest card: `cheapest` at 12% over
    /// the light grouped-list background. The watch is always dark, so it
    /// paints this opaque (with dark text) to look the same.
    static let cheapestCard = Color(red: 219 / 255, green: 237 / 255, blue: 228 / 255)
}
