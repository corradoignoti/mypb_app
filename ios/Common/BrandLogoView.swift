import MyPBKit
import SwiftUI

/// A station's brand mark, as in the web frontend: the bundled logo for its
/// `bandieraLogo`, or a circle with the brand's initial when there is none.
/// Decorative: callers show the brand name next to it.
///
/// Logos live in `Common/BrandLogos.xcassets` (namespace `BrandLogo`), one
/// image set per backend file, named without `.svg`: copies of the backend's
/// `mypb-api/logos/*.svg` (mapped in `BRAND_LOGOS` in `app.py`), because
/// iOS/watchOS can't render a downloaded SVG. Add a logo here when the backend
/// adds one; until then that brand shows its initial. They are trademarks of
/// their owners, used unmodified from Wikimedia Commons (credited in InfoView).
struct BrandLogoView: View {
    let station: Station
    /// Height of the mark; the logo's width follows its aspect ratio, up to
    /// `maxWidth`.
    var height: CGFloat = 22
    var maxWidth: CGFloat = 52

    var body: some View {
        Group {
            if let logo = Self.logo(for: station.logoFile) {
                // logos are dark/brand-coloured on transparent backgrounds:
                // keep them on white so they stay legible in dark mode
                Image(uiImage: logo)
                    .resizable()
                    .scaledToFit()
                    .padding(.horizontal, 3)
                    .padding(.vertical, 2)
                    .frame(width: boxWidth(for: logo.size), height: height)
                    .background(.white, in: RoundedRectangle(cornerRadius: 4))
                    .overlay(RoundedRectangle(cornerRadius: 4).strokeBorder(.black.opacity(0.08)))
            } else {
                Text(BrandMark.initial(of: station.brand))
                    .font(.system(size: height * 0.55, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: height, height: height)
                    // web: hsl(hue 55% 42%)
                    .background(Circle().fill(Color(
                        hue: Double(BrandMark.hue(of: station.brand)) / 360,
                        saturation: 0.71, brightness: 0.65)))
            }
        }
        .frame(height: height)
        .accessibilityHidden(true)
    }

    /// White box hugging the logo at full height, capped at `maxWidth`
    /// (wide logos then shrink to fit).
    private func boxWidth(for size: CGSize) -> CGFloat {
        guard size.height > 0 else { return maxWidth }
        return min(maxWidth, (height - 4) * size.width / size.height + 6)
    }

    static func logo(for file: String?) -> UIImage? {
        BrandMark.logoName(forFile: file).flatMap { UIImage(named: "BrandLogo/\($0)") }
    }
}

/// `BrandLogoView` in a fixed-width slot, so names next to it line up
/// whatever the logo's aspect ratio.
struct BrandLogoSlot: View {
    let station: Station
    var height: CGFloat = 22
    var width: CGFloat = 52

    var body: some View {
        BrandLogoView(station: station, height: height, maxWidth: width)
            .frame(width: width, alignment: .leading)
    }
}

#Preview {
    VStack(alignment: .leading) {
        ForEach(["eni", "esso", "ip", "lukoil", "q8", "repsol", "tamoil", "nuovo"], id: \.self) { file in
            HStack {
                BrandLogoSlot(station: Station(id: file, brand: file.capitalized, logoFile: "\(file).svg"))
                Text(file.capitalized)
            }
        }
        HStack {
            BrandLogoSlot(station: Station(id: "pb", brand: "Pompe Bianche"))
            Text("Pompe Bianche")
        }
    }
    .padding()
}
