package it.corradoignoti.mypb.core

import kotlinx.serialization.Serializable
import java.util.Locale

/** Fuels offered in the search filter (same set as the web app). */
@Serializable
enum class Fuel(
    /** Value sent as `fuel=` and shown in the UI. */
    val displayName: String,
) {
    BENZINA("Benzina"),
    GASOLIO("Gasolio"),
    GPL("GPL"),
    METANO("Metano"),
}

@Serializable
enum class SortMode(val apiValue: String) {
    ALPHABETICAL("alpha"),
    PRICE("price");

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

/** Parameters of a `/aroundme` search. Defaults match the web app. */
data class NearbySearch(
    val latitude: Double,
    val longitude: Double,
    val radiusKm: Double = 2.0,
    val sort: SortMode = SortMode.PRICE,
    val order: SortOrder = SortOrder.ASCENDING,
    val fuel: Fuel = Fuel.BENZINA,
    val service: ServiceType? = null,
    /** Max number of results. Ignored by API versions without `limit`. */
    val limit: Int? = null,
) {
    val queryParameters: List<Pair<String, String>>
        get() = buildList {
            add("lat" to coordinateString(latitude))
            add("lon" to coordinateString(longitude))
            add("radius" to radiusKm.toString())
            add("sort" to sort.apiValue)
            add("order" to order.apiValue)
            // like the web app: fuel only matters (and is required) for sort=price
            if (sort == SortMode.PRICE) add("fuel" to fuel.displayName)
            service?.let { add("self" to it.apiValue) }
            limit?.let { add("limit" to it.toString()) }
        }

    companion object {
        /** 6 decimals (~10 cm), locale-independent. */
        fun coordinateString(value: Double): String = String.format(Locale.ROOT, "%.6f", value)
    }
}
