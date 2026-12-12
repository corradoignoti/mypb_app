package it.corradoignoti.mypb.core

import kotlinx.serialization.Serializable
import java.util.Locale

/** Fuels offered in the search filter (the web app's set plus Elettrico). */
@Serializable
enum class Fuel(
    /** Value sent as `fuel=` and shown in the UI. */
    val displayName: String,
) {
    BENZINA("Benzina"),
    GASOLIO("Gasolio"),
    GPL("GPL"),
    METANO("Metano"),

    /** EV charging stations (PUN data): no prices, sorted by distance. */
    ELETTRICO("Elettrico");

    /** True for charging stations, which have no prices and no self/servito. */
    val isElectric: Boolean get() = this == ELETTRICO
}

@Serializable
enum class SortMode(val apiValue: String) {
    ALPHABETICAL("alpha"),
    PRICE("price"),

    /** Nearest first, no prices. The only sort the API accepts with Elettrico. */
    DISTANCE("distance");

    companion object {
        fun fromApi(value: String): SortMode? = entries.firstOrNull { it.apiValue == value }
    }
}

@Serializable
enum class SortOrder(val apiValue: String) {
    ASCENDING("asc"),
    DESCENDING("desc");

    companion object {
        fun fromApi(value: String): SortOrder? = entries.firstOrNull { it.apiValue == value }
    }
}

/** Self-service vs attended (servito) pumps. `null` in a query means "Tutti". */
@Serializable
enum class ServiceType(val apiValue: String) {
    SELF_SERVICE("1"),
    ATTENDED("0"),
}

/**
 * Charging power class sent as `potenza=` with Elettrico. `null` in a query
 * means "Tutte". It replaces [ServiceType] for charging stations.
 */
@Serializable
enum class ChargingPower(val apiValue: String) {
    /** Alternating current. */
    AC("ac"),

    /** Direct current below 150 kW. */
    DC("dc"),

    /** Direct current from 150 kW up. */
    HPC("hpc");

    val displayName: String get() = apiValue.uppercase(Locale.ROOT)

    companion object {
        /** DC power from which a connector counts as HPC, in kW. */
        const val HPC_THRESHOLD_KW = 150.0
    }
}

/** Parameters of a `/aroundme` search. Defaults match the web app. */
data class NearbySearch(
    val latitude: Double,
    val longitude: Double,
    val radiusKm: Double = 2.0,
    val sort: SortMode = SortMode.PRICE,
    val order: SortOrder = SortOrder.ASCENDING,
    val fuel: Fuel = Fuel.BENZINA,
    val service: ServiceType? = null,
    /** Charging power filter; only sent with Elettrico. */
    val power: ChargingPower? = null,
    /** Max number of results. Ignored by API versions without `limit`. */
    val limit: Int? = null,
) {
    val queryParameters: List<Pair<String, String>>
        get() = buildList {
            add("lat" to coordinateString(latitude))
            add("lon" to coordinateString(longitude))
            add("radius" to radiusKm.toString())
            add("sort" to effectiveSort.apiValue)
            add("order" to order.apiValue)
            // like the web app: fuel only matters (and is required) for sort=price;
            // Elettrico always needs it, or the API returns fuel stations
            if (effectiveSort == SortMode.PRICE || fuel.isElectric) add("fuel" to fuel.displayName)
            // the API rejects self with Elettrico and potenza without it
            if (fuel.isElectric) power?.let { add("potenza" to it.apiValue) }
            else service?.let { add("self" to it.apiValue) }
            limit?.let { add("limit" to it.toString()) }
        }

    /** The sort actually requested: Elettrico only accepts `distance`. */
    val effectiveSort: SortMode get() = if (fuel.isElectric) SortMode.DISTANCE else sort

    companion object {
        /** 6 decimals (~10 cm), locale-independent. */
        fun coordinateString(value: Double): String = String.format(Locale.ROOT, "%.6f", value)
    }
}
