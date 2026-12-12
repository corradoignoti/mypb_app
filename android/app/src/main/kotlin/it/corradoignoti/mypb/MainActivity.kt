package it.corradoignoti.mypb

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import it.corradoignoti.mypb.core.MyPBClient
import it.corradoignoti.mypb.core.PhotonClient
import it.corradoignoti.mypb.info.InfoScreen
import it.corradoignoti.mypb.info.PrivacyScreen
import it.corradoignoti.mypb.nearby.AddressSearchViewModel
import it.corradoignoti.mypb.nearby.NearbyScreen
import it.corradoignoti.mypb.nearby.NearbyViewModel
import it.corradoignoti.mypb.onboarding.OnboardingScreen
import it.corradoignoti.mypb.onboarding.WhatsNewSheet
import it.corradoignoti.mypb.settings.AppPreferences
import it.corradoignoti.mypb.settings.Onboarding
import it.corradoignoti.mypb.settings.WhatsNew
import it.corradoignoti.mypb.settings.SettingsScreen
import it.corradoignoti.mypb.shared.LocalMyPBClient
import it.corradoignoti.mypb.station.StationDetailScreen
import it.corradoignoti.mypb.station.StationDetailViewModel
import it.corradoignoti.mypb.ui.MyPBTheme
import kotlinx.serialization.Serializable
import org.maplibre.android.MapLibre

@Serializable private object NearbyRoute
@Serializable private data class StationRoute(val id: String)
@Serializable private object SettingsRoute
@Serializable private object InfoRoute
@Serializable private object PrivacyRoute
@Serializable private object OnboardingRoute

class MainActivity : ComponentActivity() {
    private val client = MyPBClient()
    private val photon = PhotonClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(applicationContext)
        enableEdgeToEdge()
        val storage = AppPreferences(this)
        setContent {
            MyPBTheme {
                CompositionLocalProvider(LocalMyPBClient provides client) {
                    var seenOnboarding by remember { mutableIntStateOf(storage.onboardingSeenVersion) }
                    var seenWhatsNew by remember { mutableIntStateOf(storage.whatsNewSeenVersion) }
                    if (seenOnboarding < Onboarding.VERSION) {
                        // the app (and the location prompt) waits for "Continua"
                        OnboardingScreen(announcesLocationRequest = !hasLocationPermission()) {
                            // the presentation already covers what's new
                            storage.whatsNewSeenVersion = WhatsNew.VERSION
                            seenWhatsNew = WhatsNew.VERSION
                            storage.onboardingSeenVersion = Onboarding.VERSION
                            seenOnboarding = Onboarding.VERSION
                        }
                    } else {
                        App(storage)
                        // only users who saw the presentation in an earlier version
                        if (seenOnboarding >= 1 && seenWhatsNew < WhatsNew.VERSION) {
                            WhatsNewSheet {
                                storage.whatsNewSeenVersion = WhatsNew.VERSION
                                seenWhatsNew = WhatsNew.VERSION
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun App(storage: AppPreferences) {
        val nav = rememberNavController()
        // activity-scoped: the search survives visits to the other screens
        val nearby: NearbyViewModel = viewModel(
            factory = viewModelFactory { initializer { NearbyViewModel(application, client, storage) } },
        )
        val addressSearch: AddressSearchViewModel = viewModel(
            factory = viewModelFactory { initializer { AddressSearchViewModel(photon) } },
        )
        val nearbyState by nearby.state.collectAsStateWithLifecycle()

        NavHost(nav, startDestination = NearbyRoute) {
            composable<NearbyRoute> {
                NearbyScreen(
                    viewModel = nearby,
                    addressSearch = addressSearch,
                    onOpenStation = { nav.navigate(StationRoute(it.id)) },
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                )
            }
            composable<StationRoute> { entry ->
                val id = entry.toRoute<StationRoute>().id
                val detail: StationDetailViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            val known = nearby.state.value.result?.results?.firstOrNull { it.id == id }?.station
                            StationDetailViewModel(id, known, client)
                        }
                    },
                )
                StationDetailScreen(detail, onBack = { nav.popBackStack() })
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    preferences = nearbyState.preferences,
                    onChange = nearby::setPreferences,
                    onShowOnboarding = { nav.navigate(OnboardingRoute) },
                    onShowInfo = { nav.navigate(InfoRoute) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<InfoRoute> {
                InfoScreen(onShowPrivacy = { nav.navigate(PrivacyRoute) }, onBack = { nav.popBackStack() })
            }
            composable<PrivacyRoute> { PrivacyScreen(onBack = { nav.popBackStack() }) }
            composable<OnboardingRoute> {
                OnboardingScreen(announcesLocationRequest = false, onContinue = { nav.popBackStack() })
            }
        }
    }

    private fun hasLocationPermission() = listOf(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ).any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
}
