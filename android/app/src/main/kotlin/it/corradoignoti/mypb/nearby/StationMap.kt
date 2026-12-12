package it.corradoignoti.mypb.nearby

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.BrandMark
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.NearbySearchResult
import it.corradoignoti.mypb.core.SortMode
import it.corradoignoti.mypb.core.Station
import it.corradoignoti.mypb.shared.BrandLogos
import it.corradoignoti.mypb.ui.Cheapest
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** OpenFreeMap styles (OpenStreetMap data, no API key; attribution shown by the map). */
internal const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/liberty"
internal const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

/**
 * The search on a MapLibre map: the radius circle, the search center (the
 * user's dot, or a pin for a searched place) and one pin per station with its
 * rank and brand, the cheapest (nearest for Elettrico) in green. Tapping a pin selects it.
 *
 * [contentPadding] is the part covered by the floating controls: the camera
 * frames the search circle inside the rest.
 */
@Composable
fun StationMap(
    result: NearbySearchResult,
    centeredOnUser: Boolean,
    selection: String?,
    onSelect: (String?) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val dark = isSystemInDarkTheme()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    val onSurface = MaterialTheme.colorScheme.onSurface.toArgb()
    val currentOnSelect by rememberUpdatedState(onSelect)

    val mapView = remember { MapView(context).apply { onCreate(null) } }
    var loaded by remember { mutableStateOf<Pair<MapLibreMap, Style>?>(null) }

    MapLifecycle(mapView)

    val padding = with(density) {
        val ld = LayoutDirection.Ltr
        intArrayOf(
            contentPadding.calculateLeftPadding(ld).roundToPx(),
            contentPadding.calculateTopPadding().roundToPx(),
            contentPadding.calculateRightPadding(ld).roundToPx(),
            contentPadding.calculateBottomPadding().roundToPx(),
        )
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            map.uiSettings.apply {
                isLogoEnabled = false
                isTiltGesturesEnabled = false
                attributionGravity = Gravity.TOP or Gravity.END
                compassGravity = Gravity.TOP or Gravity.START
            }
            map.addOnMapClickListener { point ->
                val screen = map.projection.toScreenLocation(point)
                val hit = map.queryRenderedFeatures(screen, STATIONS_LAYER).firstOrNull()
                currentOnSelect(hit?.getStringProperty("id"))
                true
            }
            map.setStyle(Style.Builder().fromUri(if (dark) DARK_STYLE else LIGHT_STYLE)) { style ->
                useItalianNames(style)
                placePin(context, accent)?.let { style.addImage(PLACE_PIN, it) }
                addLayers(style, accent, onSurface, surface)
                loaded = map to style
            }
        }
    }

    // controls cover the top: keep the map's own buttons below them
    LaunchedEffect(loaded, padding[1]) {
        val (map, _) = loaded ?: return@LaunchedEffect
        val margin = with(density) { 8.dp.roundToPx() }
        map.uiSettings.setAttributionMargins(0, padding[1] + margin, margin, 0)
        map.uiSettings.setCompassMargins(margin, padding[1] + margin, 0, 0)
    }

    // new results: pin images, circle, center, and frame the whole circle
    LaunchedEffect(loaded, result) {
        val (map, style) = loaded ?: return@LaunchedEffect
        val renderer = PinRenderer(context, density.density, accent, Cheapest.color.toArgb(), surface)
        val highlightedId = result.highlighted?.item?.id
        style.addImages(
            HashMap(
                result.results.withIndex().associate { (index, item) ->
                    "pin-${item.id}" to renderer.render(item.station, index + 1, item.id == highlightedId)
                },
            ),
        )
        // the search center: the user's dot, or a pin on the searched place
        val center = Feature.fromGeometry(Point.fromLngLat(result.center.longitude, result.center.latitude)).apply {
            addStringProperty("kind", if (centeredOnUser) "user" else "place")
        }
        style.getSourceAs<GeoJsonSource>(RADIUS_SOURCE)
            ?.setGeoJson(circle(result.center.latitude, result.center.longitude, result.radiusKm))
        style.getSourceAs<GeoJsonSource>(CENTER_SOURCE)?.setGeoJson(FeatureCollection.fromFeature(center))
    }

    // frame the whole circle inside the part the controls leave free; only
    // once the view has its real size, or the bounds fit the wrong rectangle
    var framed by remember { mutableStateOf<NearbySearchResult?>(null) }
    LaunchedEffect(loaded, result, padding[1], padding[3]) {
        val (map, _) = loaded ?: return@LaunchedEffect
        mapView.awaitLayout()
        val bounds = LatLngBounds.fromLatLngs(
            listOf(0.0, 90.0, 180.0, 270.0).map { offset(result.center.latitude, result.center.longitude, result.radiusKm * 1.02, it) },
        )
        val update = CameraUpdateFactory.newLatLngBounds(bounds, padding[0], padding[1], padding[2], padding[3])
        if (framed == null) map.moveCamera(update) else map.animateCamera(update, 450)
        framed = result
    }

    // pins: selection makes one bigger and brings it on top
    LaunchedEffect(loaded, result, selection) {
        val (_, style) = loaded ?: return@LaunchedEffect
        val highlightedId = result.highlighted?.item?.id
        val features = result.results.mapIndexedNotNull { index, item ->
            val c = item.station.coordinate ?: return@mapIndexedNotNull null
            Feature.fromGeometry(Point.fromLngLat(c.longitude, c.latitude)).apply {
                addStringProperty("id", item.id)
                addStringProperty("icon", "pin-${item.id}")
                addStringProperty(
                    "label",
                    when {
                        result.sort == SortMode.PRICE && item.price != null -> MyPBFormat.price(item.price)
                        result.sort == SortMode.DISTANCE && item.maxPowerKw != null -> MyPBFormat.power(item.maxPowerKw)
                        else -> item.station.brand.orEmpty()
                    },
                )
                addNumberProperty("scale", if (item.id == selection) 1.25 else 1.0)
                addNumberProperty(
                    "z",
                    when (item.id) {
                        selection -> 1000
                        highlightedId -> 999
                        else -> 500 - index // nearer ranks on top
                    },
                )
            }
        }
        style.getSourceAs<GeoJsonSource>(STATIONS_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

/** Forwards the screen's lifecycle to the MapView, and destroys it with the composable. */
@Composable
internal fun MapLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }
}

private const val RADIUS_SOURCE = "radius"
private const val CENTER_SOURCE = "center"
private const val STATIONS_SOURCE = "stations"
private const val STATIONS_LAYER = "stations"

/** OpenFreeMap labels places in English ("Rome"); the UI is Italian, so prefer `name:it`, then the local name. */
internal fun useItalianNames(style: Style) {
    style.layers.filterIsInstance<SymbolLayer>().forEach { layer ->
        val field = layer.textField.expression?.toString() ?: return@forEach
        if ("name" in field) {
            layer.setProperties(
                PropertyFactory.textField(
                    Expression.coalesce(Expression.get("name:it"), Expression.get("name")),
                ),
            )
        }
    }
}

private fun addLayers(style: Style, accent: Int, text: Int, halo: Int) {
    style.addSource(GeoJsonSource(RADIUS_SOURCE))
    style.addSource(GeoJsonSource(CENTER_SOURCE))
    style.addSource(GeoJsonSource(STATIONS_SOURCE))
    style.addLayer(
        FillLayer("radius-fill", RADIUS_SOURCE)
            .withProperties(PropertyFactory.fillColor(accent), PropertyFactory.fillOpacity(0.06f)),
    )
    style.addLayer(
        LineLayer("radius-line", RADIUS_SOURCE).withProperties(
            PropertyFactory.lineColor(accent),
            PropertyFactory.lineOpacity(0.35f),
            PropertyFactory.lineWidth(1f),
        ),
    )
    style.addLayer(
        SymbolLayer("center-place", CENTER_SOURCE).withProperties(
            PropertyFactory.iconImage(PLACE_PIN),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ).withFilter(Expression.eq(Expression.get("kind"), "place")),
    )
    style.addLayer(
        CircleLayer("center", CENTER_SOURCE).withFilter(Expression.eq(Expression.get("kind"), "user")).withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor(accent),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeWidth(2.5f),
        ),
    )
    style.addLayer(
        SymbolLayer(STATIONS_LAYER, STATIONS_SOURCE).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconSize(Expression.get("scale")),
            PropertyFactory.symbolSortKey(Expression.get("z")),
            // price, power (Elettrico) or brand under the pin; hidden where labels collide
            PropertyFactory.textField(Expression.get("label")),
            PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
            PropertyFactory.textSize(12f),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
            PropertyFactory.textOffset(arrayOf(0f, 0.2f)),
            PropertyFactory.textColor(text),
            PropertyFactory.textHaloColor(halo),
            PropertyFactory.textHaloWidth(1.5f),
            PropertyFactory.textOptional(true),
        ),
    )
}

private const val PLACE_PIN = "place-pin"

/** The searched place: Material's location pin in the accent colour, 40dp. */
private fun placePin(context: Context, color: Int): Bitmap? {
    val drawable = ContextCompat.getDrawable(context, R.drawable.ic_location_on)?.mutate() ?: return null
    val size = (40 * context.resources.displayMetrics.density).toInt()
    drawable.setTint(color)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(Canvas(bitmap))
    return bitmap
}

/** Suspends until the view has been laid out with a non-zero size. */
private suspend fun View.awaitLayout() {
    if (isLaidOut && width > 0 && height > 0) return
    suspendCancellableCoroutine { continuation ->
        doOnLayout { if (continuation.isActive) continuation.resume(Unit) }
    }
}

private const val KM_PER_DEGREE = 111.32

/** The point `km` away from a center, towards `bearing` degrees (good enough at these distances). */
private fun offset(lat: Double, lon: Double, km: Double, bearing: Double): LatLng {
    val rad = bearing * PI / 180
    return LatLng(
        lat + km * cos(rad) / KM_PER_DEGREE,
        lon + km * sin(rad) / (KM_PER_DEGREE * cos(lat * PI / 180)),
    )
}

private fun circle(lat: Double, lon: Double, km: Double): Feature {
    val ring = (0..64).map { i ->
        val p = offset(lat, lon, km, i * 360.0 / 64)
        Point.fromLngLat(p.longitude, p.latitude)
    }
    return Feature.fromGeometry(Polygon.fromLngLats(listOf(ring)))
}

/**
 * Draws a station pin (iOS `StationPin`): its brand logo (or initial) in a
 * bubble pointing at the station, with the rank as a badge on the top left.
 * The bitmap is symmetric around the tip, which is its bottom centre.
 */
private class PinRenderer(
    private val context: Context,
    private val density: Float,
    private val accent: Int,
    private val cheapest: Int,
    private val surface: Int,
) {
    private fun px(dp: Float) = dp * density

    fun render(station: Station, rank: Int, isCheapest: Boolean): Bitmap {
        val color = if (isCheapest) cheapest else accent
        val logoH = px(22f)
        val pad = px(5f)
        val logoRes = BrandLogos.forFile(station.logoFile)
        val contentW = if (logoRes != null) {
            minOf(px(52f), (logoH - px(4f)) * BrandLogos.aspectRatio(context, logoRes) + px(6f))
        } else {
            logoH
        }
        val bubbleW = contentW + 2 * pad
        val bubbleH = logoH + 2 * pad
        val margin = px(10f) // room for the badge and the shadow
        val triW = px(10f)
        val triH = px(6f)
        val width = bubbleW + 2 * margin
        val height = margin + bubbleH + triH

        val bitmap = Bitmap.createBitmap(width.toInt() + 1, height.toInt() + 1, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bubble = RectF(margin, margin, margin + bubbleW, margin + bubbleH)
        val corner = px(11f)

        // bubble with shadow, then its border
        paint.color = surface
        paint.setShadowLayer(px(3f), 0f, px(1.5f), 0x40000000)
        canvas.drawRoundRect(bubble, corner, corner, paint)
        paint.clearShadowLayer()

        // tip
        val cx = width / 2
        paint.color = color
        canvas.drawPath(
            Path().apply {
                moveTo(cx - triW / 2, bubble.bottom - px(1f))
                lineTo(cx + triW / 2, bubble.bottom - px(1f))
                lineTo(cx, bubble.bottom + triH)
                close()
            },
            paint,
        )

        val border = px(if (isCheapest) 2.5f else 1.5f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = border
        canvas.drawRoundRect(RectF(bubble).apply { inset(border / 2, border / 2) }, corner, corner, paint)
        paint.style = Paint.Style.FILL

        // logo on white, or the initial in a coloured circle
        val content = RectF(bubble.left + pad, bubble.top + pad, bubble.left + pad + contentW, bubble.top + pad + logoH)
        if (logoRes != null) {
            paint.color = android.graphics.Color.WHITE
            canvas.drawRoundRect(content, px(4f), px(4f), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = px(1f)
            paint.color = 0x14000000
            canvas.drawRoundRect(content, px(4f), px(4f), paint)
            paint.style = Paint.Style.FILL
            ContextCompat.getDrawable(context, logoRes)?.let { d ->
                val box = RectF(content.left + px(3f), content.top + px(2f), content.right - px(3f), content.bottom - px(2f))
                val ratio = BrandLogos.aspectRatio(context, logoRes)
                val w = minOf(box.width(), box.height() * ratio)
                val h = w / ratio
                val left = box.centerX() - w / 2
                val top = box.centerY() - h / 2
                d.setBounds(left.toInt(), top.toInt(), (left + w).toInt(), (top + h).toInt())
                d.draw(canvas)
            }
        } else {
            paint.color = BrandLogos.initialColor(station.brand)
            canvas.drawCircle(content.centerX(), content.centerY(), logoH / 2, paint)
            paint.color = android.graphics.Color.WHITE
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = logoH * 0.55f
            paint.textAlign = Paint.Align.CENTER
            val initial = BrandMark.initial(station.brand)
            canvas.drawText(initial, content.centerX(), content.centerY() - (paint.descent() + paint.ascent()) / 2, paint)
        }

        // rank badge
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = px(11f)
        paint.textAlign = Paint.Align.CENTER
        val label = rank.toString()
        val badgeH = px(18f)
        val badgeW = maxOf(badgeH, paint.measureText(label) + px(8f))
        val badge = RectF(bubble.left - px(7f), bubble.top - px(7f), bubble.left - px(7f) + badgeW, bubble.top - px(7f) + badgeH)
        paint.color = color
        canvas.drawRoundRect(badge, badgeH / 2, badgeH / 2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = px(1.5f)
        paint.color = surface
        canvas.drawRoundRect(badge, badgeH / 2, badgeH / 2, paint)
        paint.style = Paint.Style.FILL
        paint.color = android.graphics.Color.WHITE
        canvas.drawText(label, badge.centerX(), badge.centerY() - (paint.descent() + paint.ascent()) / 2, paint)

        return bitmap
    }
}
