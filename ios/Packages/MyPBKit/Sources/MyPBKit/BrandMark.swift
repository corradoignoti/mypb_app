import Foundation

/// What the apps draw next to a station's brand (bandiera), as in the web
/// frontend: the brand logo named by the API's `bandieraLogo`, or a circle
/// with the brand's initial, coloured by a hash of the name.
///
/// The logos are SVG files served at `/v1/logos/<file>`, but iOS and watchOS
/// have no public API to render a downloaded SVG, so the apps bundle the same
/// files (ios/Common/BrandLogos.xcassets) and look them up by name. A logo the
/// backend adds later shows the initial until the app ships it too.
public enum BrandMark {
    /// Asset name for a `bandieraLogo` value: "eni.svg" -> "eni". Nil for
    /// nil/empty values or anything that isn't a plain file name.
    public static func logoName(forFile file: String?) -> String? {
        guard let file = file?.trimmingCharacters(in: .whitespaces), !file.isEmpty,
              !file.contains("/") else { return nil }
        let name = (file as NSString).deletingPathExtension.lowercased()
        return name.isEmpty ? nil : name
    }

    /// Uppercased first character of the brand, "?" when there is none.
    public static func initial(of brand: String?) -> String {
        let name = brand?.trimmingCharacters(in: .whitespaces) ?? ""
        return name.first.map { String($0).uppercased() } ?? "?"
    }

    /// Hue in degrees (0..<360) for the initial's circle. Same hash as the
    /// web frontend's `brandHue` (over the lowercased, trimmed name), so a
    /// brand gets the same colour everywhere.
    public static func hue(of brand: String?) -> Int {
        let name = (brand?.trimmingCharacters(in: .whitespaces) ?? "").lowercased()
        var h: UInt32 = 0
        for scalar in name.unicodeScalars {
            h = h &* 31 &+ scalar.value
        }
        return Int(h % 360)
    }
}
