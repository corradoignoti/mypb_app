package it.corradoignoti.mypb.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The user-tunable part of a nearby search (everything but the position).
 * Defaults are the web app's: Benzina, 2 km, cheapest first, any service type.
 */
@Serializable
data class SearchFilters(
    val fuel: Fuel = Fuel.BENZINA,
    val radiusKm: Double = 2.0,
    val sort: SortMode = SortMode.PRICE,
    val order: SortOrder = SortOrder.ASCENDING,
    val service: ServiceType? = null,
    /** Charging power filter, used instead of [service] with Elettrico. */
    val power: ChargingPower? = null,
) {
    fun search(latitude: Double, longitude: Double) = NearbySearch(
        latitude = latitude, longitude = longitude, radiusKm = radiusKm,
        sort = sort, order = order, fuel = fuel, service = service,
        power = power, limit = RESULT_LIMIT,
    )

    /**
     * These filters with another fuel. Moving between fuels and Elettrico
     * clears the self/servito and power filters, which only apply to one side.
     */
    fun withFuel(newFuel: Fuel): SearchFilters =
        if (newFuel.isElectric != fuel.isElectric) copy(fuel = newFuel, service = null, power = null)
        else copy(fuel = newFuel)

    companion object {
        /** Radius choices offered in the UI (the backend has no cap, so stay reasonable). */
        val radiusChoices: List<Double> = listOf(1.0, 2.0, 5.0, 10.0, 20.0)

        /** Max results per search: a 20 km radius in a city returns hundreds of stations. */
        const val RESULT_LIMIT = 50
    }
}

/**
 * The search defaults the user saves in Impostazioni: every launch starts
 * from these, and "Ripristina predefiniti" goes back to them. Changes made
 * on the search screen itself last until the app quits; only these are stored.
 */
@Serializable
data class SearchPreferences(
    val fuel: Fuel = Fuel.BENZINA,
    val radiusKm: Double = 2.0,
) {
    /** Filters for a new search: these defaults, everything else as in the web app. */
    val filters: SearchFilters get() = SearchFilters(fuel = fuel, radiusKm = radiusKm)

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Stored preferences, or the defaults when there are none or they're unreadable (e.g. from a future version). */
        fun decode(text: String?): SearchPreferences =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: SearchPreferences()
    }
}
