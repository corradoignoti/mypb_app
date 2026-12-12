package it.corradoignoti.mypb.station

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.Connector
import it.corradoignoti.mypb.core.FuelPrice
import it.corradoignoti.mypb.core.HistoryPeriod
import it.corradoignoti.mypb.core.MyPBClient
import it.corradoignoti.mypb.core.MyPBException
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.Station
import it.corradoignoti.mypb.core.StationDetail
import it.corradoignoti.mypb.nearby.DARK_STYLE
import it.corradoignoti.mypb.nearby.LIGHT_STYLE
import it.corradoignoti.mypb.nearby.MapLifecycle
import it.corradoignoti.mypb.nearby.useItalianNames
import it.corradoignoti.mypb.shared.BrandLogo
import it.corradoignoti.mypb.shared.openDirections
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point

data class StationDetailState(
    /** What the list already knew, replaced by the registry data once loaded. */
    val station: Station?,
    val detail: StationDetail? = null,
    val error: String? = null,
    val isLoading: Boolean = true,
    val history: PriceHistoryState = PriceHistoryState(),
)

/** Loads `/gestore/<id>` (iOS `StationDetailView.load`). */
class StationDetailViewModel(
    private val id: String,
    initial: Station?,
    private val client: MyPBClient,
) : ViewModel() {
    private val _state = MutableStateFlow(StationDetailState(station = initial))
    val state: StateFlow<StationDetailState> = _state.asStateFlow()

    private var historyJob: Job? = null

    /** Charging stations have connectors instead of prices, and no price history. */
    val isChargingStation: Boolean = Station(id).isChargingStation

    init {
        load()
        if (!isChargingStation) loadHistory()
    }

    /** Shows [period]: presets load at once, a custom range once its days are picked. */
    fun selectPeriod(period: HistoryPeriod) {
        _state.update { it.copy(history = it.history.copy(period = period)) }
        loadHistory()
    }

    fun selectFuel(fuel: String) {
        _state.update { it.copy(history = it.history.copy(fuel = fuel)) }
    }

    /** `/gestore/<id>/storico` for the current period (iOS `PriceHistorySection.load`). */
    fun loadHistory() {
        historyJob?.cancel() // a newer period wins over a slower, older request
        val period = _state.value.history.period
        historyJob = viewModelScope.launch {
            _state.update { it.copy(history = it.history.copy(isLoading = true)) }
            try {
                val history = client.priceHistory(id, period)
                _state.update { it.copy(history = it.history.copy(history = history, error = null, isLoading = false)) }
            } catch (e: MyPBException) {
                val message = if (e is MyPBException.Server && e.status == 503) {
                    "Storico prezzi non disponibile, riprova più tardi."
                } else {
                    e.message
                }
                _state.update { it.copy(history = it.history.copy(history = null, error = message, isLoading = false)) }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val detail = client.stationDetail(id)
                _state.update { StationDetailState(station = detail.station, detail = detail, isLoading = false) }
            } catch (e: MyPBException) {
                // keep prices already on screen; only report when there are none
                _state.update { it.copy(isLoading = false, error = if (it.detail == null) e.message else null) }
            }
        }
    }
}

/**
 * Registry data and every price of one station, or the connectors of a
 * charging station; shows what the list knows right away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationDetailScreen(viewModel: StationDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val station = state.station

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(station?.brand ?: station?.displayName.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), "Indietro") }
                },
            )
        },
        floatingActionButton = {
            if (station?.coordinate != null) {
                ExtendedFloatingActionButton(
                    onClick = { openDirections(context, station) },
                    // the FAB's own text isn't exposed to accessibility
                    modifier = Modifier.semantics { contentDescription = "Portami qui" },
                    icon = { Icon(painterResource(R.drawable.ic_directions), null) },
                    text = { Text("Portami qui") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.detail != null,
            onRefresh = viewModel::load,
            modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 96.dp),
            ) {
                station?.coordinate?.let { c ->
                    item(key = "map") { StationMiniMap(c.latitude, c.longitude, Modifier.fillMaxWidth().height(220.dp)) }
                }

                val charging = viewModel.isChargingStation
                item(key = "prices-header") { SectionHeader(if (charging) "Connettori" else "Prezzi") }
                val detail = state.detail
                when {
                    charging && detail != null && detail.connectors.isEmpty() -> item(key = "no-connectors") {
                        Text(
                            "Nessun connettore indicato.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    charging && detail != null ->
                        items(detail.connectors.withIndex().toList(), key = { "connector-${it.index}" }) { (index, connector) ->
                            ConnectorRow(connector)
                            if (index < detail.connectors.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp))
                        }

                    detail != null && detail.prices.isEmpty() -> item(key = "no-prices") {
                        Text(
                            "Nessun prezzo disponibile.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    detail != null -> items(detail.prices.withIndex().toList(), key = { "price-${it.index}" }) { (index, price) ->
                        PriceRow(price)
                        if (index < detail.prices.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp))
                    }

                    state.error != null -> item(key = "error") {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.ic_warning), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(onClick = viewModel::load) { Text("Riprova") }
                        }
                    }

                    else -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }

                if (!charging) {
                    priceHistoryItems(
                        state = state.history,
                        onPeriod = viewModel::selectPeriod,
                        onFuel = viewModel::selectFuel,
                        onRetry = viewModel::loadHistory,
                    )
                }

                if (station != null) {
                    item(key = "station-header") { SectionHeader(if (charging) "Stazione di ricarica" else "Impianto") }
                    item(key = "station") { if (charging) ChargingStationFacts(station) else StationFacts(station) }
                }
            }
        }
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun PriceRow(price: FuelPrice) {
    val service = if (price.isSelfService) "Self" else "Servito"
    val subtitle = when {
        price.communicatedAt != null -> "$service · comunicato il ${MyPBFormat.dateTime(price.communicatedAt!!)}"
        price.communicatedAtText != null -> "$service · comunicato il ${price.communicatedAtText}"
        else -> service
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(price.fuel, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(MyPBFormat.price(price.price), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ConnectorRow(connector: Connector) {
    val count = if (connector.count == 1) "1 connettore" else "${connector.count} connettori"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(connector.plugName, style = MaterialTheme.typography.titleMedium)
            Text(connector.powerText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "× ${connector.count}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { contentDescription = count },
        )
    }
}

/** A charging station's brand is its operator, already the name: no brand or kind rows. */
@Composable
private fun ChargingStationFacts(station: Station) {
    Column {
        Fact("Operatore", station.displayName)
        Fact("Indirizzo", station.address)
        Fact("Comune", station.displayCity)
    }
}

@Composable
private fun StationFacts(station: Station) {
    Column {
        Fact("Nome", station.displayName)
        if (!station.brand.isNullOrEmpty()) {
            Fact("Bandiera") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrandLogo(station)
                    Text(station.brand.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Fact("Gestore", station.operatorName?.let(MyPBFormat::displayCase))
        Fact("Tipo impianto", station.kind)
        Fact("Indirizzo", station.address?.let(MyPBFormat::displayCase))
        Fact("Comune", station.displayCity)
    }
}

@Composable
private fun Fact(label: String, value: String?) {
    if (value.isNullOrEmpty()) return
    Fact(label) { Text(value, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun Fact(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** Non-interactive map centred on the station, with a dot on it. */
@Composable
private fun StationMiniMap(latitude: Double, longitude: Double, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
            getMapAsync { map ->
                map.uiSettings.apply {
                    setAllGesturesEnabled(false) // scrolls with the page
                    isLogoEnabled = false
                    isCompassEnabled = false
                }
                map.cameraPosition = CameraPosition.Builder().target(LatLng(latitude, longitude)).zoom(15.0).build()
                map.setStyle(Style.Builder().fromUri(if (dark) DARK_STYLE else LIGHT_STYLE)) { style ->
                    useItalianNames(style)
                    style.addSource(GeoJsonSource("station", Point.fromLngLat(longitude, latitude)))
                    style.addLayer(
                        CircleLayer("station", "station").withProperties(
                            PropertyFactory.circleRadius(9f),
                            PropertyFactory.circleColor(accent),
                            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                            PropertyFactory.circleStrokeWidth(3f),
                        ),
                    )
                }
            }
        }
    }
    MapLifecycle(mapView)
    AndroidView(factory = { mapView }, modifier = modifier)
}
