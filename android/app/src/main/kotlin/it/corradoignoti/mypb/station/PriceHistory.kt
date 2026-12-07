package it.corradoignoti.mypb.station

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.HistoryPeriod
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.PriceHistory
import it.corradoignoti.mypb.core.PriceSeries
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// "Andamento prezzi" in the station detail (iOS `PriceHistorySection`): the
// daily price history of one fuel (`/gestore/<id>/storico`) as step lines for
// self and servito, the period's statistics and a day-by-day list.
//
// One fuel at a time: fuels sit far apart on a price scale (Benzina ~1.9,
// GPL ~0.7), and a shared axis would flatten the cent-level changes that
// matter. The chosen period lives only in the ViewModel (nothing is stored),
// so the Data safety answers don't change.

data class PriceHistoryState(
    val period: HistoryPeriod = HistoryPeriod.Year,
    val fuel: String? = null,
    val history: PriceHistory? = null,
    val error: String? = null,
    val isLoading: Boolean = true,
)

/**
 * Fixed per entity, never per position: self is slot 1 (blue), servito slot 2
 * (orange) of the validated categorical palette, with their own light and dark
 * steps (same values as the web app and iOS).
 */
@Composable
private fun seriesColor(series: PriceSeries): Color {
    val dark = isSystemInDarkTheme()
    return if (series.isSelfService) {
        if (dark) Color(0xFF338CED) else Color(0xFF257DE0)
    } else {
        if (dark) Color(0xFFE76624) else Color(0xFFF47230)
    }
}

private enum class PeriodChoice(val title: String) { Week("Settimana"), Month("Mese"), Year("Anno"), Custom("Intervallo") }

private val HistoryPeriod.choice: PeriodChoice
    get() = when (this) {
        HistoryPeriod.Week -> PeriodChoice.Week
        HistoryPeriod.Month -> PeriodChoice.Month
        HistoryPeriod.Year -> PeriodChoice.Year
        is HistoryPeriod.Custom -> PeriodChoice.Custom
    }

fun LazyListScope.priceHistoryItems(
    state: PriceHistoryState,
    onPeriod: (HistoryPeriod) -> Unit,
    onFuel: (String) -> Unit,
    onRetry: () -> Unit,
) {
    item(key = "history-header") { SectionHeader("Andamento prezzi") }
    item(key = "history-period") { PeriodSelector(state.period, onPeriod) }

    val history = state.history
    when {
        history != null && history.series.isNotEmpty() -> {
            val fuels = history.fuels
            val fuel = state.fuel?.takeIf { it in fuels } ?: fuels.first()
            val series = history.series(fuel)
            // a new period keeps the previous one on screen, dimmed, while it loads
            val dim = Modifier.alpha(if (state.isLoading) 0.45f else 1f)

            if (fuels.size > 1) item(key = "history-fuels") { FuelChips(fuels, fuel, onFuel) }
            if (series.any { it.stats.isPartial }) item(key = "history-partial") { PartialNote(series, dim) }
            item(key = "history-chart") {
                PriceHistoryChart(series, fuel, history.from, history.to, dim.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            items(series, key = { "history-stats-${it.serviceName}" }) { PriceStatsRow(it, fuel, dim) }
            dailyPricesItems(series, fuel)
            item(key = "history-source") {
                Text(
                    "Prezzi rilevati da MIMIT alle 8 di ogni giorno.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }

        history != null -> item(key = "history-empty") {
            Message(
                if (history.isPeriodWithoutData) {
                    "Per questo periodo i prezzi MIMIT non sono ancora disponibili: l'archivio storico viene pubblicato a fine trimestre."
                } else {
                    "Nessun prezzo registrato per questo impianto nel periodo scelto."
                },
            )
        }

        state.error != null -> item(key = "history-error") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_warning), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(state.error, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onRetry) { Text("Riprova") }
            }
        }

        else -> item(key = "history-loading") {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

// MARK: - Period

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodSelector(period: HistoryPeriod, onPeriod: (HistoryPeriod) -> Unit) {
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    // "Intervallo" shows as selected while its dates are being picked
    val selected = if (pickingDates) PeriodChoice.Custom else period.choice

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            PeriodChoice.entries.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = choice == selected,
                    onClick = {
                        when (choice) {
                            PeriodChoice.Week -> onPeriod(HistoryPeriod.Week)
                            PeriodChoice.Month -> onPeriod(HistoryPeriod.Month)
                            PeriodChoice.Year -> onPeriod(HistoryPeriod.Year)
                            PeriodChoice.Custom -> pickingDates = true
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, PeriodChoice.entries.size),
                    icon = {},
                    label = { Text(choice.title, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }
        if (period is HistoryPeriod.Custom) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Dal ${MyPBFormat.day(period.from)} al ${MyPBFormat.day(period.to)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { pickingDates = true }) { Text("Cambia") }
            }
        }
    }

    if (pickingDates) {
        CustomRangeDialog(
            initial = period as? HistoryPeriod.Custom,
            onDismiss = { pickingDates = false },
            onConfirm = { from, to ->
                pickingDates = false
                onPeriod(HistoryPeriod.Custom(from, to))
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRangeDialog(
    initial: HistoryPeriod.Custom?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val range = remember { HistoryPeriod.customRange() }
    // the picker works in UTC milliseconds at midnight
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun Long.day() = java.time.Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = (initial?.from ?: range.endInclusive.minusDays(30)).millis(),
        initialSelectedEndDateMillis = (initial?.to ?: range.endInclusive).millis(),
        yearRange = range.start.year..range.endInclusive.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.day() in range
            override fun isSelectableYear(year: Int) = year in range.start.year..range.endInclusive.year
        },
    )
    val from = state.selectedStartDateMillis?.day()
    val to = state.selectedEndDateMillis?.day()

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(from!!, to!!) }, enabled = from != null && to != null) { Text("Mostra") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    ) {
        DateRangePicker(
            state = state,
            title = { Text("Intervallo (ultimi 12 mesi)", Modifier.padding(start = 24.dp, top = 16.dp)) },
            showModeToggle = false,
            modifier = Modifier.height(480.dp),
        )
    }
}

// MARK: - Fuel, notes

@Composable
private fun FuelChips(fuels: List<String>, selected: String, onFuel: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fuels.forEach { fuel ->
            FilterChip(selected = fuel == selected, onClick = { onFuel(fuel) }, label = { Text(fuel) })
        }
    }
}

@Composable
private fun PartialNote(series: List<PriceSeries>, modifier: Modifier) {
    val days = series.maxOf { it.stats.daysWithData }
    val total = series.first().stats.totalDays
    val uncovered = series.any { it.hasUncoveredDays }
    Text(
        "Dati parziali: $days ${if (days == 1) "giorno" else "giorni"} su $total con un prezzo registrato. " +
            "Negli altri vale l'ultimo prezzo registrato (linea tratteggiata)" +
            if (uncovered) "; prima del primo prezzo registrato non ci sono dati." else ".",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

// MARK: - Chart

private val italianShortMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ITALY)

/**
 * Step lines (a price holds until the next change), dashed where the price
 * is carried from an earlier day; dots for lone days and the last price; tap or drag for the day's
 * prices. The x axis spans the whole period, whatever the data.
 */
@Composable
private fun PriceHistoryChart(
    series: List<PriceSeries>,
    fuel: String,
    from: LocalDate,
    to: LocalDate,
    modifier: Modifier = Modifier,
) {
    val colors = series.map { seriesColor(it) }
    val textMeasurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val unit = MyPBFormat.unit(fuel)
    var selected by remember(series, from, to) { mutableStateOf<Int?>(null) }

    val dayCount = (to.toEpochDay() - from.toEpochDay()).toInt() + 1
    val prices = series.flatMap { s -> s.points.mapNotNull { it.price } }
    val (yMin, yMax, step) = niceScale(prices.min(), prices.max())

    Column(modifier) {
        if (series.size > 1) {
            // legend with line keys; a single series needs none (its stats row names it)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                series.forEachIndexed { i, s ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.width(14.dp).height(2.dp).background(colors[i], RoundedCornerShape(1.dp)))
                        Text(s.serviceName, style = MaterialTheme.typography.labelMedium, color = muted)
                    }
                }
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .semantics { contentDescription = accessibilitySummary(series, fuel) }
                .pointerInput(series, from, to) {
                    detectTapGestures { offset ->
                        val day = nearestDay(offset.x, size.width - CHART_AXIS_WIDTH.toPx(), dayCount)
                        selected = if (selected == day) null else day
                    }
                }
                .pointerInput(series, from, to) {
                    detectHorizontalDragGestures { change, _ ->
                        selected = nearestDay(change.position.x, size.width - CHART_AXIS_WIDTH.toPx(), dayCount)
                    }
                },
        ) {
            val labelStyle = TextStyle(fontSize = 11.sp, color = muted)
            val axisWidth = CHART_AXIS_WIDTH.toPx()
            val bottom = size.height - 20.dp.toPx()
            val top = 24.dp.toPx() // room for the unit above the top gridline label
            val plotRight = size.width - axisWidth
            fun x(index: Int) = if (dayCount == 1) plotRight / 2 else index * plotRight / (dayCount - 1)
            fun y(price: Double) = (bottom - (price - yMin) / (yMax - yMin) * (bottom - top)).toFloat()
            fun index(day: LocalDate) = (day.toEpochDay() - from.toEpochDay()).toInt()

            // unit and y gridlines with their labels, on the right
            drawText(textMeasurer, unit, Offset(plotRight + 6.dp.toPx(), 0f), labelStyle)
            var tick = yMin
            while (tick <= yMax + step / 2) {
                val ty = y(tick)
                drawLine(grid, Offset(0f, ty), Offset(plotRight, ty), strokeWidth = 1.dp.toPx())
                val label = textMeasurer.measure(axisNumber(tick, step), labelStyle)
                drawText(label, topLeft = Offset(plotRight + 6.dp.toPx(), ty - label.size.height / 2))
                tick += step
            }

            // about four day labels under the plot
            val labelCount = minOf(4, dayCount)
            for (k in 0 until labelCount) {
                val i = if (labelCount == 1) 0 else (k * (dayCount - 1).toFloat() / (labelCount - 1)).roundToInt()
                val day = from.plusDays(i.toLong())
                val text = if (dayCount > 62) italianShortMonth.format(day) else MyPBFormat.shortDay(day)
                val label = textMeasurer.measure(text, labelStyle)
                val lx = (x(i) - label.size.width / 2).coerceIn(0f, plotRight - label.size.width)
                drawText(label, topLeft = Offset(lx, bottom + 4.dp.toPx()))
            }

            // selection crosshair, under the lines
            selected?.let { drawLine(muted.copy(alpha = 0.5f), Offset(x(it), top), Offset(x(it), bottom), 1.dp.toPx()) }

            // series: servito first, self last (on top): where both prices are
            // equal the lines coincide, and self is the price most drivers pay
            series.indices.reversed().forEach { si ->
                val s = series[si]
                val color = colors[si]
                for (segment in s.segments) {
                    if (segment.size == 1) dot(Offset(x(index(segment[0].day)), y(segment[0].price!!)), color, surface)
                }
                // recorded prices solid, carried ones dashed
                for (run in s.lineRuns) {
                    if (run.points.size < 2) continue
                    val path = Path()
                    run.points.forEachIndexed { k, p ->
                        val px = x(index(p.day))
                        val py = y(p.price!!)
                        if (k == 0) {
                            path.moveTo(px, py)
                        } else {
                            path.lineTo(px, y(run.points[k - 1].price!!)) // the previous price holds...
                            path.lineTo(px, py) // ...until this day's change
                        }
                    }
                    val stroke = if (run.isCarried) {
                        Stroke(
                            2.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                        )
                    } else {
                        Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    }
                    drawPath(path, color, style = stroke)
                }
                s.lastPriced?.let { dot(Offset(x(index(it.day)), y(it.price!!)), color, surface) }
            }

            // latest price above each end dot, unless the two would collide
            val ends = series.mapNotNull { s -> s.lastPriced?.let { Offset(x(index(it.day)), y(it.price!!)) to it.price!! } }
            if (ends.size < 2 || abs(ends[0].first.y - ends[1].first.y) > 18.dp.toPx()) {
                ends.forEach { (at, price) ->
                    val label = textMeasurer.measure(
                        MyPBFormat.priceValue(price),
                        TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ink),
                    )
                    val lx = (at.x - label.size.width / 2).coerceIn(0f, plotRight - label.size.width)
                    val ly = (at.y - label.size.height - 6.dp.toPx()).coerceAtLeast(0f)
                    drawText(label, topLeft = Offset(lx, ly))
                }
            }

            selected?.let { drawCallout(textMeasurer, it, x(it), plotRight, series, colors, from, fuel, ink, muted, surface, grid) }
        }
    }
}

/** Width of the y-axis labels, right of the plot. */
private val CHART_AXIS_WIDTH = 44.dp

/** Index of the day nearest to [px] in a plot [plotRight] px wide. */
private fun nearestDay(px: Float, plotRight: Float, dayCount: Int): Int {
    if (dayCount == 1) return 0
    return (px / plotRight * (dayCount - 1)).roundToInt().coerceIn(0, dayCount - 1)
}

/** 8dp dot with a 2dp ring in the surface color. */
private fun DrawScope.dot(center: Offset, color: Color, surface: Color) {
    drawCircle(surface, radius = 6.dp.toPx(), center = center)
    drawCircle(color, radius = 4.dp.toPx(), center = center)
}

/** Day and every series' price at the selected day; the value leads. */
private fun DrawScope.drawCallout(
    measurer: TextMeasurer,
    index: Int,
    atX: Float,
    plotRight: Float,
    series: List<PriceSeries>,
    colors: List<Color>,
    from: LocalDate,
    fuel: String,
    ink: Color,
    muted: Color,
    surface: Color,
    border: Color,
) {
    val day = from.plusDays(index.toLong())
    val title = measurer.measure(MyPBFormat.day(day), TextStyle(fontSize = 11.sp, color = muted))
    val rows = series.map { s ->
        val point = s.points.firstOrNull { it.day == day }
        val carried = point?.takeIf { it.isCarried }?.priceDay
        measurer.measure(
            (point?.price?.let { MyPBFormat.price(it, fuel) } ?: "nessun dato") + "  " + s.serviceName +
                (carried?.let { "\nnessun dato: ultimo prezzo del ${MyPBFormat.shortDay(it)}" } ?: ""),
            TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink),
        )
    }
    val pad = 8.dp.toPx()
    val key = 14.dp.toPx()
    val width = maxOf(title.size.width.toFloat(), rows.maxOf { it.size.width } + key + 6.dp.toPx()) + pad * 2
    val height = title.size.height + rows.sumOf { it.size.height } + pad * 2 + 2.dp.toPx() * rows.size
    val left = (atX - width / 2).coerceIn(0f, maxOf(0f, plotRight - width))
    drawRoundRect(surface, Offset(left, 0f), Size(width, height), CornerRadius(8.dp.toPx()))
    drawRoundRect(border, Offset(left, 0f), Size(width, height), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
    drawText(title, topLeft = Offset(left + pad, pad))
    var rowY = pad + title.size.height + 2.dp.toPx()
    rows.forEachIndexed { i, row ->
        val cy = rowY + row.size.height / 2
        drawLine(colors[i], Offset(left + pad, cy), Offset(left + pad + key, cy), 2.dp.toPx(), cap = StrokeCap.Round)
        drawText(row, topLeft = Offset(left + pad + key + 6.dp.toPx(), rowY))
        rowY += row.size.height + 2.dp.toPx()
    }
}

/** y range and gridline step with round values, at most 5 lines. */
private fun niceScale(min: Double, max: Double): Triple<Double, Double, Double> {
    val span = if (max - min < 0.01) 0.1 else (max - min) * 1.16
    // steps whose multiples print exactly with the decimals of axisNumber (no 0.025: "2,03" for 2.025)
    val step = listOf(0.005, 0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1.0).first { span / it <= 4 }
    val mid = (min + max) / 2
    val low = floor((mid - span / 2) / step) * step
    val high = ceil((mid + span / 2) / step) * step
    return Triple(low, high, step)
}

private fun axisNumber(value: Double, step: Double): String {
    val decimals = if (step >= 0.1) 1 else if (step >= 0.01) 2 else 3
    return String.format(Locale.ITALY, "%.${decimals}f", value)
}

private fun accessibilitySummary(series: List<PriceSeries>, fuel: String): String {
    val parts = series.joinToString("; ") { s ->
        val first = s.stats.first
        val last = s.stats.last
        if (first == null || last == null) "${s.serviceName}: nessun dato"
        else "${s.serviceName} da ${MyPBFormat.price(first, fuel)} a ${MyPBFormat.price(last, fuel)}"
    }
    return "Andamento del prezzo di $fuel: $parts. I valori giorno per giorno sono nell'elenco sotto il grafico."
}

// MARK: - Statistics, day by day

@Composable
private fun PriceStatsRow(series: PriceSeries, fuel: String, modifier: Modifier) {
    val stats = series.stats
    val change = when (val c = stats.change) {
        null -> "-"
        0.0 -> "invariato"
        else -> (if (c > 0) "▲ " else "▼ ") + MyPBFormat.signedPrice(c) + " " + MyPBFormat.unit(fuel)
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(14.dp).height(2.dp).background(seriesColor(series), RoundedCornerShape(1.dp)))
            Text(series.serviceName, style = MaterialTheme.typography.titleMedium)
        }
        Row {
            Stat("Minimo", MyPBFormat.price(stats.minimum, fuel), stats.minimumDay?.let { "il " + MyPBFormat.shortDay(it) }, Modifier.weight(1f))
            Stat("Massimo", MyPBFormat.price(stats.maximum, fuel), stats.maximumDay?.let { "il " + MyPBFormat.shortDay(it) }, Modifier.weight(1f))
        }
        Row {
            Stat("Media", MyPBFormat.price(stats.average, fuel), null, Modifier.weight(1f))
            Stat("Variazione", change, stats.changePercent?.let(MyPBFormat::signedPercent), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, detail: String?, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Every day of the period, newest first: the values behind the chart, collapsed by default. */
private fun LazyListScope.dailyPricesItems(series: List<PriceSeries>, fuel: String) {
    item(key = "history-daily-toggle") {
        DailyToggle(series, fuel)
    }
}

@Composable
private fun DailyToggle(series: List<PriceSeries>, fuel: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(if (expanded) "Nascondi i prezzi giorno per giorno" else "Mostra i prezzi giorno per giorno")
        }
        if (expanded) {
            val unit = MyPBFormat.unit(fuel)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("Data", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                series.forEach {
                    Text("${it.serviceName} ($unit)", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(110.dp))
                }
            }
            HorizontalDivider()
            val days = series.first().points.map { it.day }.asReversed()
            days.forEach { day ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(MyPBFormat.day(day), modifier = Modifier.weight(1f))
                    series.forEach { s ->
                        val point = s.points.firstOrNull { it.day == day }
                        Text(
                            point?.price?.let(MyPBFormat::priceValue) ?: "—",
                            // a carried price is muted: nothing was recorded that day
                            color = if (point?.isCarried == true) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontStyle = if (point?.isCarried == true) FontStyle.Italic else FontStyle.Normal,
                            modifier = Modifier.width(110.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}
