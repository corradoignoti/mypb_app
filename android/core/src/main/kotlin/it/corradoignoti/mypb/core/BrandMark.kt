package it.corradoignoti.mypb.core

/**
 * What the app draws next to a station's brand (bandiera), as in the web
 * frontend: the brand logo named by the API's `bandieraLogo`, or a circle
 * with the brand's initial, coloured by a hash of the name.
 *
 * The logos are SVG files served at `/v1/logos/<file>`; the app bundles
 * them as vector drawables and looks them up by name. A logo the backend
 * adds later shows the initial until the app ships it too.
 */
object BrandMark {
    /**
     * Logo name for a `bandieraLogo` value: "eni.svg" -> "eni". Null for
     * null/empty values or anything that isn't a plain file name.
     */
    fun logoName(file: String?): String? {
        val f = file?.trim().orEmpty()
        if (f.isEmpty() || f.contains('/')) return null
        val dot = f.lastIndexOf('.')
        val name = (if (dot > 0) f.substring(0, dot) else f).lowercase()
        return name.ifEmpty { null }
    }

    /** Uppercased first character of the brand, "?" when there is none. */
    fun initial(brand: String?): String {
        val name = brand?.trim().orEmpty()
        if (name.isEmpty()) return "?"
        return String(Character.toChars(name.codePointAt(0))).uppercase()
    }

    /**
     * Hue in degrees (0 until 360) for the initial's circle. Same hash as the
     * web frontend's `brandHue` (over the lowercased, trimmed name), so a
     * brand gets the same colour everywhere.
     */
    fun hue(brand: String?): Int {
        val name = brand?.trim().orEmpty().lowercase()
        var h = 0u
        name.codePoints().forEach { h = h * 31u + it.toUInt() }
        return (h % 360u).toInt()
    }
}
