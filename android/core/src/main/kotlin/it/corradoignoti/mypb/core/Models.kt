package it.corradoignoti.mypb.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate

// Kotlin mirrors of the MyPB API responses (see mypb-api/app.py), ported
// from ios/Packages/MyPBKit/Sources/MyPBKit/Models.swift.
//
// The API is loosely typed: every db column is TEXT, so coordinates and the
// prices in /gestore arrive as strings, while /aroundme returns `prezzo` and
// `distanceKm` as numbers. Parsing here is tolerant (string or number) so a
// backend fix to proper numbers won't break shipped apps. That's why the
// models are built by hand from a JsonObject instead of generated serializers.

/** Registry data for one fuel station ("impianto"). */
data class Station(
    val id: String,
    /** gestore */
    val operatorName: String? = null,
    /** bandiera */
    val brand: String? = null,
    /** bandieraLogo: file name of the brand logo ("eni.svg"), null when the brand has none. See [BrandMark]. */
    val logoFile: String? = null,
    /** tipoImpianto (Stradale, Autostradale, ...) */
    val kind: String? = null,
    /** nomeImpianto */
    val name: String? = null,
    /** indirizzo */
    val address: String? = null,
    /** comune */
    val city: String? = null,
    /** provincia */
    val province: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    /** EV charging stations (PUN data) have ids starting with "ev-"; MIMIT fuel station ids are numeric. */
    val isChargingStation: Boolean get() = id.startsWith("ev-")

    /** Both coordinates, when present and valid. */
    val coordinate: Coordinate?
        get() = if (latitude != null && longitude != null) Coordinate(latitude, longitude) else null

    /**
     * "Union - Trionfale"; falls back to the brand, then the id. Charging
     * station names (the operator) are kept as sent: they are not ALL CAPS
     * by convention, and "A2A E.MOBILITY S.R.L." would become "A2a E.Mobility…".
     */
    val displayName: String
        get() = when {
            !name.isNullOrEmpty() -> if (isChargingStation) name else MyPBFormat.displayCase(name)
            !brand.isNullOrEmpty() -> brand
            else -> "Impianto $id"
        }

    /** "Trionfale 10019 00136, Roma". */
    val displayAddress: String?
        get() = listOfNotNull(address, city)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map(MyPBFormat::displayCase)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")

    /** "Roma (RM)". Charging stations carry the province's full name, so "Milano" rather than "Milano (Milano)". */
    val displayCity: String?
        get() {
            if (city.isNullOrEmpty()) return null
            val name = MyPBFormat.displayCase(city)
            return if (province.isNullOrEmpty() || province.equals(city, ignoreCase = true)) name else "$name ($province)"
        }

    internal companion object {
        fun from(json: JsonObject) = Station(
            id = json.lossyString("idImpianto") ?: throw ParseException("idImpianto missing"),
            operatorName = json.string("gestore"),
            brand = json.string("bandiera"),
            logoFile = json.string("bandieraLogo"),
            kind = json.string("tipoImpianto"),
            name = json.string("nomeImpianto"),
            address = json.string("indirizzo"),
            city = json.string("comune"),
            province = json.string("provincia"),
            latitude = json.lossyDouble("latitudine"),
            longitude = json.lossyDouble("longitudine"),
        )
    }
}

data class Coordinate(val latitude: Double, val longitude: Double)

/**
 * One result of `/aroundme`: a station plus its distance and (for
 * `sort=price`) its lowest price for the requested fuel, or (for
 * Elettrico) its highest charging power.
 */
data class NearbyStation(
    val station: Station,
    val distanceKm: Double,
    /** Lowest price for the requested fuel; null when the station has no price for it, or for alphabetical sort. */
    val price: Double?,
    /**
     * Highest power among the station's connectors (of the requested power
     * class, when filtered), in kW. Charging stations only; null when no
     * connector declares it.
     */
    val maxPowerKw: Double? = null,
) {
    val id: String get() = station.id

    internal companion object {
        fun from(json: JsonObject) = NearbyStation(
            station = Station.from(json),
            distanceKm = json.lossyDouble("distanceKm") ?: throw ParseException("distanceKm missing or not a number"),
            price = json.lossyDouble("prezzo"),
            maxPowerKw = json.lossyDouble("potenzaMaxKw"),
        )
    }
}

/** What the highlighted result stands for. */
enum class Highlight { CHEAPEST, NEAREST }

/** The highlighted result: what it stands for, its rank and the station. */
data class HighlightedStation(val kind: Highlight, val rank: Int, val item: NearbyStation)

/** The cheapest result with its 1-based position in the results (the rank shown on rows and pins). */
data class RankedStation(val rank: Int, val item: NearbyStation)

data class NearbySearchResult(
    val center: Coordinate,
    val radiusKm: Double,
    val sort: SortMode,
    val order: SortOrder,
    /** Number of results returned. */
    val count: Int,
    /** Stations within the radius before `limit`; null from API versions without `limit`. */
    val total: Int?,
    val results: List<NearbyStation>,
) {
    /** True when `limit` dropped some stations within the radius. */
    val isTruncated: Boolean get() = (total ?: count) > count

    /**
     * The station with the lowest price for the searched fuel. Ties go to the
     * nearest. Null when no result has a price (alphabetical sort, or no
     * station sells the fuel), and when the results are the most expensive
     * ones cut by `limit`: the real cheapest isn't among them.
     */
    val cheapest: RankedStation?
        get() {
            if (isTruncated && order == SortOrder.DESCENDING) return null
            return results.withIndex()
                .filter { it.value.price != null }
                .minWithOrNull(compareBy({ it.value.price!! }, { it.value.distanceKm }))
                ?.let { RankedStation(it.index + 1, it.value) }
        }

    /**
     * The nearest station. Null when there are no results, and when the
     * results are the farthest ones cut by `limit`: the real nearest isn't among them.
     */
    val nearest: RankedStation?
        get() {
            if (isTruncated && order == SortOrder.DESCENDING) return null
            return results.withIndex()
                .minByOrNull { it.value.distanceKm }
                ?.let { RankedStation(it.index + 1, it.value) }
        }

    /**
     * The result shown on top of the list and map: the nearest for
     * `sort=distance` (Elettrico, no prices), the cheapest otherwise.
     */
    val highlighted: HighlightedStation?
        get() = if (sort == SortMode.DISTANCE) {
            nearest?.let { HighlightedStation(Highlight.NEAREST, it.rank, it.item) }
        } else {
            cheapest?.let { HighlightedStation(Highlight.CHEAPEST, it.rank, it.item) }
        }

    internal companion object {
        fun from(json: JsonObject): NearbySearchResult {
            val center = json["center"] as? JsonObject ?: throw ParseException("center missing")
            val results = json["results"] as? JsonArray ?: throw ParseException("results missing")
            return NearbySearchResult(
                center = Coordinate(
                    center.lossyDouble("lat") ?: throw ParseException("center.lat missing"),
                    center.lossyDouble("lon") ?: throw ParseException("center.lon missing"),
                ),
                radiusKm = json.lossyDouble("radiusKm") ?: throw ParseException("radiusKm missing"),
                sort = json.string("sort")?.let(SortMode::fromApi) ?: throw ParseException("sort missing"),
                order = json.string("order")?.let(SortOrder::fromApi) ?: throw ParseException("order missing"),
                count = json.lossyDouble("count")?.toInt() ?: throw ParseException("count missing"),
                total = json.lossyDouble("total")?.toInt(),
                results = results.map { NearbyStation.from(it.asObject()) },
            )
        }
    }
}

/** A single price line of a station (`/gestore` → `prezzi[]`). */
data class FuelPrice(
    /** descCarburante as sent by MIMIT (e.g. "Benzina", "Gasolio", "HiQ Perform+"). */
    val fuel: String,
    val price: Double?,
    val isSelfService: Boolean,
    /** Raw "dd/MM/yyyy HH:mm:ss" (Italian local time) as sent by the API. */
    val communicatedAtText: String?,
) {
    val communicatedAt: Instant? get() = communicatedAtText?.let(MyPBDate::parseItalianDateTime)

    internal companion object {
        fun from(json: JsonObject) = FuelPrice(
            fuel = json.string("carburante") ?: throw ParseException("carburante missing"),
            price = json.lossyDouble("prezzo"),
            isSelfService = json.lossyString("isSelf") == "1",
            communicatedAtText = json.string("dataComunicazione"),
        )
    }
}

/**
 * One kind of connector of a charging station (`/gestore` → `connettori[]`):
 * the connectors with the same plug, current and power, and how many.
 */
data class Connector(
    /** OCPI connector standard ("IEC_62196_T2", "CHADEMO"…). See [plugName]. */
    val plug: String,
    /** "AC" or "DC". */
    val current: String,
    val powerKw: Double?,
    val count: Int = 1,
) {
    val isDC: Boolean get() = current.equals("DC", ignoreCase = true)

    /** The power class the API's `potenza` filter puts this connector in. */
    val powerClass: ChargingPower
        get() = when {
            !isDC -> ChargingPower.AC
            (powerKw ?: 0.0) >= ChargingPower.HPC_THRESHOLD_KW -> ChargingPower.HPC
            else -> ChargingPower.DC
        }

    /** Common name of the plug ("Type 2", "CCS2"…); the raw OCPI code when unknown. */
    val plugName: String
        get() = when (plug.uppercase(java.util.Locale.ROOT)) {
            "IEC_62196_T1" -> "Type 1"
            "IEC_62196_T1_COMBO" -> "CCS1"
            "IEC_62196_T2" -> "Type 2"
            "IEC_62196_T2_COMBO" -> "CCS2"
            "IEC_62196_T3A" -> "Type 3A"
            "IEC_62196_T3C" -> "Type 3C"
            "CHADEMO" -> "CHAdeMO"
            "CHAOJI" -> "ChaoJi"
            "GBT_AC" -> "GB/T AC"
            "GBT_DC" -> "GB/T DC"
            "TESLA_R", "TESLA_S" -> "Tesla"
            "DOMESTIC_F" -> "Schuko"
            "DOMESTIC_L" -> "Presa italiana"
            "IEC_60309_2_SINGLE_16" -> "CEE monofase"
            "IEC_60309_2_THREE_16", "IEC_60309_2_THREE_32", "IEC_60309_2_THREE_64" -> "CEE trifase"
            "" -> "Connettore"
            else -> plug
        }

    /** "DC · 300 kW" / "AC · 22 kW"; just the current when the power is unknown. */
    val powerText: String
        get() = when {
            powerKw == null -> current
            current.isEmpty() -> MyPBFormat.power(powerKw)
            else -> "$current · ${MyPBFormat.power(powerKw)}"
        }

    internal companion object {
        fun from(json: JsonObject) = Connector(
            plug = json.lossyString("presa") ?: "",
            current = json.lossyString("corrente") ?: "",
            powerKw = json.lossyDouble("potenzaKw"),
            count = json.lossyDouble("quanti")?.toInt()?.coerceAtLeast(1) ?: 1,
        )
    }
}

/**
 * `/gestore/<id>`: registry data + every price of one station, or the
 * connectors of a charging station (which has no prices).
 */
data class StationDetail(
    val station: Station,
    val prices: List<FuelPrice>,
    /** Charging stations only, highest power first (as sent); empty otherwise. */
    val connectors: List<Connector> = emptyList(),
) {
    internal companion object {
        fun from(json: JsonObject) = StationDetail(
            station = Station.from(json),
            prices = (json["prezzi"] as? JsonArray)?.map { FuelPrice.from(it.asObject()) } ?: emptyList(),
            // optional extra: a malformed list never fails the station
            connectors = runCatching {
                (json["connettori"] as? JsonArray)?.map { Connector.from(it.asObject()) }
            }.getOrNull() ?: emptyList(),
        )
    }
}

/** `/status`: when prices were last updated. Every field may be null. */
data class PriceStatus(
    /** MIMIT extraction date, as found in the CSV banner (ISO or Italian format). */
    val extractionDateText: String?,
    /** ISO 8601 UTC timestamp of the import into mypb.db. */
    val importedAtText: String?,
    /** Most recent dtComu among prices ("dd/MM/yyyy HH:mm:ss"). */
    val lastCommunicationText: String?,
    /** ISO 8601 UTC timestamp of the last successful charging data (PUN) import; absent on backends before Elettrico. */
    val chargingUpdatedAtText: String? = null,
) {
    val extractionDate: LocalDate? get() = extractionDateText?.let(MyPBDate::parseDay)
    val importedAt: Instant? get() = importedAtText?.let(MyPBDate::parseIso8601)
    val lastCommunication: Instant? get() = lastCommunicationText?.let(MyPBDate::parseItalianDateTime)
    val chargingUpdatedAt: Instant? get() = chargingUpdatedAtText?.let(MyPBDate::parseIso8601)

    internal companion object {
        fun from(json: JsonObject) = PriceStatus(
            extractionDateText = json.string("dataEstrazione"),
            importedAtText = json.string("dataImportazione"),
            lastCommunicationText = json.string("ultimaComunicazione"),
            chargingUpdatedAtText = json.string("ricaricaAggiornataAl"),
        )
    }
}

// MARK: - Lenient JSON helpers

internal class ParseException(message: String) : Exception(message)

internal fun JsonElement.asObject(): JsonObject = this as? JsonObject ?: throw ParseException("expected an object")

private fun JsonObject.primitive(key: String): JsonPrimitive? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }

/** A JSON string; null for missing, null or non-string values. */
internal fun JsonObject.string(key: String): String? =
    primitive(key)?.takeIf { it.isString }?.content

/** A string sent either as a JSON string or as a number. */
internal fun JsonObject.lossyString(key: String): String? {
    val p = primitive(key) ?: return null
    if (p.isString) return p.content
    // numbers: "12", not "12.0"
    return p.content.takeIf { it.toDoubleOrNull() != null }
}

/** A Double sent either as a JSON number or as a numeric string ("1,9" too); null otherwise. */
internal fun JsonObject.lossyDouble(key: String): Double? {
    val p = primitive(key) ?: return null
    val text = if (p.isString) p.content.trim().replace(',', '.') else p.content
    return text.toDoubleOrNull()?.takeIf { it.isFinite() }
}
