package it.corradoignoti.mypb.core

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Port of ios/Packages/MyPBKit/Tests/MyPBKitTests/MyPBKitTests.swift, on the
// same fixtures (real production responses, shared from the iOS package).

private fun fixture(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/$name.json")) { "fixture $name" }.readText()

private fun parse(text: String): JsonElement = Json.parseToJsonElement(text)

private fun nearby(text: String) = NearbySearchResult.from(parse(text).asObject())

/** Client whose transport returns a canned response and records the request. */
private class StubTransport(
    val status: Int = 200,
    val body: String,
    val baseUrl: String = "https://example.test",
) {
    var lastRequest: Request? = null

    fun client() = MyPBClient(baseUrl.toHttpUrl()) { request ->
        lastRequest = request
        HttpResponse(status, body)
    }
}

class DecodingTests {
    @Test fun aroundmeSortedByPrice() {
        val result = nearby(fixture("aroundme_price"))
        assertEquals(SortMode.PRICE, result.sort)
        assertEquals(result.results.size, result.count)
        assertFalse(result.isTruncated)
        val first = result.results.first()
        assertEquals("54235", first.station.id)
        assertEquals(1.887, first.price)
        assertEquals(41.8947, first.station.latitude)
        assertTrue(first.distanceKm > 0)
        // stations without a price for the fuel come last, parsed as null
        assertNull(result.results.last().price)
        // bandieraLogo: null for brands without a logo, a file name otherwise
        assertNull(first.station.logoFile)
        val ip = result.results.first { it.station.brand == "Api-Ip" }
        assertEquals("ip.svg", ip.station.logoFile)
    }

    @Test fun aroundmeAlphabeticalHasNoPrice() {
        val result = nearby(fixture("aroundme_alpha"))
        assertEquals(SortMode.ALPHABETICAL, result.sort)
        assertTrue(result.results.all { it.price == null })
    }

    @Test fun cheapestStation() {
        val cheapest = assertNotNull(nearby(fixture("aroundme_price")).cheapest)
        assertEquals(1, cheapest.rank)
        assertEquals("54235", cheapest.item.station.id)
        assertNull(nearby(fixture("aroundme_alpha")).cheapest)
    }

    @Test fun cheapestTiesAndDescendingOrder() {
        fun result(order: String, total: Int) = nearby(
            """
            {"center":{"lat":41.9,"lon":12.5},"radiusKm":5,"sort":"price","order":"$order",
             "count":3,"total":$total,"results":[
              {"idImpianto":"a","distanceKm":3,"prezzo":1.9},
              {"idImpianto":"b","distanceKm":2,"prezzo":1.8},
              {"idImpianto":"c","distanceKm":1,"prezzo":1.8}]}
            """,
        )
        // same price: the nearest wins, with its position in the results
        val full = assertNotNull(result("desc", 3).cheapest)
        assertEquals("c", full.item.station.id)
        assertEquals(3, full.rank)
        // the most expensive stations cut by limit: the cheapest isn't there
        assertNull(result("desc", 10).cheapest)
        assertEquals("c", result("asc", 10).cheapest?.item?.station?.id)
    }

    @Test fun gestoreDetail() {
        val detail = StationDetail.from(parse(fixture("gestore")).asObject())
        assertEquals("UNION - TRIONFALE", detail.station.name)
        assertEquals("RM", detail.station.province)
        val benzina = detail.prices.first { it.fuel == "Benzina" }
        assertEquals(1.887, benzina.price) // sent as a string
        assertTrue(benzina.isSelfService)
        assertNotNull(benzina.communicatedAt)
    }

    @Test fun status() {
        val status = PriceStatus.from(parse(fixture("status")).asObject())
        assertNotNull(status.extractionDate)
        assertNotNull(status.importedAt)
        assertNotNull(status.lastCommunication)
    }

    @Test fun statusWithNulls() {
        val status = PriceStatus.from(
            parse("""{"dataEstrazione":null,"dataImportazione":null,"ultimaComunicazione":null}""").asObject(),
        )
        assertNull(status.extractionDate)
        assertNull(status.importedAt)
    }

    @Test fun aroundmeElettrico() {
        val result = nearby(fixture("aroundme_elettrico"))
        assertEquals(SortMode.DISTANCE, result.sort)
        assertEquals(3, result.count)
        assertEquals(47, result.total)
        val first = result.results.first()
        assertEquals("ev-6adc783350f29f06d8ec50f8", first.station.id)
        assertTrue(first.station.isChargingStation)
        assertNull(first.station.logoFile)
        assertEquals(22.0, first.maxPowerKw)
        assertTrue(result.results.all { it.price == null })
        // no prices: the highlighted station is the nearest, not the cheapest
        assertNull(result.cheapest)
        val highlighted = assertNotNull(result.highlighted)
        assertEquals(Highlight.NEAREST, highlighted.kind)
        assertEquals(1, highlighted.rank)
        assertEquals(first.id, highlighted.item.id)
    }

    @Test fun highlightedForFuels() {
        val byPrice = nearby(fixture("aroundme_price"))
        assertEquals(Highlight.CHEAPEST, byPrice.highlighted?.kind)
        assertEquals("54235", byPrice.highlighted?.item?.id)
        assertTrue(byPrice.results.all { it.maxPowerKw == null })
    }

    @Test fun nearestAndDescendingOrder() {
        fun result(order: String, total: Int) = nearby(
            """{"center":{"lat":1,"lon":2},"radiusKm":5,"sort":"distance","order":"$order","count":2,"total":$total,"results":[
              {"idImpianto":"ev-b","distanceKm":3.2},{"idImpianto":"ev-a","distanceKm":0.4}]}""",
        )
        val full = assertNotNull(result("desc", 2).nearest)
        assertEquals(2, full.rank)
        assertEquals("ev-a", full.item.id)
        // the farthest stations cut by limit: the nearest isn't there
        assertNull(result("desc", 10).nearest)
        assertEquals("ev-a", result("asc", 10).nearest?.item?.id)
    }

    @Test fun gestoreElettrico() {
        val detail = StationDetail.from(parse(fixture("gestore_elettrico")).asObject())
        assertTrue(detail.station.isChargingStation)
        assertTrue(detail.prices.isEmpty())
        assertEquals(
            listOf(
                Connector("IEC_62196_T2", "AC", 22.1, 2),
                Connector("IEC_62196_T3A", "AC", 6.9, 2),
            ),
            detail.connectors,
        )
        // fuel stations have no connectors
        val fuel = StationDetail.from(parse(fixture("gestore")).asObject())
        assertTrue(fuel.connectors.isEmpty())
        assertFalse(fuel.station.isChargingStation)
    }

    @Test fun connectorsLenient() {
        val detail = StationDetail.from(
            parse(
                """{"idImpianto":"ev-x","prezzi":[],"connettori":[
                  {"presa":"CHADEMO","corrente":"DC","potenzaKw":"50","quanti":"3"},
                  {"presa":"IEC_62196_T2_COMBO","corrente":"DC","potenzaKw":null}]}""",
            ).asObject(),
        )
        assertEquals(
            listOf(
                Connector("CHADEMO", "DC", 50.0, 3),
                Connector("IEC_62196_T2_COMBO", "DC", null, 1),
            ),
            detail.connectors,
        )
        val broken = StationDetail.from(parse("""{"idImpianto":"ev-x","connettori":"boh"}""").asObject())
        assertTrue(broken.connectors.isEmpty())
        val wrongItems = StationDetail.from(parse("""{"idImpianto":"ev-x","connettori":[3]}""").asObject())
        assertTrue(wrongItems.connectors.isEmpty())
    }

    @Test fun connectorPowerClass() {
        assertEquals(ChargingPower.AC, Connector("IEC_62196_T2", "AC", 22.0).powerClass)
        assertEquals(ChargingPower.DC, Connector("CHADEMO", "DC", 50.0).powerClass)
        assertEquals(ChargingPower.HPC, Connector("IEC_62196_T2_COMBO", "DC", 150.0).powerClass)
        assertEquals(ChargingPower.DC, Connector("IEC_62196_T2_COMBO", "DC", null).powerClass)
    }

    @Test fun statusWithChargingDate() {
        val status = PriceStatus.from(parse(fixture("status_ricarica")).asObject())
        assertEquals(MyPBDate.parseIso8601("2026-12-12T12:31:32+00:00"), status.chargingUpdatedAt)
        assertNotNull(status.importedAt)
        // backends before Elettrico have no ricaricaAggiornataAl
        assertNull(PriceStatus.from(parse(fixture("status")).asObject()).chargingUpdatedAt)
    }

    @Test fun logoFileMissingOrMalformed() {
        // API versions before bandieraLogo, or an unexpected type: no logo, no failure
        for (extra in listOf("", ""","bandieraLogo": 3""", ""","bandieraLogo": null""")) {
            val item = NearbyStation.from(parse("""{"idImpianto": "1", "distanceKm": 1$extra}""").asObject())
            assertNull(item.station.logoFile)
        }
    }

    @Test fun coordinatesAsNumbersOrGarbage() {
        val item = NearbyStation.from(
            parse("""{"idImpianto": 12, "latitudine": 45.1, "longitudine": "n/d", "distanceKm": 1}""").asObject(),
        )
        assertEquals("12", item.station.id)
        assertEquals(45.1, item.station.latitude)
        assertNull(item.station.longitude)
        assertNull(item.station.coordinate)
    }

    @Test fun missingDistanceFails() {
        assertFailsWith<ParseException> { NearbyStation.from(parse("""{"idImpianto": "1"}""").asObject()) }
    }
}

class ClientTests {
    @Test fun buildsAroundmeQuery() = runBlocking {
        val stub = StubTransport(body = fixture("aroundme_price"))
        val search = NearbySearch(41.9028, 12.4964, radiusKm = 1.0, fuel = Fuel.GASOLIO, service = ServiceType.SELF_SERVICE)
        stub.client().nearbyStations(search)

        val url = assertNotNull(stub.lastRequest).url
        assertEquals("/aroundme", url.encodedPath)
        assertEquals(
            mapOf(
                "lat" to "41.902800", "lon" to "12.496400", "radius" to "1.0",
                "sort" to "price", "order" to "asc", "fuel" to "Gasolio", "self" to "1",
            ),
            url.queryParameterNames.associateWith { url.queryParameter(it) },
        )
        assertEquals("application/json", stub.lastRequest?.header("Accept"))
    }

    @Test fun keepsVersionPrefixOfBaseUrl() = runBlocking {
        assertEquals("/v1", MyPBClient.PRODUCTION_BASE_URL.encodedPath)
        val stub = StubTransport(body = fixture("status"), baseUrl = "https://example.test/v1")
        stub.client().priceStatus()
        assertEquals("https://example.test/v1/status", stub.lastRequest?.url.toString())

        val detailStub = StubTransport(body = fixture("gestore"), baseUrl = "https://example.test/v1")
        detailStub.client().stationDetail("54235")
        assertEquals("https://example.test/v1/gestore/54235", detailStub.lastRequest?.url.toString())
    }

    @Test fun decodesLimitedResult() {
        val result = nearby(fixture("aroundme_price_limited"))
        assertEquals(5, result.count)
        assertEquals(5, result.results.size)
        assertEquals(959, result.total)
        assertTrue(result.isTruncated)
    }

    @Test fun decodesResultWithoutTotal() {
        // API versions before `limit` have no `total`
        val result = nearby("""{"center":{"lat":1,"lon":2},"radiusKm":1,"sort":"alpha","order":"asc","count":0,"results":[]}""")
        assertNull(result.total)
        assertFalse(result.isTruncated)
    }

    @Test fun filtersSendLimit() {
        val search = SearchFilters().search(41.9, 12.5)
        assertTrue("limit" to "50" in search.queryParameters)
    }

    @Test fun omitsFuelForAlphabeticalSort() {
        val search = NearbySearch(1.0, 2.0, sort = SortMode.ALPHABETICAL)
        assertTrue(search.queryParameters.none { it.first == "fuel" || it.first == "self" })
    }

    @Test fun buildsElectricQuery() {
        // Elettrico: always sort=distance and fuel, potenza instead of self
        val search = NearbySearch(
            45.4642, 9.19, radiusKm = 5.0, sort = SortMode.ALPHABETICAL,
            fuel = Fuel.ELETTRICO, service = ServiceType.SELF_SERVICE, power = ChargingPower.HPC,
        )
        assertEquals(
            mapOf(
                "lat" to "45.464200", "lon" to "9.190000", "radius" to "5.0",
                "sort" to "distance", "order" to "asc", "fuel" to "Elettrico", "potenza" to "hpc",
            ),
            search.queryParameters.toMap(),
        )
        assertEquals(SortMode.DISTANCE, search.effectiveSort)
    }

    @Test fun fuelsNeverSendPower() {
        val search = NearbySearch(1.0, 2.0, fuel = Fuel.GASOLIO, power = ChargingPower.DC)
        assertTrue(search.queryParameters.none { it.first == "potenza" })
        assertEquals(SortMode.PRICE, search.effectiveSort)
    }

    @Test fun mapsNotFound() = runBlocking<Unit> {
        val stub = StubTransport(status = 404, body = """{"error":"idImpianto not found"}""")
        assertFailsWith<MyPBException.NotFound> { stub.client().stationDetail("0") }
    }

    @Test fun mapsBadRequestMessage() = runBlocking {
        val stub = StubTransport(status = 400, body = """{"error":"radius must be > 0"}""")
        val error = assertFailsWith<MyPBException.BadRequest> { stub.client().priceStatus() }
        assertEquals("radius must be > 0", error.message)
    }

    @Test fun mapsServerError() = runBlocking {
        val stub = StubTransport(status = 502, body = "<html>Bad gateway</html>")
        val error = assertFailsWith<MyPBException.Server> { stub.client().priceStatus() }
        assertEquals(502, error.status)
    }

    @Test fun mapsMalformedBody() = runBlocking<Unit> {
        val stub = StubTransport(body = """{"results": 3}""")
        assertFailsWith<MyPBException.Decoding> { stub.client().nearbyStations(NearbySearch(1.0, 2.0)) }
    }

    @Test fun mapsTransportFailure() = runBlocking<Unit> {
        val client = MyPBClient("https://example.test".toHttpUrl()) { throw IOException("offline") }
        assertFailsWith<MyPBException.Transport> { client.priceStatus() }
    }
}

class FormattingTests {
    @Test fun italianNumbers() {
        assertEquals("1,959", MyPBFormat.number(1.959))
        assertEquals("2", MyPBFormat.number(2.0))
        assertEquals("-", MyPBFormat.number(null))
        assertEquals("1,900 €", MyPBFormat.price(1.9))
        assertEquals("0,93 km", MyPBFormat.distance(0.933))
        assertEquals("12,5 km", MyPBFormat.distance(12.46))
        assertEquals("22 kW", MyPBFormat.power(22.0))
        assertEquals("6,9 kW", MyPBFormat.power(6.9))
        assertEquals("-", MyPBFormat.power(null))
        assertEquals("fino a 300 kW", MyPBFormat.maxPower(300.0))
        assertNull(MyPBFormat.maxPower(null))
    }

    @Test fun plugs() {
        assertEquals("Type 2", Connector("IEC_62196_T2", "AC", 22.0).plugName)
        assertEquals("CCS2", Connector("IEC_62196_T2_COMBO", "DC", 300.0).plugName)
        assertEquals("CHAdeMO", Connector("CHADEMO", "DC", 50.0).plugName)
        assertEquals("NEW_PLUG", Connector("NEW_PLUG", "AC", 7.0).plugName)
        assertEquals("DC · 300 kW", Connector("IEC_62196_T2_COMBO", "DC", 300.0).powerText)
        assertEquals("AC", Connector("IEC_62196_T2", "AC", null).powerText)
    }

    @Test fun dates() {
        val date = assertNotNull(MyPBDate.parseItalianDateTime("19/11/2026 08:01:17"))
        assertEquals(8, date.atZone(MyPBDate.rome).hour)
        assertEquals(LocalDate.of(2026, 11, 19), MyPBDate.parseDay("2026-11-19"))
        assertEquals(LocalDate.of(2026, 11, 19), MyPBDate.parseDay("19/11/2026"))
        assertNull(MyPBDate.parseDay("boh"))
        assertNull(MyPBDate.parseItalianDateTime("31/02/2026 08:00:00"))
        assertNotNull(MyPBDate.parseIso8601("2026-11-21T07:55:02+00:00"))
        assertNotNull(MyPBDate.parseIso8601("2026-11-21T07:55:02Z"))
    }

    @Test fun directionLinks() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=41.894700,12.493480&travelmode=driving",
            Directions.googleMaps(41.8947, 12.49348),
        )
        assertEquals("geo:41.894700,12.493480?q=41.894700,12.493480", Directions.geoUri(41.8947, 12.49348))
        assertEquals(
            "geo:41.894700,12.493480?q=41.894700,12.493480(Union%20-%20Trionfale)",
            Directions.geoUri(41.8947, 12.49348, "Union - Trionfale"),
        )
    }
}

class DisplayTests {
    @Test fun displayCase() {
        assertEquals("Trionfale 10019 00136", MyPBFormat.displayCase("TRIONFALE 10019 00136"))
        assertEquals("Valco S. Paolo 16", MyPBFormat.displayCase("VALCO S. PAOLO 16"))
        assertEquals("Sant'Angelo", MyPBFormat.displayCase("SANT'ANGELO"))
        assertEquals("Union - Trionfale", MyPBFormat.displayCase("UNION - TRIONFALE"))
        assertEquals("Api-Ip", MyPBFormat.displayCase("Api-Ip"))
        assertEquals("", MyPBFormat.displayCase(""))
    }

    @Test fun stationLines() {
        val detail = StationDetail.from(parse(fixture("gestore")).asObject())
        assertEquals("Union - Trionfale", detail.station.displayName)
        assertEquals("Trionfale 10019 00136, Roma", detail.station.displayAddress)
        assertEquals("Roma (RM)", detail.station.displayCity)
        assertEquals("Esso", Station(id = "7", brand = "Esso").displayName)
        assertEquals("Impianto 7", Station(id = "7").displayName)
        assertNull(Station(id = "7").displayAddress)
    }

    @Test fun chargingStationLines() {
        val detail = StationDetail.from(parse(fixture("gestore_elettrico")).asObject())
        // operator names kept as sent; full province name not repeated
        assertEquals("A2A E.MOBILITY S.R.L.", detail.station.displayName)
        assertEquals("Via Paolo da Cannobio, 9, Milano", detail.station.displayAddress)
        assertEquals("Milano", detail.station.displayCity)
        assertEquals(
            "Sesto San Giovanni (Milano)",
            Station(id = "ev-1", city = "Sesto San Giovanni", province = "Milano").displayCity,
        )
    }

    @Test fun communicationDate() {
        val date = assertNotNull(MyPBDate.parseItalianDateTime("16/11/2026 07:22:20"))
        assertEquals("16/11/2026 07:22", MyPBFormat.dateTime(date))
    }
}

class SearchFiltersTests {
    @Test fun defaultsMatchWebApp() {
        assertEquals(
            NearbySearch(41.9, 12.5, limit = SearchFilters.RESULT_LIMIT),
            SearchFilters().search(41.9, 12.5),
        )
    }

    @Test fun selectingFuel() {
        var filters = SearchFilters(fuel = Fuel.BENZINA, service = ServiceType.SELF_SERVICE)
        filters = filters.withFuel(Fuel.GASOLIO)
        assertEquals(ServiceType.SELF_SERVICE, filters.service) // fuel to fuel: kept
        filters = filters.withFuel(Fuel.ELETTRICO)
        assertEquals(Fuel.ELETTRICO, filters.fuel)
        assertNull(filters.service)
        filters = filters.copy(power = ChargingPower.AC).withFuel(Fuel.METANO)
        assertNull(filters.power)
        assertEquals(SortMode.PRICE, filters.search(1.0, 2.0).effectiveSort)
    }

    @Test fun preferences() {
        assertEquals(SearchPreferences(), SearchPreferences.decode(null))
        assertEquals(SearchPreferences(), SearchPreferences.decode("garbage"))
        assertEquals(SearchFilters(), SearchPreferences().filters)

        val preferences = SearchPreferences(Fuel.GASOLIO, 10.0)
        assertEquals(preferences, SearchPreferences.decode(preferences.encode()))
        assertEquals(SearchFilters(fuel = Fuel.GASOLIO, radiusKm = 10.0), preferences.filters)
        val electric = SearchPreferences(Fuel.ELETTRICO, 5.0)
        assertEquals(electric, SearchPreferences.decode(electric.encode()))
        // keys a future version adds don't make the stored defaults unreadable
        assertEquals(
            SearchPreferences(Fuel.GPL, 5.0),
            SearchPreferences.decode("""{"fuel":"GPL","radiusKm":5.0,"brand":"x"}"""),
        )
    }
}

class BrandMarkTests {
    @Test fun logoName() {
        assertEquals("eni", BrandMark.logoName("eni.svg"))
        assertEquals("ip", BrandMark.logoName("IP.SVG"))
        assertEquals("q8", BrandMark.logoName("q8"))
        assertNull(BrandMark.logoName(null))
        assertNull(BrandMark.logoName(""))
        assertNull(BrandMark.logoName("../eni.svg"))
    }

    @Test fun initial() {
        assertEquals("P", BrandMark.initial("Pompe Bianche"))
        assertEquals("K", BrandMark.initial(" keropetrol"))
        assertEquals("?", BrandMark.initial(""))
        assertEquals("?", BrandMark.initial(null))
    }

    /** Values from the web frontend's brandHue, so colours match the site. */
    @Test fun hueMatchesWebApp() {
        assertEquals(119, BrandMark.hue("Pompe Bianche"))
        assertEquals(303, BrandMark.hue("KEROPETROL"))
        assertEquals(255, BrandMark.hue(" Retitalia "))
        assertEquals(212, BrandMark.hue("àèì"))
        assertEquals(0, BrandMark.hue(null))
    }
}
