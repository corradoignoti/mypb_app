package it.corradoignoti.mypb.shared

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.BrandMark
import it.corradoignoti.mypb.core.Directions
import it.corradoignoti.mypb.core.MyPBClient
import it.corradoignoti.mypb.core.MyPBDate
import it.corradoignoti.mypb.core.Fuel
import it.corradoignoti.mypb.core.Highlight
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.NearbySearchResult
import it.corradoignoti.mypb.core.NearbyStation
import it.corradoignoti.mypb.core.SortMode
import it.corradoignoti.mypb.core.PriceStatus
import it.corradoignoti.mypb.core.Station
import it.corradoignoti.mypb.ui.Cheapest
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The API client, provided at the root (iOS `@Environment(\.mypbClient)`). */
val LocalMyPBClient = staticCompositionLocalOf { MyPBClient() }

/**
 * Name for lists: the brand, except for unbranded ("Pompe Bianche")
 * stations, where every row would read the same: those show the name.
 */
val Station.listTitle: String
    get() = brand?.takeIf { it.isNotEmpty() && !it.equals("Pompe Bianche", ignoreCase = true) } ?: displayName

/**
 * Bundled brand logos, keyed by `bandieraLogo` without ".svg": copies of the
 * backend's `mypb-api/logos/<name>.svg` (vector drawables; IP's SVG only wraps a
 * PNG, so it's that PNG). Add one when the backend adds a logo to
 * BRAND_LOGOS; until then the brand shows its initial. Trademarks of their
 * owners, used unmodified from Wikimedia Commons (credited in Informazioni).
 */
object BrandLogos {
    private val logos = mapOf(
        "eni" to R.drawable.brand_logo_eni,
        "esso" to R.drawable.brand_logo_esso,
        "ip" to R.drawable.brand_logo_ip,
        "lukoil" to R.drawable.brand_logo_lukoil,
        "q8" to R.drawable.brand_logo_q8,
        "repsol" to R.drawable.brand_logo_repsol,
        "tamoil" to R.drawable.brand_logo_tamoil,
    )

    @DrawableRes
    fun forFile(file: String?): Int? = BrandMark.logoName(file)?.let(logos::get)

    /** Width/height of a logo, for sizing its white box. */
    fun aspectRatio(context: Context, @DrawableRes res: Int): Float {
        val d = ContextCompat.getDrawable(context, res) ?: return 1f
        return if (d.intrinsicHeight > 0) d.intrinsicWidth.toFloat() / d.intrinsicHeight else 1f
    }

    /** Web: hsl(hue 55% 42%). */
    fun initialColor(brand: String?): Int =
        android.graphics.Color.HSVToColor(floatArrayOf(BrandMark.hue(brand).toFloat(), 0.71f, 0.65f))
}

/**
 * A station's brand mark, as in the web frontend: the bundled logo for its
 * `bandieraLogo` on a white box (legible in dark mode too), or a circle with
 * the brand's initial. Decorative: callers show the brand name next to it.
 */
@Composable
fun BrandLogo(station: Station, height: Dp = 22.dp, maxWidth: Dp = 52.dp, modifier: Modifier = Modifier) {
    val res = BrandLogos.forFile(station.logoFile)
    if (res != null) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val ratio = remember(res) { BrandLogos.aspectRatio(context, res) }
        val width = minOf(maxWidth, (height - 4.dp) * ratio + 6.dp)
        Image(
            painter = painterResource(res),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(width, height)
                .background(Color.White, RoundedCornerShape(4.dp))
                .border(1.dp, Color.Black.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp, vertical = 2.dp),
        )
    } else {
        Box(
            modifier.size(height).background(Color(BrandLogos.initialColor(station.brand)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                BrandMark.initial(station.brand),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (height.value * 0.55f).sp,
            )
        }
    }
}

/** [BrandLogo] in a fixed-width slot, so names next to it line up. */
@Composable
fun BrandLogoSlot(station: Station, width: Dp = 52.dp, height: Dp = 22.dp) {
    Box(Modifier.width(width), contentAlignment = Alignment.CenterStart) {
        BrandLogo(station, height = height, maxWidth = width)
    }
}

/** Numbered circle matching the map pins, like the web app's "#" column. */
@Composable
fun RankBadge(rank: Int, color: Color = MaterialTheme.colorScheme.primary) {
    Box(
        Modifier
            .defaultMinSize(26.dp, 26.dp)
            .background(color, CircleShape)
            .padding(horizontal = 4.dp)
            .semantics { contentDescription = "Numero $rank" },
        contentAlignment = Alignment.Center,
    ) {
        Text("$rank", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

/** Results are charging stations: they show their power, not a price. */
val NearbySearchResult.showsPower: Boolean get() = sort == SortMode.DISTANCE

/** Icon of a fuel in the picker: the pump, or the charging station for Elettrico. */
@get:DrawableRes
val Fuel.icon: Int get() = if (isElectric) R.drawable.ic_ev_station else R.drawable.ic_local_gas_station

val Highlight.title: String
    get() = when (this) {
        Highlight.CHEAPEST -> "Il più economico in zona"
        Highlight.NEAREST -> "Il più vicino"
    }

@get:DrawableRes
val Highlight.icon: Int
    get() = when (this) {
        Highlight.CHEAPEST -> R.drawable.ic_sell
        Highlight.NEAREST -> R.drawable.ic_near_me
    }

/** Charging stations (`showsPower`) show "fino a 22 kW" where fuel stations show the price. */
@Composable
fun StationRow(
    rank: Int,
    item: NearbyStation,
    showsPrice: Boolean,
    modifier: Modifier = Modifier,
    showsPower: Boolean = false,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RankBadge(rank)
        BrandLogoSlot(item.station, width = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                item.station.listTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.station.displayAddress?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (showsPrice) {
                if (item.price != null) {
                    Text(MyPBFormat.price(item.price), style = MaterialTheme.typography.titleMedium)
                } else {
                    Text("n.d.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (showsPower) {
                MyPBFormat.maxPower(item.maxPowerKw)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                MyPBFormat.distance(item.distanceKm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * "Il più economico in zona" (or "Il più vicino" for Elettrico): the
 * highlighted result, on top of the list and floating over the map. The
 * caller adds the container and the action.
 */
@Composable
fun HighlightedStationCard(kind: Highlight, rank: Int, item: NearbyStation, modifier: Modifier = Modifier) {
    val details = listOfNotNull("N. $rank", MyPBFormat.distance(item.distanceKm), item.station.displayAddress)
        .joinToString(" · ")
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(painterResource(kind.icon), null, Modifier.size(16.dp), tint = Cheapest.color)
                Text(
                    kind.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Cheapest.color,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandLogo(item.station, height = 20.dp, maxWidth = 44.dp)
                Text(
                    item.station.listTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                details,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        val price = item.price
        val power = item.maxPowerKw
        if (price != null) {
            Text(MyPBFormat.price(price), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        } else if (power != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text("fino a", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(MyPBFormat.power(power), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * "Portami qui": a `geo:` link, which Android hands to the user's maps or
 * navigation app (or asks which one); the Google Maps web link when no app
 * handles it.
 */
fun openDirections(context: Context, station: Station) {
    val c = station.coordinate ?: return
    val geo = Intent(Intent.ACTION_VIEW, Directions.geoUri(c.latitude, c.longitude, station.displayName).toUri())
    try {
        context.startActivity(geo)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Directions.googleMaps(c.latitude, c.longitude).toUri()))
        } catch (_: ActivityNotFoundException) {
            // no maps app and no browser: nothing sensible to do
        }
    }
}

/** Which update dates [PriceStatusFooter] shows. */
enum class StatusSource { FUELS, CHARGING, ALL }

/** "Prezzi aggiornati al …" line, like the web app footer; "Colonnine aggiornate al …" for charging stations. */
@Composable
fun PriceStatusFooter(modifier: Modifier = Modifier, source: StatusSource = StatusSource.FUELS) {
    val client = LocalMyPBClient.current
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(client, source) {
        text = try {
            val status = client.priceStatus()
            when (source) {
                StatusSource.FUELS -> describePriceStatus(status)
                StatusSource.CHARGING -> describeChargingStatus(status)
                StatusSource.ALL -> describePriceStatus(status) + "\n" + describeChargingStatus(status)
            }
        } catch (_: Exception) {
            if (source == StatusSource.CHARGING) "Stato aggiornamento colonnine non disponibile"
            else "Stato aggiornamento prezzi non disponibile"
        }
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val t = text
        if (t == null) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(
                t,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val dayFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALY)

/** "Colonnine aggiornate al 12 dic 2026" and the source; only the source when the backend has no charging date. */
fun describeChargingStatus(status: PriceStatus): String {
    val source = "Dati colonnine: GSE, Piattaforma Unica Nazionale"
    val updated = status.chargingUpdatedAt ?: return source
    return "Colonnine aggiornate al ${dayFormatter.format(updated.atZone(MyPBDate.rome))}\n$source"
}

fun describePriceStatus(status: PriceStatus): String {
    val parts = buildList {
        val day = status.extractionDate
        when {
            day != null -> add("Prezzi aggiornati al ${dayFormatter.format(day)}")
            status.extractionDateText != null -> add("Prezzi aggiornati al ${status.extractionDateText}")
        }
        status.lastCommunicationText?.let { add("ultima comunicazione $it") }
    }
    return if (parts.isEmpty()) "Dati: MIMIT" else parts.joinToString(" · ") + "\nDati: MIMIT"
}

/** Centered icon, title, text and actions for empty and error states (iOS ContentUnavailableView). */
@Composable
fun MessageView(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Column(
        modifier.padding(32.dp).widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            actions()
        }
    }
}

/** Hides decorative children from accessibility and sets one description. */
fun Modifier.describedAs(description: String) = clearAndSetSemantics { contentDescription = description }
