package it.corradoignoti.mypb.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Clock
import java.time.LocalDate

// Price history of one station: `/gestore/<id>/storico` (backend repo,
// mypb-api/app.py). Port of ios/Packages/MyPBKit/Sources/MyPBKit/PriceHistory.swift:
// one series per (fuel, self/servito), one point per day of the period with
// the 8 a.m. MIMIT price, plus statistics computed by the server so every
// client shows the same numbers. A day without data means the price did not
// change: it carries the last recorded price (the backend does it, also from
// before the period; for older backends that send null on those days the
// client does it, within the period).

/**
 * Period of the price history. The presets are rolling windows ending today
 * (Italian time); a [Custom] range must lie within the last 365 days.
 */
sealed interface HistoryPeriod {
    data object Week : HistoryPeriod
    data object Month : HistoryPeriod
    data object Year : HistoryPeriod
    data class Custom(val from: LocalDate, val to: LocalDate) : HistoryPeriod

    val queryParameters: List<Pair<String, String>>
        get() = when (this) {
            Week -> listOf("periodo" to "settimana")
            Month -> listOf("periodo" to "mese")
            Year -> listOf("periodo" to "anno")
            is Custom -> listOf("periodo" to "custom", "dal" to from.toString(), "al" to to.toString())
        }

    companion object {
        /** How far back a custom range may start, as the API enforces. */
        const val MAX_DAYS_BACK = 365L

        /** The days a custom range may span: from 365 days ago to today, Italian time. */
        fun customRange(clock: Clock = Clock.system(MyPBDate.rome)): ClosedRange<LocalDate> {
            val today = LocalDate.now(clock.withZone(MyPBDate.rome))
            return today.minusDays(MAX_DAYS_BACK)..today
        }
    }
}

/** `/gestore/<id>/storico`: the price history of one station over a period. */
data class PriceHistory(
    val stationId: String,
    /** First and last day of the period. */
    val from: LocalDate,
    val to: LocalDate,
    /**
     * giorniDisponibili: days of the period loaded for any station; 0 means
     * MIMIT has not published data for the period yet. Null from backends
     * that don't send it.
     */
    val availableDays: Int?,
    val series: List<PriceSeries>,
) {
    /** No data for anyone in the period, as opposed to a station without prices. */
    val isPeriodWithoutData: Boolean get() = series.isEmpty() && availableDays == 0

    /** Fuels with a series: Benzina, Gasolio, GPL, Metano first, then alphabetical. */
    val fuels: List<String> get() = series.map { it.fuel }.distinct().sortedWith(FUEL_ORDER)

    /** The series of one fuel, self first. */
    fun series(fuel: String): List<PriceSeries> =
        series.filter { it.fuel == fuel }.sortedByDescending { it.isSelfService }

    internal companion object {
        private val PREFERRED = listOf("Benzina", "Gasolio", "GPL", "Metano")

        val FUEL_ORDER: Comparator<String> = compareBy<String> { fuel ->
            PREFERRED.indexOf(fuel).takeIf { it >= 0 } ?: PREFERRED.size
        }.thenComparator { a, b -> java.text.Collator.getInstance(java.util.Locale.ITALY).compare(a, b) }

        fun from(json: JsonObject) = PriceHistory(
            stationId = json.lossyString("idImpianto") ?: throw ParseException("idImpianto missing"),
            from = json.day("dal") ?: throw ParseException("dal missing"),
            to = json.day("al") ?: throw ParseException("al missing"),
            availableDays = json.lossyInt("giorniDisponibili"),
            series = (json["serie"] as? JsonArray)?.map { PriceSeries.from(it.asObject()) } ?: emptyList(),
        )
    }
}

/** The daily prices of one fuel, self or servito, over the period. */
data class PriceSeries(
    val fuel: String,
    val isSelfService: Boolean,
    /** One point per day of the period, in date order. */
    val points: List<PricePoint>,
    val stats: PriceStats,
) {
    /** "Self" / "Servito". */
    val serviceName: String get() = if (isSelfService) "Self" else "Servito"

    /**
     * Runs of consecutive days with a price: a chart draws each as its own
     * line. With carried prices there is a break only before the first known price.
     */
    val segments: List<List<PricePoint>>
        get() {
            val runs = mutableListOf<List<PricePoint>>()
            var current = mutableListOf<PricePoint>()
            for (point in points) {
                if (point.price == null) {
                    if (current.isNotEmpty()) runs += current
                    current = mutableListOf()
                } else {
                    current += point
                }
            }
            if (current.isNotEmpty()) runs += current
            return runs
        }

    /** The most recent point with a price. */
    val lastPriced: PricePoint? get() = points.lastOrNull { it.price != null }

    /** Days with a price, recorded or carried. */
    val coveredDays: Int get() = points.count { it.price != null }

    /** Some days before the first known price have no price at all. */
    val hasUncoveredDays: Boolean get() = coveredDays < points.size

    /**
     * The line split where it switches between recorded and carried prices,
     * so a chart can dash the carried stretches. A run is the days that share
     * the state plus the next day, where its step line ends: drawn with a step
     * at the end, each day's price runs to the next day.
     */
    val lineRuns: List<PriceLineRun>
        get() {
            val runs = mutableListOf<PriceLineRun>()
            for (segment in segments) {
                var start = 0
                for (index in 1..segment.size) {
                    if (index < segment.size && segment[index].isCarried == segment[start].isCarried) continue
                    val end = minOf(index, segment.size - 1)
                    runs += PriceLineRun(segment[start].isCarried, segment.subList(start, end + 1))
                    start = index
                }
            }
            return runs
        }

    internal companion object {
        /**
         * Fills the days without a price with the last recorded one: what the
         * backend does since `dataPrezzo`, done here for older backends. Points
         * that already have a price keep it (and get their own day as priceDay).
         */
        fun carryingForward(points: List<PricePoint>): List<PricePoint> {
            var last: PricePoint? = null
            return points.map { point ->
                if (point.price != null) {
                    point.copy(priceDay = point.priceDay ?: point.day).also { last = it }
                } else {
                    last?.let { point.copy(price = it.price, priceDay = it.priceDay) } ?: point
                }
            }
        }

        fun from(json: JsonObject) = PriceSeries(
            fuel = json.string("carburante") ?: throw ParseException("carburante missing"),
            isSelfService = json.lossyString("isSelf") == "1",
            points = carryingForward(
                (json["punti"] as? JsonArray)?.map { PricePoint.from(it.asObject()) } ?: emptyList(),
            ),
            stats = PriceStats.from(json["statistiche"]?.asObject() ?: throw ParseException("statistiche missing")),
        )
    }
}

/**
 * A stretch of a series' line where every day is recorded, or every day
 * carried; [points] also holds the next day, where the stretch ends.
 */
data class PriceLineRun(val isCarried: Boolean, val points: List<PricePoint>)

/**
 * The price in force on one day: recorded that day at 8 a.m., or carried
 * from the last recorded one. Null only before the first known price.
 */
data class PricePoint(
    val day: LocalDate,
    val price: Double?,
    /** dataPrezzo: the day the price was recorded (== day unless carried); null when there is no price. */
    val priceDay: LocalDate? = null,
) {
    /** No price recorded this day: it shows the last recorded one. */
    val isCarried: Boolean get() = price != null && priceDay != null && priceDay != day

    internal companion object {
        fun from(json: JsonObject): PricePoint {
            val price = json.lossyDouble("prezzo")
            return PricePoint(
                day = json.day("data") ?: throw ParseException("data missing"),
                price = price,
                priceDay = if (price == null) null else json.day("dataPrezzo"),
            )
        }
    }
}

/**
 * Statistics of one series over the period, as computed by the API.
 * Every value is null when the series has no price in the period.
 */
data class PriceStats(
    val minimum: Double?,
    /** First day with the minimum price. */
    val minimumDay: LocalDate?,
    val maximum: Double?,
    /** First day with the maximum price. */
    val maximumDay: LocalDate?,
    /**
     * Mean of the daily prices over every day with a price, carried ones
     * included (older backends: over the recorded days only).
     */
    val average: Double?,
    val first: Double?,
    val last: Double?,
    /** last - first. */
    val change: Double?,
    /** (last - first) / first * 100. */
    val changePercent: Double?,
    /** Days with a price recorded that day. */
    val daysWithData: Int,
    val totalDays: Int,
) {
    /** Some days of the period have no recorded price. */
    val isPartial: Boolean get() = daysWithData < totalDays

    internal companion object {
        fun from(json: JsonObject) = PriceStats(
            minimum = json.lossyDouble("min"),
            minimumDay = json.day("dataMin"),
            maximum = json.lossyDouble("max"),
            maximumDay = json.day("dataMax"),
            average = json.lossyDouble("media"),
            first = json.lossyDouble("primo"),
            last = json.lossyDouble("ultimo"),
            change = json.lossyDouble("variazioneAssoluta"),
            changePercent = json.lossyDouble("variazionePerc"),
            daysWithData = json.lossyInt("giorniConDati") ?: 0,
            totalDays = json.lossyInt("giorniTotali") ?: 0,
        )
    }
}

/** An integer sent as a JSON number (possibly with decimals) or a numeric string. */
internal fun JsonObject.lossyInt(key: String): Int? = lossyDouble(key)?.toInt()

/** A "yyyy-MM-dd" day; null when missing, null or not a day. */
internal fun JsonObject.day(key: String): LocalDate? = string(key)?.let(MyPBDate::parseDay)
