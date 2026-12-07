package it.corradoignoti.mypb.core

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Number formatting matching the web app: Italian decimals, up to 3 digits
 * (`1,959`, `0,933`), "-" for missing values.
 */
object MyPBFormat {
    private val italian: Locale = Locale.ITALY

    private fun decimal(minFraction: Int, maxFraction: Int) =
        DecimalFormat("#,##0", DecimalFormatSymbols(italian)).apply {
            minimumFractionDigits = minFraction
            maximumFractionDigits = maxFraction
        }

    fun number(value: Double?, maxFractionDigits: Int = 3): String =
        value?.let { decimal(0, maxFractionDigits).format(it) } ?: "-"

    /** "1,898 €"-style price; always 3 decimals, as fuel prices are quoted. */
    fun price(value: Double?): String =
        value?.let { decimal(3, 3).format(it) + " €" } ?: "-"

    /** "0,93 km" / "12,5 km". */
    fun distance(km: Double): String =
        number(km, maxFractionDigits = if (km < 10) 2 else 1) + " km"

    /**
     * MIMIT registry strings are mostly ALL CAPS ("VIA ROMA 1", "SANT'ANGELO").
     * Those become "Via Roma 1" / "Sant'Angelo"; mixed-case strings (brands
     * like "Api-Ip") are returned untouched.
     */
    fun displayCase(text: String): String {
        if (text != text.uppercase(italian)) return text
        val result = StringBuilder()
        var capitalizeNext = true
        for (ch in text.lowercase(italian)) {
            result.append(if (capitalizeNext) ch.toString().uppercase(italian) else ch.toString())
            capitalizeNext = !ch.isLetter()
        }
        return result.toString()
    }

    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT)

    /** "16/11/2026 07:22", shown in Italian time like the source data. */
    fun dateTime(instant: Instant): String = dateTimeFormatter.format(instant.atZone(MyPBDate.rome))
}

/** Date parsing for the formats the API emits. Italian local times are interpreted in Europe/Rome. */
object MyPBDate {
    val rome: ZoneId = ZoneId.of("Europe/Rome")

    private fun formatter(pattern: String) =
        DateTimeFormatter.ofPattern(pattern, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

    private val italianDateTime = formatter("dd/MM/uuuu HH:mm:ss")
    private val isoDay = formatter("uuuu-MM-dd")
    private val italianDay = formatter("dd/MM/uuuu")

    /** "19/11/2026 08:01:17" */
    fun parseItalianDateTime(text: String): Instant? = runCatching {
        LocalDateTime.parse(text.trim(), italianDateTime).atZone(rome).toInstant()
    }.getOrNull()

    /** "2026-11-19" or "19/11/2026" (the MIMIT banner format has varied). */
    fun parseDay(text: String): LocalDate? {
        val t = text.trim()
        return runCatching { LocalDate.parse(t, isoDay) }.getOrNull()
            ?: runCatching { LocalDate.parse(t, italianDay) }.getOrNull()
    }

    /** "2026-11-21T07:55:02+00:00" */
    fun parseIso8601(text: String): Instant? = runCatching { OffsetDateTime.parse(text.trim()).toInstant() }.getOrNull()
}
