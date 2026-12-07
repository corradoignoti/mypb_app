package it.corradoignoti.mypb.core

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Port of ios/Packages/MyPBKit/Tests/MyPBKitTests/PriceHistoryTests.swift, on the
// same fixtures: real production responses of /v1/gestore/54235/storico.
//   storico.json         custom range 2026-09-01..30 (MIMIT has no data on 09-05:
//                        the backend carries 09-04's price, dataPrezzo)
//   storico_vecchio.json the same range from the backend before dataPrezzo
//                        (null on 09-05): the client carries prices itself
//   storico_vuoto.json  custom range 2026-10-01..31, before the Q4 archive: no data at all

private fun fixture(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/$name.json")) { "fixture $name" }.readText()

private fun history(text: String) = PriceHistory.from(Json.parseToJsonElement(text).asObject())

private fun day(text: String): LocalDate = LocalDate.parse(text)

class PriceHistoryTests {
    @Test
    fun decodesSeriesPointsAndStats() {
        val history = history(fixture("storico"))
        assertEquals("54235", history.stationId)
        assertEquals(day("2026-09-01"), history.from)
        assertEquals(day("2026-09-30"), history.to)
        assertEquals(29, history.availableDays)
        assertFalse(history.isPeriodWithoutData)
        assertEquals(listOf("Benzina", "Gasolio"), history.fuels)

        val benzina = history.series("Benzina").first()
        assertTrue(benzina.isSelfService)
        assertEquals("Self", benzina.serviceName)
        assertEquals(30, benzina.points.size)
        assertEquals(day("2026-09-01"), benzina.points.first().day)
        // a day without data carries the last recorded price
        val gap = benzina.points.first { it.day == day("2026-09-05") }
        val before = benzina.points.first { it.day == day("2026-09-04") }
        assertEquals(before.price, gap.price)
        assertEquals(day("2026-09-04"), gap.priceDay)
        assertTrue(gap.isCarried)
        assertFalse(before.isCarried)
        assertEquals(day("2026-09-04"), before.priceDay)
        assertEquals(30, benzina.coveredDays)
        assertFalse(benzina.hasUncoveredDays)

        val stats = benzina.stats
        assertEquals(2.075, stats.average) // carried days included
        assertEquals(1.967, stats.minimum)
        assertEquals(day("2026-09-01"), stats.minimumDay)
        assertEquals(2.157, stats.maximum)
        assertEquals(9.66, stats.changePercent)
        assertEquals(29, stats.daysWithData)
        assertEquals(30, stats.totalDays)
        assertTrue(stats.isPartial)
    }

    @Test
    fun carriesPricesForOlderBackends() {
        val old = history(fixture("storico_vecchio"))
        val current = history(fixture("storico"))
        val benzina = old.series("Benzina").first()
        val gap = benzina.points.first { it.day == day("2026-09-05") }
        assertTrue(gap.isCarried)
        assertEquals(day("2026-09-04"), gap.priceDay)
        assertEquals(2.077, benzina.stats.average) // recorded days only, as that backend computed it
        // the client's carrying gives the same points the backend now sends
        assertEquals(current.series.map { it.points }, old.series.map { it.points })
    }

    @Test
    fun carriedPricesMakeOneLineWithDashedRuns() {
        val benzina = history(fixture("storico")).series("Benzina").first()
        assertEquals(1, benzina.segments.size)
        assertEquals(day("2026-09-30"), benzina.lastPriced?.day)
        // recorded 01..04 (+ 05 where it ends), carried 05 (+ 06), recorded 06..30
        val runs = benzina.lineRuns
        assertEquals(listOf(false, true, false), runs.map { it.isCarried })
        assertEquals(
            listOf(day("2026-09-01"), day("2026-09-02"), day("2026-09-03"), day("2026-09-04"), day("2026-09-05")),
            runs[0].points.map { it.day },
        )
        assertEquals(listOf(day("2026-09-05"), day("2026-09-06")), runs[1].points.map { it.day })
        assertEquals(day("2026-09-06"), runs[2].points.first().day)
        assertEquals(day("2026-09-30"), runs[2].points.last().day)
    }

    @Test
    fun decodesCarriedPricesFromTheBackend() {
        // backend with dataPrezzo: carried from before the period, no price
        // before the first known one in another series
        val json = """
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
        """
        val (selfService, servito) = history(json).series("Benzina")

        assertEquals(listOf(true, false, true, true), selfService.points.map { it.isCarried })
        assertEquals(day("2026-11-20"), selfService.points[0].priceDay)
        assertEquals(day("2026-12-02"), selfService.points[3].priceDay)
        assertEquals(listOf(true, false, true), selfService.lineRuns.map { it.isCarried })
        assertEquals(1.875, selfService.stats.average)
        assertEquals(1, selfService.stats.daysWithData)

        assertNull(servito.points[0].price)
        assertNull(servito.points[0].priceDay)
        assertEquals(2, servito.coveredDays)
        assertTrue(servito.hasUncoveredDays)
        assertEquals(1, servito.segments.size)
        assertEquals(listOf(false, true), servito.lineRuns.map { it.isCarried })
    }

    @Test
    fun periodWithoutAnyData() {
        val history = history(fixture("storico_vuoto"))
        assertTrue(history.series.isEmpty())
        assertEquals(0, history.availableDays)
        assertTrue(history.isPeriodWithoutData)
        assertTrue(history.fuels.isEmpty())
    }

    @Test
    fun stationWithoutPricesIsNotAPeriodWithoutData() {
        val history = history("""{"idImpianto":"1","periodo":"anno","dal":"2025-12-07","al":"2026-12-06","giorniDisponibili":300,"serie":[]}""")
        assertFalse(history.isPeriodWithoutData)
    }

    @Test
    fun toleratesBackendWithoutAvailableDaysAndLooseTypes() {
        // API before giorniDisponibili; numbers as strings, isSelf as a number
        val history = history(
            """
            {"idImpianto":7,"periodo":"settimana","dal":"2026-11-30","al":"2026-12-06","serie":[
              {"carburante":"GPL","isSelf":0,"punti":[{"data":"2026-12-05","prezzo":"0,849"},{"data":"2026-12-06","prezzo":null}],
               "statistiche":{"min":"0.849","dataMin":"2026-12-05","max":0.849,"dataMax":null,"media":0.849,"primo":0.849,
                 "ultimo":0.849,"variazioneAssoluta":0.0,"variazionePerc":0.0,"giorniConDati":"1","giorniTotali":2.0}}]}
            """,
        )
        assertEquals("7", history.stationId)
        assertNull(history.availableDays)
        assertFalse(history.isPeriodWithoutData)
        val gpl = history.series.first()
        assertFalse(gpl.isSelfService)
        assertEquals(0.849, gpl.points.first().price)
        assertEquals(0.849, gpl.points.last().price)
        assertTrue(gpl.points.last().isCarried)
        assertEquals(0.849, gpl.stats.minimum)
        assertNull(gpl.stats.maximumDay)
        assertEquals(1, gpl.stats.daysWithData)
        assertEquals(2, gpl.stats.totalDays)
    }

    @Test
    fun selfFirstAndPreferredFuelOrder() {
        val stats = PriceStats(null, null, null, null, null, null, null, null, null, 0, 0)
        val history = PriceHistory(
            "1", day("2026-01-01"), day("2026-01-01"), 1,
            listOf(
                PriceSeries("HVO", false, emptyList(), stats),
                PriceSeries("Metano", false, emptyList(), stats),
                PriceSeries("Benzina", false, emptyList(), stats),
                PriceSeries("Benzina", true, emptyList(), stats),
                PriceSeries("Blue Diesel", true, emptyList(), stats),
            ),
        )
        assertEquals(listOf("Benzina", "Metano", "Blue Diesel", "HVO"), history.fuels)
        assertEquals(listOf("Self", "Servito"), history.series("Benzina").map { it.serviceName })
    }

    @Test
    fun requestsPeriods() = runBlocking {
        val body = fixture("storico")
        val requests = mutableListOf<Request>()
        val client = MyPBClient("https://example.test/v1".toHttpUrl()) { request ->
            requests += request
            HttpResponse(200, body)
        }
        client.priceHistory("54235", HistoryPeriod.Week)
        client.priceHistory("54235", HistoryPeriod.Month)
        client.priceHistory("54235", HistoryPeriod.Year)
        client.priceHistory("54235", HistoryPeriod.Custom(day("2026-09-01"), day("2026-09-30")))
        assertTrue(requests.all { it.url.encodedPath == "/v1/gestore/54235/storico" })
        assertEquals(
            listOf(
                mapOf("periodo" to "settimana"),
                mapOf("periodo" to "mese"),
                mapOf("periodo" to "anno"),
                mapOf("periodo" to "custom", "dal" to "2026-09-01", "al" to "2026-09-30"),
            ),
            requests.map { r -> r.url.queryParameterNames.associateWith { r.url.queryParameter(it).orEmpty() } },
        )
    }

    @Test
    fun mapsUnavailableHistory() {
        val client = MyPBClient("https://example.test".toHttpUrl()) {
            HttpResponse(503, """{"error":"price history is not available"}""")
        }
        val error = assertFailsWith<MyPBException.Server> {
            runBlocking { client.priceHistory("1", HistoryPeriod.Year) }
        }
        assertEquals(503, error.status)
    }

    @Test
    fun customRangeIsTheLast365Days() {
        val now = ZonedDateTime.of(2026, 12, 6, 23, 30, 0, 0, MyPBDate.rome)
        val range = HistoryPeriod.customRange(Clock.fixed(now.toInstant(), MyPBDate.rome))
        assertEquals(day("2026-12-06"), range.endInclusive)
        assertEquals(day("2025-12-06"), range.start)
    }

    @Test
    fun formatting() {
        assertEquals("€/l", MyPBFormat.unit("Benzina"))
        assertEquals("€/kg", MyPBFormat.unit("Metano"))
        assertEquals("€/l", MyPBFormat.unit("L-GNC"))
        assertEquals("1,967 €/l", MyPBFormat.price(1.967, "Benzina"))
        assertEquals("-", MyPBFormat.price(null, "Benzina"))
        assertEquals("1,900", MyPBFormat.priceValue(1.9))
        assertEquals("+0,020", MyPBFormat.signedPrice(0.02))
        assertEquals("−0,015", MyPBFormat.signedPrice(-0.015))
        assertEquals("0,000", MyPBFormat.signedPrice(0.0))
        assertEquals("+1,05%", MyPBFormat.signedPercent(1.05))
        assertEquals("−0,4%", MyPBFormat.signedPercent(-0.4))
        assertEquals("05/09/2026", MyPBFormat.day(day("2026-09-05")))
        assertEquals("05/09", MyPBFormat.shortDay(day("2026-09-05")))
        assertNotNull(HistoryPeriod.customRange())
    }
}
