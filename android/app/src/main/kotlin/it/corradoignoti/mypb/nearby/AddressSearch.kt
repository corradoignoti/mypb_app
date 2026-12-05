package it.corradoignoti.mypb.nearby

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.Coordinate
import it.corradoignoti.mypb.core.MyPBException
import it.corradoignoti.mypb.core.PhotonClient
import it.corradoignoti.mypb.core.PlaceSuggestion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddressSearchState(
    val query: String = "",
    val suggestions: List<PlaceSuggestion> = emptyList(),
    val isSearching: Boolean = false,
    /** Shown under the field: nothing found, or Photon unreachable. */
    val message: String? = null,
)

/** Address autocomplete with Photon (iOS `AddressCompleter`), debounced while typing. */
class AddressSearchViewModel(private val photon: PhotonClient) : ViewModel() {
    private val _state = MutableStateFlow(AddressSearchState())
    val state: StateFlow<AddressSearchState> = _state.asStateFlow()

    /** Bias for the suggestions: the center of the last search. */
    var near: Coordinate? = null

    private val queries = MutableStateFlow("")

    init {
        viewModelScope.launch {
            queries.collectLatest { text ->
                if (text.trim().length < 3) {
                    _state.update { it.copy(suggestions = emptyList(), isSearching = false, message = null) }
                    return@collectLatest
                }
                delay(DEBOUNCE_MS) // a request per pause, not per keystroke
                _state.update { it.copy(isSearching = true) }
                try {
                    val found = photon.search(text, near)
                    _state.update {
                        it.copy(
                            suggestions = found,
                            isSearching = false,
                            message = if (found.isEmpty()) NOT_FOUND else null,
                        )
                    }
                } catch (e: MyPBException) {
                    _state.update { it.copy(isSearching = false, message = UNREACHABLE) }
                }
            }
        }
    }

    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
        queries.value = text
    }

    /** Keyboard "search": the first suggestion, fetched now if the debounce hasn't run yet. */
    suspend fun firstMatch(): PlaceSuggestion? {
        _state.value.suggestions.firstOrNull()?.let { return it }
        val text = _state.value.query
        if (text.trim().length < 3) return null
        return try {
            photon.search(text, near).firstOrNull().also {
                if (it == null) _state.update { s -> s.copy(message = NOT_FOUND) }
            }
        } catch (e: MyPBException) {
            _state.update { it.copy(message = UNREACHABLE) }
            null
        }
    }

    fun reset() = setQuery("")

    private companion object {
        const val DEBOUNCE_MS = 300L
        const val NOT_FOUND = "Nessun indirizzo trovato. Prova con un indirizzo più preciso, ad esempio \"Via Roma 1, Palermo\"."
        const val UNREACHABLE = "Ricerca degli indirizzi non disponibile. Controlla la connessione."
    }
}

/**
 * Full-screen address search over "Qui attorno": a field with the
 * keyboard up, the suggestions, and a way back to the current position.
 */
@Composable
fun AddressSearch(
    viewModel: AddressSearchViewModel,
    showsCurrentLocation: Boolean,
    onPick: (PlaceSuggestion) -> Unit,
    onCurrentLocation: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onDismiss)

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.ime),
    ) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.ic_arrow_back), "Indietro") }
            TextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text("Cerca un indirizzo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                trailingIcon = {
                    when {
                        state.isSearching -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        state.query.isNotEmpty() -> IconButton(onClick = viewModel::reset) {
                            Icon(painterResource(R.drawable.ic_close), "Cancella")
                        }
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.weight(1f).padding(end = 12.dp).focusRequester(focus),
            )
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            if (showsCurrentLocation) {
                item {
                    ListItem(
                        leadingContent = {
                            Icon(painterResource(R.drawable.ic_my_location), null, tint = MaterialTheme.colorScheme.primary)
                        },
                        modifier = Modifier.clickable(onClick = onCurrentLocation),
                    ) { Text("La tua posizione") }
                    HorizontalDivider()
                }
            }
            items(state.suggestions, key = { "${it.title}|${it.subtitle}|${it.latitude}" }) { place ->
                ListItem(
                    supportingContent = if (place.subtitle.isNotEmpty()) ({ Text(place.subtitle) }) else null,
                    leadingContent = {
                        Icon(painterResource(R.drawable.ic_location_on), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    modifier = Modifier.clickable { onPick(place) },
                ) { Text(place.title) }
            }
            state.message?.let { message ->
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                Text(
                    "Ricerca indirizzi: Photon di komoot, dati © OpenStreetMap",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}
