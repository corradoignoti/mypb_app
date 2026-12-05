package it.corradoignoti.mypb.core

import java.net.URLEncoder

/** "Portami qui": driving-directions links. */
object Directions {
    private fun coord(v: Double) = NearbySearch.coordinateString(v)

    /** Same link as the web app's popups; opens Google Maps or the browser. */
    fun googleMaps(latitude: Double, longitude: Double): String =
        "https://www.google.com/maps/dir/?api=1&destination=${coord(latitude)},${coord(longitude)}&travelmode=driving"

    /**
     * `geo:` URI understood by any Android maps or navigation app (Google
     * Maps, OsmAnd, Organic Maps, Waze...): a pin on the station, labelled.
     */
    fun geoUri(latitude: Double, longitude: Double, label: String? = null): String {
        val point = "${coord(latitude)},${coord(longitude)}"
        val name = label?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "(" + URLEncoder.encode(it, "UTF-8").replace("+", "%20") + ")" }.orEmpty()
        return "geo:$point?q=$point$name"
    }
}
