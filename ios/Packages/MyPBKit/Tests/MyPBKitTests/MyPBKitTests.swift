import Foundation
import Testing
@testable import MyPBKit

private func fixture(_ name: String) throws -> Data {
    let url = try #require(Bundle.module.url(forResource: name, withExtension: "json", subdirectory: "Fixtures"))
    return try Data(contentsOf: url)
}

/// Client whose transport returns a canned response and records the request.
private final class StubTransport: @unchecked Sendable {
    var lastRequest: URLRequest?
    let status: Int
    let body: Data

    let baseURL: URL

    init(status: Int = 200, body: Data, baseURL: URL = URL(string: "https://example.test")!) {
        self.status = status
        self.body = body
        self.baseURL = baseURL
    }

    func client() -> MyPBClient {
        MyPBClient(baseURL: baseURL) { request in
            self.lastRequest = request
            let response = HTTPURLResponse(url: request.url!, statusCode: self.status, httpVersion: nil, headerFields: nil)!
            return (self.body, response)
        }
    }
}

@Suite("Decoding real API responses")
struct DecodingTests {
    @Test func aroundmeSortedByPrice() throws {
        let result = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_price"))
        #expect(result.sort == .price)
        #expect(result.count == result.results.count)
        #expect(!result.isTruncated)
        let first = try #require(result.results.first)
        #expect(first.station.id == "54235")
        #expect(first.price == 1.887)
        #expect(first.station.latitude == 41.8947)
        #expect(first.distanceKm > 0)
        // stations without a price for the fuel come last, decoded as nil
        #expect(result.results.last?.price == nil)
        // bandieraLogo: null for brands without a logo, a file name otherwise
        #expect(first.station.logoFile == nil)
        let ip = try #require(result.results.first { $0.station.brand == "Api-Ip" })
        #expect(ip.station.logoFile == "ip.svg")
    }

    @Test func aroundmeAlphabeticalHasNoPrice() throws {
        let result = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_alpha"))
        #expect(result.sort == .alphabetical)
        #expect(result.results.allSatisfy { $0.price == nil })
    }

    @Test func cheapestStation() throws {
        let byPrice = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_price"))
        let cheapest = try #require(byPrice.cheapest)
        #expect(cheapest.rank == 1)
        #expect(cheapest.item.station.id == "54235")

        let alpha = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_alpha"))
        #expect(alpha.cheapest == nil)
    }

    @Test func cheapestTiesAndDescendingOrder() throws {
        func result(order: String, total: Int) throws -> NearbySearchResult {
            let json = """
            {"center":{"lat":41.9,"lon":12.5},"radiusKm":5,"sort":"price","order":"\(order)",
             "count":3,"total":\(total),"results":[
              {"idImpianto":"a","distanceKm":3,"prezzo":1.9},
              {"idImpianto":"b","distanceKm":2,"prezzo":1.8},
              {"idImpianto":"c","distanceKm":1,"prezzo":1.8}]}
            """
            return try JSONDecoder().decode(NearbySearchResult.self, from: Data(json.utf8))
        }
        // same price: the nearest wins, with its position in the results
        let full = try #require(try result(order: "desc", total: 3).cheapest)
        #expect(full.item.station.id == "c")
        #expect(full.rank == 3)
        // the most expensive stations cut by limit: the cheapest isn't there
        #expect(try result(order: "desc", total: 10).cheapest == nil)
        #expect(try result(order: "asc", total: 10).cheapest?.item.station.id == "c")
    }

    @Test func gestoreDetail() throws {
        let detail = try JSONDecoder().decode(StationDetail.self, from: fixture("gestore"))
        #expect(detail.station.name == "UNION - TRIONFALE")
        #expect(detail.station.province == "RM")
        let benzina = try #require(detail.prices.first { $0.fuel == "Benzina" })
        #expect(benzina.price == 1.887)      // sent as a string
        #expect(benzina.isSelfService)
        #expect(benzina.communicatedAt != nil)
    }

    @Test func status() throws {
        let status = try JSONDecoder().decode(PriceStatus.self, from: fixture("status"))
        #expect(status.extractionDate != nil)
        #expect(status.importedAt != nil)
        #expect(status.lastCommunication != nil)
    }

    @Test func statusWithNulls() throws {
        let json = #"{"dataEstrazione":null,"dataImportazione":null,"ultimaComunicazione":null}"#
        let status = try JSONDecoder().decode(PriceStatus.self, from: Data(json.utf8))
        #expect(status.extractionDate == nil)
    }

    @Test func aroundmeElettrico() throws {
        let result = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_elettrico"))
        #expect(result.sort == .distance)
        #expect(result.count == 3)
        #expect(result.total == 47)
        let first = try #require(result.results.first)
        #expect(first.station.id == "ev-6adc783350f29f06d8ec50f8")
        #expect(first.station.isChargingStation)
        #expect(first.station.logoFile == nil)
        #expect(first.maxPowerKw == 22.0)
        #expect(result.results.allSatisfy { $0.price == nil })
        // no prices: the highlighted station is the nearest, not the cheapest
        #expect(result.cheapest == nil)
        let highlighted = try #require(result.highlighted)
        #expect(highlighted.kind == .nearest)
        #expect(highlighted.rank == 1)
        #expect(highlighted.item.id == first.id)
    }

    @Test func highlightedForFuels() throws {
        let byPrice = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_price"))
        #expect(byPrice.highlighted?.kind == .cheapest)
        #expect(byPrice.highlighted?.item.id == "54235")
        #expect(byPrice.results.allSatisfy { $0.maxPowerKw == nil })
    }

    @Test func nearestAndDescendingOrder() throws {
        func result(order: String, total: Int) throws -> NearbySearchResult {
            let json = """
            {"center":{"lat":1,"lon":2},"radiusKm":5,"sort":"distance","order":"\(order)","count":2,"total":\(total),"results":[
              {"idImpianto":"ev-b","distanceKm":3.2},{"idImpianto":"ev-a","distanceKm":0.4}]}
            """
            return try JSONDecoder().decode(NearbySearchResult.self, from: Data(json.utf8))
        }
        let full = try #require(try result(order: "desc", total: 2).nearest)
        #expect(full.rank == 2)
        #expect(full.item.id == "ev-a")
        // the farthest stations cut by limit: the nearest isn't there
        #expect(try result(order: "desc", total: 10).nearest == nil)
        #expect(try result(order: "asc", total: 10).nearest?.item.id == "ev-a")
    }

    @Test func gestoreElettrico() throws {
        let detail = try JSONDecoder().decode(StationDetail.self, from: fixture("gestore_elettrico"))
        #expect(detail.station.isChargingStation)
        #expect(detail.prices.isEmpty)
        #expect(detail.connectors == [
            Connector(plug: "IEC_62196_T2", current: "AC", powerKw: 22.1, count: 2),
            Connector(plug: "IEC_62196_T3A", current: "AC", powerKw: 6.9, count: 2),
        ])
        // fuel stations have no connectors
        let fuel = try JSONDecoder().decode(StationDetail.self, from: fixture("gestore"))
        #expect(fuel.connectors.isEmpty)
        #expect(!fuel.station.isChargingStation)
    }

    @Test func connectorsLenient() throws {
        let json = #"""
        {"idImpianto":"ev-x","prezzi":[],"connettori":[
          {"presa":"CHADEMO","corrente":"DC","potenzaKw":"50","quanti":"3"},
          {"presa":"IEC_62196_T2_COMBO","corrente":"DC","potenzaKw":null}]}
        """#
        let detail = try JSONDecoder().decode(StationDetail.self, from: Data(json.utf8))
        #expect(detail.connectors == [
            Connector(plug: "CHADEMO", current: "DC", powerKw: 50, count: 3),
            Connector(plug: "IEC_62196_T2_COMBO", current: "DC", powerKw: nil, count: 1),
        ])
        let broken = #"{"idImpianto":"ev-x","connettori":"boh"}"#
        #expect(try JSONDecoder().decode(StationDetail.self, from: Data(broken.utf8)).connectors.isEmpty)
    }

    @Test func connectorPowerClass() {
        #expect(Connector(plug: "IEC_62196_T2", current: "AC", powerKw: 22).powerClass == .ac)
        #expect(Connector(plug: "CHADEMO", current: "DC", powerKw: 50).powerClass == .dc)
        #expect(Connector(plug: "IEC_62196_T2_COMBO", current: "DC", powerKw: 150).powerClass == .hpc)
        #expect(Connector(plug: "IEC_62196_T2_COMBO", current: "DC", powerKw: nil).powerClass == .dc)
    }

    @Test func statusWithChargingDate() throws {
        let status = try JSONDecoder().decode(PriceStatus.self, from: fixture("status_ricarica"))
        #expect(status.chargingUpdatedAt == MyPBDate.parseISO8601("2026-12-12T12:31:32+00:00"))
        #expect(status.importedAt != nil)
        // backends before Elettrico have no ricaricaAggiornataAl
        let old = try JSONDecoder().decode(PriceStatus.self, from: fixture("status"))
        #expect(old.chargingUpdatedAt == nil)
    }

    @Test func logoFileMissingOrMalformed() throws {
        // API versions before bandieraLogo, or an unexpected type: no logo, no failure
        for extra in ["", #","bandieraLogo": 3"#, #","bandieraLogo": null"#] {
            let json = #"{"idImpianto": "1", "distanceKm": 1"# + extra + "}"
            let item = try JSONDecoder().decode(NearbyStation.self, from: Data(json.utf8))
            #expect(item.station.logoFile == nil)
        }
    }

    @Test func coordinatesAsNumbersOrGarbage() throws {
        let json = #"{"idImpianto": 12, "latitudine": 45.1, "longitudine": "n/d", "distanceKm": 1}"#
        let item = try JSONDecoder().decode(NearbyStation.self, from: Data(json.utf8))
        #expect(item.station.id == "12")
        #expect(item.station.latitude == 45.1)
        #expect(item.station.longitude == nil)
        #expect(item.station.coordinate == nil)
    }
}

@Suite("Client")
struct ClientTests {
    @Test func buildsAroundmeQuery() async throws {
        let stub = StubTransport(body: try fixture("aroundme_price"))
        let search = NearbySearch(latitude: 41.9028, longitude: 12.4964, radiusKm: 1, fuel: .gasolio, service: .selfService)
        _ = try await stub.client().nearbyStations(search)

        let url = try #require(stub.lastRequest?.url)
        let items = try #require(URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems)
        let query = Dictionary(uniqueKeysWithValues: items.map { ($0.name, $0.value ?? "") })
        #expect(url.path == "/aroundme")
        #expect(query == [
            "lat": "41.902800", "lon": "12.496400", "radius": "1.0",
            "sort": "price", "order": "asc", "fuel": "Gasolio", "self": "1",
        ])
    }

    @Test func keepsVersionPrefixOfBaseURL() async throws {
        #expect(MyPBClient.productionBaseURL.path == "/v1")
        let stub = StubTransport(body: try fixture("status"), baseURL: URL(string: "https://example.test/v1")!)
        _ = try await stub.client().priceStatus()
        #expect(stub.lastRequest?.url?.absoluteString == "https://example.test/v1/status")
    }

    @Test func decodesLimitedResult() throws {
        let result = try JSONDecoder().decode(NearbySearchResult.self, from: fixture("aroundme_price_limited"))
        #expect(result.count == 5)
        #expect(result.results.count == 5)
        #expect(result.total == 959)
        #expect(result.isTruncated)
    }

    @Test func decodesResultWithoutTotal() throws {
        // API versions before `limit` have no `total`
        let json = #"{"center":{"lat":1,"lon":2},"radiusKm":1,"sort":"alpha","order":"asc","count":0,"results":[]}"#
        let result = try JSONDecoder().decode(NearbySearchResult.self, from: Data(json.utf8))
        #expect(result.total == nil)
        #expect(!result.isTruncated)
    }

    @Test func filtersSendLimit() throws {
        let search = SearchFilters().search(latitude: 41.9, longitude: 12.5)
        #expect(search.queryItems.contains(URLQueryItem(name: "limit", value: "50")))
    }

    @Test func omitsFuelForAlphabeticalSort() {
        let search = NearbySearch(latitude: 1, longitude: 2, sort: .alphabetical)
        #expect(!search.queryItems.contains { $0.name == "fuel" })
        #expect(!search.queryItems.contains { $0.name == "self" })
    }

    @Test func buildsElectricQuery() throws {
        // Elettrico: always sort=distance and fuel, potenza instead of self
        let search = NearbySearch(
            latitude: 45.4642, longitude: 9.19, radiusKm: 5, sort: .alphabetical,
            fuel: .elettrico, service: .selfService, power: .hpc)
        let query = Dictionary(uniqueKeysWithValues: search.queryItems.map { ($0.name, $0.value ?? "") })
        #expect(query == [
            "lat": "45.464200", "lon": "9.190000", "radius": "5.0",
            "sort": "distance", "order": "asc", "fuel": "Elettrico", "potenza": "hpc",
        ])
        #expect(search.effectiveSort == .distance)
    }

    @Test func fuelsNeverSendPower() {
        let search = NearbySearch(latitude: 1, longitude: 2, fuel: .gasolio, power: .dc)
        #expect(!search.queryItems.contains { $0.name == "potenza" })
        #expect(search.effectiveSort == .price)
    }

    @Test func mapsNotFound() async throws {
        let stub = StubTransport(status: 404, body: Data(#"{"error":"idImpianto not found"}"#.utf8))
        await #expect(throws: MyPBError.notFound) {
            try await stub.client().stationDetail(id: "0")
        }
    }

    @Test func mapsBadRequestMessage() async throws {
        let stub = StubTransport(status: 400, body: Data(#"{"error":"radius must be > 0"}"#.utf8))
        await #expect(throws: MyPBError.badRequest("radius must be > 0")) {
            try await stub.client().priceStatus()
        }
    }

    @Test func mapsTransportFailure() async {
        let client = MyPBClient(baseURL: URL(string: "https://example.test")!) { _ in
            throw URLError(.notConnectedToInternet)
        }
        await #expect {
            try await client.priceStatus()
        } throws: { error in
            if case .transport = error as? MyPBError { true } else { false }
        }
    }
}

@Suite("Formatting")
struct FormattingTests {
    @Test func italianNumbers() {
        #expect(MyPBFormat.number(1.959) == "1,959")
        #expect(MyPBFormat.number(2) == "2")
        #expect(MyPBFormat.number(nil) == "-")
        #expect(MyPBFormat.price(1.9) == "1,900 €")
        #expect(MyPBFormat.distance(0.933) == "0,93 km")
        #expect(MyPBFormat.distance(12.46) == "12,5 km")
        #expect(MyPBFormat.power(22) == "22 kW")
        #expect(MyPBFormat.power(6.9) == "6,9 kW")
        #expect(MyPBFormat.power(nil) == "-")
        #expect(MyPBFormat.maxPower(300) == "fino a 300 kW")
        #expect(MyPBFormat.maxPower(nil) == nil)
    }

    @Test func plugs() {
        #expect(Connector(plug: "IEC_62196_T2", current: "AC", powerKw: 22).plugName == "Type 2")
        #expect(Connector(plug: "IEC_62196_T2_COMBO", current: "DC", powerKw: 300).plugName == "CCS2")
        #expect(Connector(plug: "CHADEMO", current: "DC", powerKw: 50).plugName == "CHAdeMO")
        #expect(Connector(plug: "NEW_PLUG", current: "AC", powerKw: 7).plugName == "NEW_PLUG")
        #expect(Connector(plug: "IEC_62196_T2_COMBO", current: "DC", powerKw: 300).powerText == "DC · 300 kW")
        #expect(Connector(plug: "IEC_62196_T2", current: "AC", powerKw: nil).powerText == "AC")
    }

    @Test func dates() throws {
        let date = try #require(MyPBDate.parseItalianDateTime("19/11/2026 08:01:17"))
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = MyPBDate.rome
        #expect(cal.component(.hour, from: date) == 8)
        #expect(MyPBDate.parseDay("2026-11-19") != nil)
        #expect(MyPBDate.parseDay("19/11/2026") != nil)
        #expect(MyPBDate.parseDay("boh") == nil)
    }

    @Test func directionLinks() {
        #expect(Directions.appleMaps(latitude: 41.8947, longitude: 12.49348).absoluteString
                == "https://maps.apple.com/?daddr=41.894700,12.493480&dirflg=d")
        #expect(Directions.googleMaps(latitude: 41.8947, longitude: 12.49348).absoluteString
                == "https://www.google.com/maps/dir/?api=1&destination=41.894700,12.493480&travelmode=driving")
    }
}

@Suite("Display text")
struct DisplayTests {
    @Test func displayCase() {
        #expect(MyPBFormat.displayCase("TRIONFALE 10019 00136") == "Trionfale 10019 00136")
        #expect(MyPBFormat.displayCase("VALCO S. PAOLO 16") == "Valco S. Paolo 16")
        #expect(MyPBFormat.displayCase("SANT'ANGELO") == "Sant'Angelo")
        #expect(MyPBFormat.displayCase("UNION - TRIONFALE") == "Union - Trionfale")
        #expect(MyPBFormat.displayCase("Api-Ip") == "Api-Ip")
        #expect(MyPBFormat.displayCase("") == "")
    }

    @Test func stationLines() throws {
        let detail = try JSONDecoder().decode(StationDetail.self, from: fixture("gestore"))
        #expect(detail.station.displayName == "Union - Trionfale")
        #expect(detail.station.displayAddress == "Trionfale 10019 00136, Roma")
        #expect(detail.station.displayCity == "Roma (RM)")
        #expect(Station(id: "7", brand: "Esso").displayName == "Esso")
        #expect(Station(id: "7").displayName == "Impianto 7")
        #expect(Station(id: "7").displayAddress == nil)
    }

    @Test func chargingStationLines() throws {
        let detail = try JSONDecoder().decode(StationDetail.self, from: fixture("gestore_elettrico"))
        // operator names kept as sent; full province name not repeated
        #expect(detail.station.displayName == "A2A E.MOBILITY S.R.L.")
        #expect(detail.station.displayAddress == "Via Paolo da Cannobio, 9, Milano")
        #expect(detail.station.displayCity == "Milano")
        #expect(Station(id: "ev-1", city: "Sesto San Giovanni", province: "Milano").displayCity
                == "Sesto San Giovanni (Milano)")
    }

    @Test func communicationDate() throws {
        let date = try #require(MyPBDate.parseItalianDateTime("16/11/2026 07:22:20"))
        #expect(MyPBFormat.dateTime(date) == "16/11/2026 07:22")
    }
}

@Suite("Search filters")
struct SearchFiltersTests {
    @Test func defaultsMatchWebApp() {
        let search = SearchFilters().search(latitude: 41.9, longitude: 12.5)
        #expect(search == NearbySearch(latitude: 41.9, longitude: 12.5, limit: SearchFilters.resultLimit))
    }

    @Test func persistence() throws {
        let defaults = try #require(UserDefaults(suiteName: "SearchFiltersTests"))
        defaults.removePersistentDomain(forName: "SearchFiltersTests")
        #expect(SearchFilters.load(from: defaults) == SearchFilters())

        let filters = SearchFilters(fuel: .gpl, radiusKm: 10, sort: .alphabetical, order: .descending, service: .attended)
        filters.save(to: defaults)
        #expect(SearchFilters.load(from: defaults) == filters)

        let electric = SearchFilters(fuel: .elettrico, radiusKm: 5, power: .dc)
        electric.save(to: defaults)
        #expect(SearchFilters.load(from: defaults) == electric)

        // filters saved by builds before Elettrico have no power
        let old = #"{"fuel":"Gasolio","radiusKm":2,"sort":"price","order":"asc","service":"1"}"#
        defaults.set(Data(old.utf8), forKey: SearchFilters.defaultsKey)
        #expect(SearchFilters.load(from: defaults) == SearchFilters(fuel: .gasolio, service: .selfService))

        defaults.set(Data("garbage".utf8), forKey: SearchFilters.defaultsKey)
        #expect(SearchFilters.load(from: defaults) == SearchFilters())
    }

    @Test func selectingFuel() {
        var filters = SearchFilters(fuel: .benzina, service: .selfService)
        filters.select(fuel: .gasolio)
        #expect(filters.service == .selfService)  // fuel to fuel: kept
        filters.select(fuel: .elettrico)
        #expect(filters.fuel == .elettrico)
        #expect(filters.service == nil)
        filters.power = .ac
        filters.select(fuel: .metano)
        #expect(filters.power == nil)
        #expect(filters.search(latitude: 1, longitude: 2).effectiveSort == .price)
    }

    @Test func preferences() throws {
        let defaults = try #require(UserDefaults(suiteName: "SearchPreferencesTests"))
        defaults.removePersistentDomain(forName: "SearchPreferencesTests")
        #expect(SearchPreferences.load(from: defaults) == SearchPreferences())
        #expect(SearchPreferences().filters == SearchFilters())

        // earlier builds only saved the last filters: keep their fuel and radius
        SearchFilters(fuel: .metano, radiusKm: 5, sort: .alphabetical).save(to: defaults)
        #expect(SearchPreferences.load(from: defaults) == SearchPreferences(fuel: .metano, radiusKm: 5))

        let preferences = SearchPreferences(fuel: .gasolio, radiusKm: 10)
        preferences.save(to: defaults)
        #expect(SearchPreferences.load(from: defaults) == preferences)
        #expect(preferences.filters == SearchFilters(fuel: .gasolio, radiusKm: 10))
    }
}

@Suite("Brand mark")
struct BrandMarkTests {
    @Test func logoName() {
        #expect(BrandMark.logoName(forFile: "eni.svg") == "eni")
        #expect(BrandMark.logoName(forFile: "IP.SVG") == "ip")
        #expect(BrandMark.logoName(forFile: "q8") == "q8")
        #expect(BrandMark.logoName(forFile: nil) == nil)
        #expect(BrandMark.logoName(forFile: "") == nil)
        #expect(BrandMark.logoName(forFile: "../eni.svg") == nil)
    }

    @Test func initial() {
        #expect(BrandMark.initial(of: "Pompe Bianche") == "P")
        #expect(BrandMark.initial(of: " keropetrol") == "K")
        #expect(BrandMark.initial(of: "") == "?")
        #expect(BrandMark.initial(of: nil) == "?")
    }

    /// Values from the web frontend's brandHue, so colours match the site.
    @Test func hueMatchesWebApp() {
        #expect(BrandMark.hue(of: "Pompe Bianche") == 119)
        #expect(BrandMark.hue(of: "KEROPETROL") == 303)
        #expect(BrandMark.hue(of: " Retitalia ") == 255)
        #expect(BrandMark.hue(of: "àèì") == 212)
        #expect(BrandMark.hue(of: nil) == 0)
    }
}

@Suite("Watch search settings")
struct WatchSearchSettingsTests {
    @Test func startFromThePhonePreferences() {
        let at = Date(timeIntervalSince1970: 1_000)
        let settings = WatchSearchSettings(preferences: SearchPreferences(fuel: .gasolio, radiusKm: 5), changedAt: at)
        #expect(settings == WatchSearchSettings(fuel: .gasolio, radiusKm: 5, changedAt: at))
        #expect(settings.filters == SearchFilters(fuel: .gasolio, radiusKm: 5))
    }

    @Test func newerChangeWins() {
        let old = WatchSearchSettings(fuel: .gpl, radiusKm: 1, changedAt: Date(timeIntervalSince1970: 100))
        let new = WatchSearchSettings(fuel: .elettrico, radiusKm: 10, changedAt: Date(timeIntervalSince1970: 200))
        #expect(old.merged(with: new) == new)
        // a late delivery of an older change is ignored
        #expect(new.merged(with: old) == new)
        #expect(new.merged(with: new) == new)
    }

    @Test func transfer() throws {
        let settings = WatchSearchSettings(fuel: .elettrico, radiusKm: 20, changedAt: Date(timeIntervalSince1970: 1_234))
        #expect(WatchSearchSettings(encoded: settings.encoded()) == settings)
        #expect(WatchSearchSettings(encoded: nil) == nil)
        // a fuel a newer app version added: ignored, not misread
        let future = #"{"fuel":"Idrogeno","radiusKm":2,"changedAt":0}"#
        #expect(WatchSearchSettings(encoded: Data(future.utf8)) == nil)
    }

    @Test func persistence() throws {
        let defaults = try #require(UserDefaults(suiteName: "WatchSearchSettingsTests"))
        defaults.removePersistentDomain(forName: "WatchSearchSettingsTests")
        #expect(WatchSearchSettings.load(from: defaults) == nil)
        let settings = WatchSearchSettings(fuel: .metano, radiusKm: 5, changedAt: Date(timeIntervalSince1970: 42))
        settings.save(to: defaults)
        #expect(WatchSearchSettings.load(from: defaults) == settings)
    }
}
