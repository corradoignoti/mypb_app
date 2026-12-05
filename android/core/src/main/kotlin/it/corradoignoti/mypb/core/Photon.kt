package it.corradoignoti.mypb.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException

/** An address suggestion: what the list shows and where the search goes. */
data class PlaceSuggestion(
    /** "Via Roma 1", "Colosseo". */
    val title: String,
    /** "Santa Cristina Gela, Palermo", "Piazza del Colosseo, Roma"; may be empty. */
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
) {
    /** Name of the search origin once chosen: "Via Roma 1, Santa Cristina Gela". */
    val originTitle: String
        get() = listOf(title, subtitle.substringBefore(", ")).filter { it.isNotEmpty() }.distinct().joinToString(", ")
}

/**
 * Address autocomplete with Photon (komoot's public instance, OpenStreetMap
 * data). Not Nominatim: its usage policy forbids autocomplete. Results are
 * limited to Italy's bounding box and biased towards [search]'s `near`,
 * rounded to 0.1° (about 10 km). Photon receives the typed text and that
 * rounded position: the privacy policy says so.
 */
class PhotonClient(
    val baseUrl: HttpUrl = PUBLIC_INSTANCE,
    private val transport: Transport = MyPBClient.okHttpTransport(MyPBClient.defaultHttpClient),
) {
    /** Up to [limit] suggestions for [query] (empty under 3 characters). Throws [MyPBException]. */
    suspend fun search(query: String, near: Coordinate? = null, limit: Int = 6): List<PlaceSuggestion> {
        val text = query.trim()
        if (text.length < 3) return emptyList()
        val response = try {
            transport.execute(request(text, near, limit))
        } catch (e: IOException) {
            throw MyPBException.Transport(e)
        }
        if (response.status !in 200..299) throw MyPBException.Server(response.status)
        return try {
            parse(response.body)
        } catch (e: Exception) {
            throw MyPBException.Decoding(e.toString())
        }
    }

    internal fun request(text: String, near: Coordinate?, limit: Int): Request {
        val url = baseUrl.newBuilder()
            .addPathSegment("api")
            .addQueryParameter("q", text)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("bbox", ITALY_BBOX)
            .apply {
                // enough to rank nearby results first without telling Photon where the user is
                near?.let {
                    addQueryParameter("lat", coarse(it.latitude))
                    addQueryParameter("lon", coarse(it.longitude))
                }
            }
            .build()
        // Photon's fair use asks clients to identify themselves
        return Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
    }

    companion object {
        val PUBLIC_INSTANCE: HttpUrl = "https://photon.komoot.io".toHttpUrl()

        /** Roughly mainland Italy plus the islands: minLon,minLat,maxLon,maxLat. */
        const val ITALY_BBOX = "6.6,35.4,18.6,47.1"

        const val USER_AGENT = "MyPB-Android (+https://github.com/corradoignoti/mypb)"

        /** 0.1° (~10 km), locale-independent. */
        internal fun coarse(value: Double): String = String.format(java.util.Locale.ROOT, "%.1f", value)

        internal fun parse(body: String): List<PlaceSuggestion> {
            val features = (Json.parseToJsonElement(body) as JsonObject)["features"] as? JsonArray
                ?: throw ParseException("features missing")
            return features.mapNotNull { feature ->
                val f = feature as? JsonObject ?: return@mapNotNull null
                val coordinates = (f["geometry"] as? JsonObject)?.get("coordinates") as? JsonArray
                val lon = (coordinates?.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val lat = (coordinates.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val p = f["properties"] as? JsonObject ?: return@mapNotNull null
                suggestion(p, lat, lon)
            }.distinctBy { it.title to it.subtitle } // OSM often has the same place as node and way
        }

        private fun suggestion(p: JsonObject, lat: Double, lon: Double): PlaceSuggestion? {
            val name = p.string("name")
            val street = listOfNotNull(p.string("street"), p.string("housenumber")).joinToString(" ").ifEmpty { null }
            val city = p.string("city")
            val county = p.string("county")
            val title = name ?: street ?: city ?: county ?: p.string("state") ?: return null
            val subtitle = listOfNotNull(
                street.takeIf { name != null },
                city,
                county?.takeIf { city == null || !it.contains(city) },
            ).filter { it != title }.distinct().joinToString(", ")
            return PlaceSuggestion(title, subtitle, lat, lon)
        }
    }
}
