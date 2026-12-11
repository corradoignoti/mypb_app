import Foundation
import Testing
@testable import MyPBKit

// Fixtures: real production responses of /v1/gestore/54235/storico.
//   storico.json         custom range 2026-09-01..30 (MIMIT has no data on 09-05:
//                        the backend carries 09-04's price, dataPrezzo)
//   storico_vecchio.json the same range from the backend before dataPrezzo
//                        (null on 09-05): the client carries prices itself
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
        // a day without data carries the last recorded price
        let gap = try #require(benzina.points.first { $0.day == day("2026-09-05") })
        let before = try #require(benzina.points.first { $0.day == day("2026-09-04") })
        #expect(gap.price == before.price)
        #expect(gap.priceDay == day("2026-09-04"))
        #expect(gap.isCarried)
        #expect(!before.isCarried)
        #expect(before.priceDay == day("2026-09-04"))
        #expect(benzina.coveredDays == 30)
        #expect(!benzina.hasUncoveredDays)

        let stats = benzina.stats
        #expect(stats.average == 2.075) // carried days included
        #expect(stats.minimum == 1.967)
        #expect(stats.minimumDay == day("2026-09-01"))
        #expect(stats.maximum == 2.157)
        #expect(stats.changePercent == 9.66)
        #expect(stats.daysWithData == 29)
        #expect(stats.totalDays == 30)
        #expect(stats.isPartial)
    }

    @Test func carriesPricesForOlderBackends() throws {
        let old = try JSONDecoder().decode(PriceHistory.self, from: fixture("storico_vecchio"))
        let current = try JSONDecoder().decode(PriceHistory.self, from: fixture("storico"))
        let benzina = try #require(old.series(fuel: "Benzina").first)
        let gap = try #require(benzina.points.first { $0.day == day("2026-09-05") })
        #expect(gap.isCarried)
        #expect(gap.priceDay == day("2026-09-04"))
        #expect(benzina.stats.average == 2.077) // recorded days only, as that backend computed it
        // the client's carrying gives the same points the backend now sends
        #expect(old.series.map(\.points) == current.series.map(\.points))
    }

    @Test func carriedPricesMakeOneLineWithDashedRuns() throws {
        let history = try JSONDecoder().decode(PriceHistory.self, from: fixture("storico"))
        let benzina = try #require(history.series(fuel: "Benzina").first)
        #expect(benzina.segments.count == 1)
        #expect(benzina.lastPriced?.day == day("2026-09-30"))
        // recorded 01..04 (+ 05 where it ends), carried 05 (+ 06), recorded 06..30
        let runs = benzina.lineRuns
        #expect(runs.map(\.isCarried) == [false, true, false])
        #expect(runs[0].points.map(\.day) == [day("2026-09-01"), day("2026-09-02"), day("2026-09-03"), day("2026-09-04"), day("2026-09-05")])
        #expect(runs[1].points.map(\.day) == [day("2026-09-05"), day("2026-09-06")])
        #expect(runs[2].points.first?.day == day("2026-09-06"))
        #expect(runs[2].points.last?.day == day("2026-09-30"))
    }

    @Test func decodesCarriedPricesFromTheBackend() throws {
        // backend with dataPrezzo: carried from before the period, no price
        // before the first known one in another series
        let json = #"""
        {"idImpianto":"1","periodo":"settimana","dal":"2026-12-01","al":"2026-12-04","giorniDisponibili":4,"serie":[
          {"carburante":"Benzina","isSelf":"1","punti":[
            {"data":"2026-12-01","prezzo":1.8,"dataPrezzo":"2026-11-20"},
            {"data":"2026-12-02","prezzo":1.9,"dataPrezzo":"2026-12-02"},
            {"data":"2026-12-03","prezzo":1.9,"dataPrezzo":"2026-12-02"},
            {"data":"2026-12-04","prezzo":1.9,"dataPrezzo":"2026-12-02"}],
           "statistiche":{"min":1.8,"dataMin":"2026-12-01","max":1.9,"dataMax":"2026-12-02","media":1.875,"primo":1.8,
             "ultimo":1.9,"variazioneAssoluta":0.1,"variazionePerc":5.56,"giorniConDati":1,"giorniCoperti":4,"giorniTotali":4}},
          {"carburante":"Benzina","isSelf":"0","punti":[
            {"data":"2026-12-01","prezzo":null,"dataPrezzo":null},
            {"data":"2026-12-02","prezzo":null,"dataPrezzo":null},
            {"data":"2026-12-03","prezzo":2.1,"dataPrezzo":"2026-12-03"},
            {"data":"2026-12-04","prezzo":2.1,"dataPrezzo":"2026-12-03"}],
           "statistiche":{"min":2.1,"dataMin":"2026-12-03","max":2.1,"dataMax":"2026-12-03","media":2.1,"primo":2.1,
             "ultimo":2.1,"variazioneAssoluta":0.0,"variazionePerc":0.0,"giorniConDati":1,"giorniCoperti":2,"giorniTotali":4}}]}
        """#
        let history = try JSONDecoder().decode(PriceHistory.self, from: Data(json.utf8))
        let series = history.series(fuel: "Benzina")
        let selfService = series[0], servito = series[1]

        #expect(selfService.points.map(\.isCarried) == [true, false, true, true])
        #expect(selfService.points[0].priceDay == day("2026-11-20"))
        #expect(selfService.points[3].priceDay == day("2026-12-02"))
        #expect(selfService.lineRuns.map(\.isCarried) == [true, false, true])
        #expect(selfService.stats.average == 1.875)
        #expect(selfService.stats.daysWithData == 1)

        #expect(servito.points[0].price == nil)
        #expect(servito.points[0].priceDay == nil)
        #expect(servito.coveredDays == 2)
        #expect(servito.hasUncoveredDays)
        #expect(servito.segments.count == 1)
        #expect(servito.lineRuns.map(\.isCarried) == [false, true])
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
        #expect(gpl.points.last?.price == 0.849)
        #expect(gpl.points.last?.isCarried == true)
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
