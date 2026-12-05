package it.corradoignoti.mypb.nearby

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.corradoignoti.mypb.core.Fuel
import it.corradoignoti.mypb.core.MyPBClient
import it.corradoignoti.mypb.core.MyPBException
import it.corradoignoti.mypb.core.NearbySearchResult
import it.corradoignoti.mypb.core.SearchFilters
import it.corradoignoti.mypb.core.SearchPreferences
import it.corradoignoti.mypb.location.LocationProvider
import it.corradoignoti.mypb.settings.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the search is centered. */
sealed interface SearchOrigin {
    data object CurrentLocation : SearchOrigin

    /** A place the user picked instead of their position. */
    data class Place(val title: String, val latitude: Double, val longitude: Double) : SearchOrigin
}

/** Location permission as far as the search is concerned. */
enum class LocationAccess {
    /** Not granted yet and not asked in this session: the screen asks. */
    UNKNOWN,
    GRANTED,
    DENIED,
}

sealed interface Problem {
    data object LocationDenied : Problem
    data object LocationDisabled : Problem
    data object LocationUnavailable : Problem
    data class Message(val text: String) : Problem
}

data class NearbyUiState(
    val origin: SearchOrigin = SearchOrigin.CurrentLocation,
    /** Saved in Impostazioni; a change applies to the current search too. */
    val preferences: SearchPreferences = SearchPreferences(),
    /** Start from the saved preferences; changes last until the app quits. */
    val filters: SearchFilters = preferences.filters,
    val access: LocationAccess = LocationAccess.UNKNOWN,
    /** Last successful search; kept on screen while a new one runs. */
    val result: NearbySearchResult? = null,
    val problem: Problem? = null,
    val isLoading: Boolean = true,
)

/** State of the "Qui attorno" screen: origin, filters, last results (iOS `NearbyModel`). */
class NearbyViewModel(
    application: Application,
    private val client: MyPBClient,
    private val storage: AppPreferences,
) : AndroidViewModel(application) {
    private val location = LocationProvider(application)

    private val _state = MutableStateFlow(
        NearbyUiState(
            preferences = storage.search,
            access = if (location.hasPermission) LocationAccess.GRANTED else LocationAccess.UNKNOWN,
        ),
    )
    val state: StateFlow<NearbyUiState> = _state.asStateFlow()

    /** Bumped to run the same search again (Riprova, pull to refresh). */
    private val retries = MutableStateFlow(0)

    /** Everything a search depends on; a change re-runs the search, cancelling the one in flight. */
    private data class Key(val origin: SearchOrigin, val filters: SearchFilters, val access: LocationAccess, val retry: Int)

    init {
        viewModelScope.launch {
            combine(_state, retries) { s, retry -> Key(s.origin, s.filters, s.access, retry) }
                .distinctUntilChanged()
                .collectLatest { search(it) }
        }
    }

    fun setFuel(fuel: Fuel) = _state.update { it.copy(filters = it.filters.copy(fuel = fuel)) }

    fun setRadius(km: Double) = _state.update { it.copy(filters = it.filters.copy(radiusKm = km)) }

    fun setFilters(filters: SearchFilters) = _state.update { it.copy(filters = filters) }

    fun setOrigin(origin: SearchOrigin) = _state.update { it.copy(origin = origin) }

    /** Saves the defaults and applies their fuel and radius to the current search (iOS `NearbyModel.preferences`). */
    fun setPreferences(preferences: SearchPreferences) {
        storage.search = preferences
        _state.update {
            it.copy(
                preferences = preferences,
                filters = it.filters.copy(fuel = preferences.fuel, radiusKm = preferences.radiusKm),
            )
        }
    }

    fun retry() = retries.update { it + 1 }

    /** Result of the permission request, or a re-check when the app comes back to the foreground. */
    fun onPermissionChecked(granted: Boolean, asked: Boolean) = _state.update {
        val access = when {
            granted -> LocationAccess.GRANTED
            asked || it.access == LocationAccess.DENIED -> LocationAccess.DENIED
            else -> it.access
        }
        it.copy(access = access)
    }

    /** Back in the foreground, maybe from the system settings: re-check the permission, and retry if location was off. */
    fun onResume(granted: Boolean) {
        onPermissionChecked(granted, asked = false)
        if (_state.value.problem == Problem.LocationDisabled) retry()
    }

    private suspend fun search(key: Key) {
        _state.update { it.copy(isLoading = true) }

        val (latitude, longitude) = when (val origin = key.origin) {
            is SearchOrigin.Place -> origin.latitude to origin.longitude
            SearchOrigin.CurrentLocation -> when (key.access) {
                LocationAccess.UNKNOWN -> return // the screen is asking; keep loading
                LocationAccess.DENIED -> return fail(Problem.LocationDenied)
                LocationAccess.GRANTED -> try {
                    location.currentLocation().let { it.latitude to it.longitude }
                } catch (e: LocationProvider.Failure) {
                    return fail(
                        when (e) {
                            is LocationProvider.Failure.Denied -> Problem.LocationDenied
                            is LocationProvider.Failure.Disabled -> Problem.LocationDisabled
                            is LocationProvider.Failure.Unavailable -> Problem.LocationUnavailable
                        },
                    )
                }
            }
        }

        try {
            val result = client.nearbyStations(key.filters.search(latitude, longitude))
            _state.update { it.copy(result = result, problem = null, isLoading = false) }
        } catch (e: MyPBException) {
            _state.update { it.copy(problem = Problem.Message(e.message.orEmpty()), isLoading = false) }
        }
    }

    /** A location problem: nothing to show for the current position. */
    private fun fail(problem: Problem) =
        _state.update { it.copy(result = null, problem = problem, isLoading = false) }
}
