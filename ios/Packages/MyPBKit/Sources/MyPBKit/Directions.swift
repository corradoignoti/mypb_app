import Foundation

/// "Portami qui": driving-directions links, same as the web app's popups.
public enum Directions {
    public static func appleMaps(latitude: Double, longitude: Double) -> URL {
        url("https://maps.apple.com/", [
            "daddr": "\(coord(latitude)),\(coord(longitude))",
            "dirflg": "d",
        ])
    }

    public static func googleMaps(latitude: Double, longitude: Double) -> URL {
        url("https://www.google.com/maps/dir/", [
            "api": "1",
            "destination": "\(coord(latitude)),\(coord(longitude))",
            "travelmode": "driving",
        ])
    }

    private static func coord(_ v: Double) -> String { NearbySearch.coordinateString(v) }

    private static func url(_ base: String, _ params: KeyValuePairs<String, String>) -> URL {
        var c = URLComponents(string: base)!
        c.queryItems = params.map { URLQueryItem(name: $0.key, value: $0.value) }
        return c.url!
    }
}
