package it.corradoignoti.mypb.nearby

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.Fuel
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.NearbySearchResult
import it.corradoignoti.mypb.core.PlaceSuggestion
import it.corradoignoti.mypb.core.SearchFilters
import it.corradoignoti.mypb.core.SortMode
import it.corradoignoti.mypb.core.Station
import it.corradoignoti.mypb.shared.HighlightedStationCard
import it.corradoignoti.mypb.shared.icon
import it.corradoignoti.mypb.shared.showsPower
import it.corradoignoti.mypb.shared.MessageView
import it.corradoignoti.mypb.shared.StationRow
import it.corradoignoti.mypb.shared.describedAs
import it.corradoignoti.mypb.shared.openDirections
import kotlinx.coroutines.launch

private val locationPermissions = arrayOf(
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.ACCESS_FINE_LOCATION,
)

private enum class Display { MAP, LIST }

/**
 * "Qui attorno": stations around the user (or a searched address), on a
 * full-screen map or as a list (iOS `NearbyView`). Origin (tap to search
 * an address), fuel and filters float on top; settings and the map/list
 * switch float at the bottom, above the cheapest station's card.
 */
@Composable
fun NearbyScreen(
    viewModel: NearbyViewModel,
    addressSearch: AddressSearchViewModel,
    onOpenStation: (Station) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var display by rememberSaveable { mutableStateOf(Display.MAP) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showingFilters by rememberSaveable { mutableStateOf(false) }
    var topHeight by remember { mutableIntStateOf(0) }
    val topPadding = with(density) { topHeight.toDp() }

    fun hasPermission() = locationPermissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        viewModel.onPermissionChecked(granted = grants.values.any { it }, asked = true)
    }

    // ask once per session, as soon as the screen needs the position
    LaunchedEffect(state.access, state.origin) {
        if (state.access == LocationAccess.UNKNOWN && state.origin == SearchOrigin.CurrentLocation) {
            permissionLauncher.launch(locationPermissions)
        }
    }

    // back from the system settings: permission or location may have changed
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume(hasPermission())
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val result = state.result
    val problem = state.problem
    /** Results on screen: the map/list and its floating controls are showing. */
    val shown = result?.takeIf { it.results.isNotEmpty() && (problem == null || state.isLoading) }
    var selection by rememberSaveable(result) { mutableStateOf<String?>(null) }

    fun startSearch() {
        addressSearch.near = result?.center
        searching = true
    }

    fun pick(place: PlaceSuggestion) {
        viewModel.setOrigin(SearchOrigin.Place(place.originTitle, place.latitude, place.longitude))
        addressSearch.reset()
        searching = false
    }

    BackHandler(enabled = selection != null) { selection = null }
    BackHandler(enabled = selection == null && display == Display.LIST) { display = Display.MAP }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        when {
            problem != null && !state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ProblemView(
                    problem = problem,
                    onRetry = viewModel::retry,
                    onAskPermission = { permissionLauncher.launch(locationPermissions) },
                    onSearchAddress = ::startSearch,
                )
            }

            result != null && result.results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val wider = SearchFilters.radiusChoices.firstOrNull { it > result.radiusKm }
                MessageView(
                    icon = state.filters.fuel.icon,
                    title = "Nessun impianto",
                    text = "Nessun impianto trovato entro ${MyPBFormat.number(result.radiusKm)} km.",
                ) {
                    if (wider != null) {
                        Button(onClick = { viewModel.setRadius(wider) }) {
                            Text("Cerca entro ${MyPBFormat.number(wider)} km")
                        }
                    }
                }
            }

            result != null -> when (display) {
                Display.MAP -> StationMap(
                    result = result,
                    centeredOnUser = state.origin == SearchOrigin.CurrentLocation,
                    selection = selection,
                    onSelect = { selection = it },
                    contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = topPadding + 24.dp, bottom = 200.dp),
                    modifier = Modifier.fillMaxSize(),
                )

                Display.LIST -> StationList(
                    result = result,
                    isRefreshing = state.isLoading,
                    onRefresh = viewModel::retry,
                    onOpen = onOpenStation,
                    contentPadding = PaddingValues(top = topPadding, bottom = 96.dp),
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
            }

            else -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.size(16.dp))
                Text(
                    if (state.origin == SearchOrigin.CurrentLocation) "Ricerca della posizione…" else "Ricerca in corso…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        TopControls(
            state = state,
            opaque = display == Display.LIST || shown == null,
            onSearch = ::startSearch,
            onCurrentLocation = { viewModel.setOrigin(SearchOrigin.CurrentLocation) },
            onFuel = viewModel::setFuel,
            onFilters = { showingFilters = true },
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { topHeight = it.height },
        )

        BottomControls(
            result = shown,
            display = display,
            selection = selection,
            onToggleDisplay = { display = if (display == Display.MAP) Display.LIST else Display.MAP },
            onSelect = { selection = it },
            onOpenStation = onOpenStation,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (searching) {
            AddressSearch(
                viewModel = addressSearch,
                showsCurrentLocation = state.origin != SearchOrigin.CurrentLocation,
                onPick = ::pick,
                onCurrentLocation = {
                    viewModel.setOrigin(SearchOrigin.CurrentLocation)
                    addressSearch.reset()
                    searching = false
                },
                onSubmit = { scope.launch { addressSearch.firstMatch()?.let(::pick) } },
                onDismiss = { searching = false },
            )
        }
    }

    if (showingFilters) {
        FiltersSheet(
            filters = state.filters,
            defaults = state.preferences.filters,
            onChange = viewModel::setFilters,
            onDismiss = { showingFilters = false },
        )
    }
}

/** Where the search starts from (tap to search an address), the fuel, the filters. */
@Composable
private fun TopControls(
    state: NearbyUiState,
    opaque: Boolean,
    onSearch: () -> Unit,
    onCurrentLocation: () -> Unit,
    onFuel: (Fuel) -> Unit,
    onFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .then(if (opaque) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val origin = state.origin
                Pill(onClick = onSearch, modifier = Modifier.weight(1f, fill = false), description = "Cerca un indirizzo") {
                    val (icon, title) = when (origin) {
                        SearchOrigin.CurrentLocation -> R.drawable.ic_my_location to "La tua posizione"
                        is SearchOrigin.Place -> R.drawable.ic_location_on to origin.title
                    }
                    Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state.isLoading && state.result != null) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    }
                }
                if (origin is SearchOrigin.Place) {
                    IconPill(R.drawable.ic_my_location, "Usa la tua posizione", onCurrentLocation)
                }
            }
            // with Elettrico (no sort choice) too, so there is a way back to the fuels
            if (state.filters.sort == SortMode.PRICE || state.filters.fuel.isElectric) FuelMenu(state.filters.fuel, onFuel)
            IconPill(R.drawable.ic_tune, "Filtri", onFilters)
        }
    }
}

@Composable
private fun FuelMenu(fuel: Fuel, onFuel: (Fuel) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Pill(onClick = { open = true }, description = "Carburante: ${fuel.displayName}") {
            Icon(painterResource(fuel.icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(fuel.displayName, style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Fuel.entries.forEach {
                DropdownMenuItem(
                    text = { Text(it.displayName) },
                    onClick = { onFuel(it); open = false },
                    trailingIcon = if (it == fuel) ({ Icon(painterResource(R.drawable.ic_check), null) }) else null,
                )
            }
        }
    }
}

/** Floating rounded control, the Android counterpart of the iOS glass buttons. */
@Composable
private fun Pill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(onClick = onClick, modifier = modifier, shape = CircleShape, shadowElevation = 3.dp, tonalElevation = 2.dp) {
        Row(
            Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .then(if (description != null) Modifier.describedAs(description) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

@Composable
private fun IconPill(icon: Int, description: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, shadowElevation = 3.dp, tonalElevation = 2.dp) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), description, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Settings and the map/list switch, and on the map the selected station or the highlighted one. */
@Composable
private fun BottomControls(
    result: NearbySearchResult?,
    display: Display,
    selection: String?,
    onToggleDisplay: () -> Unit,
    onSelect: (String?) -> Unit,
    onOpenStation: (Station) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val highlighted = result?.highlighted
    val selectedIndex = result?.results?.indexOfFirst { it.id == selection } ?: -1
    Column(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SmallFloatingActionButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.ic_settings), "Impostazioni")
            }
            Spacer(Modifier.weight(1f))
            if (result != null) {
                val toggleLabel = if (display == Display.MAP) "Elenco" else "Mappa"
                ExtendedFloatingActionButton(
                    onClick = onToggleDisplay,
                    // the FAB's own text isn't exposed to accessibility (TalkBack, UI tests)
                    modifier = Modifier.semantics { contentDescription = toggleLabel },
                    icon = {
                        Icon(painterResource(if (display == Display.MAP) R.drawable.ic_list else R.drawable.ic_map), null)
                    },
                    text = { Text(toggleLabel) },
                )
            }
        }
        if (result != null && display == Display.MAP) {
            AnimatedContent(
                targetState = selectedIndex,
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
                },
                label = "callout",
            ) { index ->
                if (index >= 0 && index < result.results.size) {
                    val item = result.results[index]
                    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            StationRow(index + 1, item, showsPrice = result.sort == SortMode.PRICE, showsPower = result.showsPower)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { onOpenStation(item.station) }, modifier = Modifier.weight(1f)) {
                                    Icon(painterResource(R.drawable.ic_info), null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (item.station.isChargingStation) "Dettagli" else "Dettagli e prezzi", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = { openDirections(context, item.station) },
                                    enabled = item.station.coordinate != null,
                                ) {
                                    Icon(painterResource(R.drawable.ic_directions), null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Portami qui", maxLines = 1)
                                }
                            }
                        }
                    }
                } else if (highlighted != null) {
                    // tap: select its pin, whose card has details and directions
                    ElevatedCard(
                        onClick = { onSelect(highlighted.item.id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        HighlightedStationCard(highlighted.kind, highlighted.rank, highlighted.item, Modifier.padding(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProblemView(
    problem: Problem,
    onRetry: () -> Unit,
    onAskPermission: () -> Unit,
    onSearchAddress: () -> Unit,
) {
    val context = LocalContext.current
    when (problem) {
        Problem.LocationDenied -> MessageView(
            icon = R.drawable.ic_location_off,
            title = "Posizione non disponibile",
            text = "Consenti a MyPB di usare la tua posizione per vedere subito i distributori più vicini, oppure cerca un indirizzo.",
        ) {
            Button(onClick = onAskPermission) { Text("Consenti l'accesso alla posizione") }
            OutlinedButton(onClick = onSearchAddress) { Text("Cerca un indirizzo") }
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
                )
            }) { Text("Apri Impostazioni") }
        }

        Problem.LocationDisabled -> MessageView(
            icon = R.drawable.ic_location_off,
            title = "Localizzazione disattivata",
            text = "Attiva la localizzazione del telefono per vedere i distributori più vicini, oppure cerca un indirizzo.",
        ) {
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) {
                Text("Attiva la localizzazione")
            }
            OutlinedButton(onClick = onSearchAddress) { Text("Cerca un indirizzo") }
        }

        Problem.LocationUnavailable -> MessageView(
            icon = R.drawable.ic_location_off,
            title = "Posizione non disponibile",
            text = "Non siamo riusciti a determinare la tua posizione. Riprova o cerca un indirizzo.",
        ) {
            Button(onClick = onRetry) { Text("Riprova") }
            OutlinedButton(onClick = onSearchAddress) { Text("Cerca un indirizzo") }
        }

        is Problem.Message -> MessageView(
            icon = R.drawable.ic_wifi_off,
            title = "Ricerca non riuscita",
            text = problem.text,
        ) {
            Button(onClick = onRetry) { Text("Riprova") }
        }
    }
}
