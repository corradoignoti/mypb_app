import Foundation
import Testing
@testable import MyPBKit

// Fixtures: real production responses of /v1/gestore/54235/storico.
//   storico.json        custom range 2026-09-01..30 (MIMIT has no data on 09-05)
//   storico_vuoto.json  custom range 2026-10-01..31, before the Q4 archive: no data at all

private func fixture(_ name: String) throws -> Data {
    let url = try #require(Bundle.module.url(forResource: name, withExtension: "json", subdirectory: "Fixtures"))
    return try Data(contentsOf: url)
}

private func day(_ text: String) -> Date { MyPBDate.parseDay(text)! }

/// Records the URLs a stubbed client requested (requests run one at a time in these tests).
private final class RequestLog: @unchecked Sendable {
    var urls: [URL] = []
}

@Suite("Price history")
struct PriceHistoryTests {
    @Test func decodesSeriesPointsAndStats() throws {
        let history = try JSONDecoder().decode(PriceHistory.self, from: fixture("storico"))
        #expect(history.stationID == "54235")
        #expect(history.from == day("2026-09-01"))
        #expect(history.to == day("2026-09-30"))
        #expect(history.availableDays == 29)
        #expect(!history.isPeriodWithoutData)
        #expect(history.fuels == ["Benzina", "Gasolio"])

        let benzina = try #require(history.series(fuel: "Benzina").first)
        #expect(benzina.isSelfService)
        #expect(benzina.serviceName == "Self")
        #expect(benzina.points.count == 30)
        #expect(benzina.points.first?.day == day("2026-09-01"))
        // a day without data is a point with no price, not a missing point
        let gap = try #require(benzina.points.first { $0.day == day("2026-09-05") })
        #expect(gap.price == nil)

        let stats = benzina.stats
        #expect(stats.minimum == 1.967)
        #expect(stats.minimumDay == day("2026-09-01"))
        #expect(stats.maximum == 2.157)
        #expect(stats.changePercent == 9.66)
        #expect(stats.daysWithData == 29)
        #expect(stats.totalDays == 30)
        #expect(stats.isPartial)
    }

    @Test func segmentsBreakOnDaysWithoutData() throws {
        let history = try JSONDecoder().decode(PriceHistory.self, from: fixture("storico"))
        let benzina = try #require(history.series(fuel: "Benzina").first)
        let segments = benzina.segments
        #expect(segments.count == 2)
        #expect(segments[0].map(\.day) == [day("2026-09-01"), day("2026-09-02"), day("2026-09-03"), day("2026-09-04")])
        #expect(segments[1].first?.day == day("2026-09-06"))
        #expect(segments.joined().allSatisfy { $0.price != nil })
        #expect(benzina.lastPriced?.day == day("2026-09-30"))
    }

    @Test func periodWithoutAnyData() throws {
        let history = try JSONDecoder().decode(PriceHistory.self, from: fixture("storico_vuoto"))
        #expect(history.series.isEmpty)
        #expect(history.availableDays == 0)
        #expect(history.isPeriodWithoutData)
        #expect(history.fuels.isEmpty)
    }

    @Test func stationWithoutPricesIsNotAPeriodWithoutData() throws {
        let json = #"{"idImpianto":"1","periodo":"anno","dal":"2025-12-07","al":"2026-12-06","giorniDisponibili":300,"serie":[]}"#
        let history = try JSONDecoder().decode(PriceHistory.self, from: Data(json.utf8))
        #expect(!history.isPeriodWithoutData)
    }

    @Test func toleratesBackendWithoutAvailableDaysAndLooseTypes() throws {
        // API before giorniDisponibili; numbers as strings, isSelf as a number
        let json = #"""
        {"idImpianto":7,"periodo":"settimana","dal":"2026-11-30","al":"2026-12-06","serie":[
          {"carburante":"GPL","isSelf":0,"punti":[{"data":"2026-12-05","prezzo":"0,849"},{"data":"2026-12-06","prezzo":null}],
           "statistiche":{"min":"0.849","dataMin":"2026-12-05","max":0.849,"dataMax":null,"media":0.849,"primo":0.849,
             "ultimo":0.849,"variazioneAssoluta":0.0,"variazionePerc":0.0,"giorniConDati":"1","giorniTotali":2.0}}]}
        """#
        let history = try JSONDecoder().decode(PriceHistory.self, from: Data(json.utf8))
        #expect(history.stationID == "7")
        #expect(history.availableDays == nil)
        #expect(!history.isPeriodWithoutData)
        let gpl = try #require(history.series.first)
        #expect(!gpl.isSelfService)
        #expect(gpl.points.first?.price == 0.849)
        #expect(gpl.stats.minimum == 0.849)
        #expect(gpl.stats.maximumDay == nil)
        #expect(gpl.stats.daysWithData == 1)
        #expect(gpl.stats.totalDays == 2)
    }

    @Test func selfFirstAndPreferredFuelOrder() {
        let stats = PriceStats(
            minimum: nil, minimumDay: nil, maximum: nil, maximumDay: nil, average: nil, first: nil, last: nil,
            change: nil, changePercent: nil, daysWithData: 0, totalDays: 0)
        let series = [
            PriceSeries(fuel: "HVO", isSelfService: false, points: [], stats: stats),
            PriceSeries(fuel: "Metano", isSelfService: false, points: [], stats: stats),
            PriceSeries(fuel: "Benzina", isSelfService: false, points: [], stats: stats),
            PriceSeries(fuel: "Benzina", isSelfService: true, points: [], stats: stats),
            PriceSeries(fuel: "Blue Diesel", isSelfService: true, points: [], stats: stats),
        ]
        let history = PriceHistory(stationID: "1", from: .now, to: .now, availableDays: 1, series: series)
        #expect(history.fuels == ["Benzina", "Metano", "Blue Diesel", "HVO"])
        #expect(history.series(fuel: "Benzina").map(\.serviceName) == ["Self", "Servito"])
    }

    @Test func requestsPeriods() async throws {
        let body = try fixture("storico")
        let log = RequestLog()
        let client = MyPBClient(baseURL: URL(string: "https://example.test/v1")!) { request in
            let url = request.url!
            log.urls.append(url)
            return (body, HTTPURLResponse(url: url, statusCode: 200, httpVersion: nil, headerFields: nil)!)
        }
        _ = try await client.priceHistory(id: "54235", period: .week)
        _ = try await client.priceHistory(id: "54235", period: .month)
        _ = try await client.priceHistory(id: "54235", period: .year)
        _ = try await client.priceHistory(id: "54235", period: .custom(from: day("2026-09-01"), to: day("2026-09-30")))
        #expect(log.urls.allSatisfy { $0.path == "/v1/gestore/54235/storico" })
        let queries = log.urls.map { url in
            let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
            return Dictionary(uniqueKeysWithValues: items.map { ($0.name, $0.value ?? "") })
        }
        #expect(queries == [
            ["periodo": "settimana"],
            ["periodo": "mese"],
            ["periodo": "anno"],
            ["periodo": "custom", "dal": "2026-09-01", "al": "2026-09-30"],
        ])
    }

    @Test func mapsUnavailableHistory() async {
        let client = MyPBClient(baseURL: URL(string: "https://example.test")!) { request in
            (Data(#"{"error":"price history is not available"}"#.utf8),
             HTTPURLResponse(url: request.url!, statusCode: 503, httpVersion: nil, headerFields: nil)!)
        }
        await #expect(throws: MyPBError.server(status: 503)) {
            try await client.priceHistory(id: "1", period: .year)
        }
    }

    @Test func customRangeIsTheLast365Days() {
        let now = MyPBDate.parseItalianDateTime("06/12/2026 23:30:00")!
        let range = HistoryPeriod.customRange(now: now)
        #expect(range.upperBound == day("2026-12-06"))
        #expect(range.lowerBound == day("2025-12-06"))
    }

    @Test func formatting() {
        #expect(MyPBFormat.unit(forFuel: "Benzina") == "€/l")
        #expect(MyPBFormat.unit(forFuel: "Metano") == "€/kg")
        #expect(MyPBFormat.unit(forFuel: "L-GNC") == "€/l")
        #expect(MyPBFormat.price(1.967, fuel: "Benzina") == "1,967 €/l")
        #expect(MyPBFormat.price(nil, fuel: "Benzina") == "-")
        #expect(MyPBFormat.priceValue(1.9) == "1,900")
        #expect(MyPBFormat.signedPrice(0.02) == "+0,020")
        #expect(MyPBFormat.signedPrice(-0.015) == "−0,015")
        #expect(MyPBFormat.signedPrice(0) == "0,000")
        #expect(MyPBFormat.signedPercent(1.05) == "+1,05%")
        #expect(MyPBFormat.signedPercent(-0.4) == "−0,4%")
        #expect(MyPBFormat.day(day("2026-09-05")) == "05/09/2026")
        #expect(MyPBFormat.shortDay(day("2026-09-05")) == "05/09")
        #expect(MyPBDate.isoDay(day("2026-09-05")) == "2026-09-05")
    }
}
