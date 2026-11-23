import MyPBKit
import SwiftUI

struct StationListView: View {
    let result: NearbySearchResult
    let refresh: () async -> Void

    var body: some View {
        List {
            Section {
                ForEach(Array(result.results.enumerated()), id: \.element.id) { index, item in
                    NavigationLink(value: item.station) {
                        StationRow(rank: index + 1, item: item, showsPrice: result.sort == .price)
                    }
                }
            } header: {
                Text(headerText)
            } footer: {
                PriceStatusFooter()
                    .padding(.top, 24)
            }
        }
        .refreshable { await refresh() }
    }

    private var headerText: String {
        let radius = MyPBFormat.number(result.radiusKm)
        if result.isTruncated, let total = result.total {
            return "Primi \(result.count) di \(total) impianti entro \(radius) km"
        }
        return "\(result.count) impianti entro \(radius) km"
    }
}

struct StationRow: View {
    let rank: Int
    let item: NearbyStation
    let showsPrice: Bool

    var body: some View {
        HStack(spacing: 12) {
            RankBadge(rank: rank)
            BrandLogoSlot(station: item.station, width: 44)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.headline)
                    .lineLimit(1)
                if let address = item.station.displayAddress {
                    Text(address)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 2) {
                if showsPrice {
                    if let price = item.price {
                        Text(MyPBFormat.price(price))
                            .font(.headline)
                            .monospacedDigit()
                    } else {
                        Text("n.d.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                Text(MyPBFormat.distance(item.distanceKm))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }
        }
        .accessibilityElement(children: .combine)
    }

    /// The brand, except for unbranded ("Pompe Bianche") stations, where
    /// every row would read the same: those show the station name.
    private var title: String {
        if let brand = item.station.brand, !brand.isEmpty, brand.caseInsensitiveCompare("Pompe Bianche") != .orderedSame {
            return brand
        }
        return item.station.displayName
    }
}
