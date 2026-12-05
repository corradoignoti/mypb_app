package it.corradoignoti.mypb

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.corradoignoti.mypb.core.MyPBClient
import it.corradoignoti.mypb.nearby.NearbyScreen
import it.corradoignoti.mypb.nearby.NearbyViewModel
import it.corradoignoti.mypb.shared.LocalMyPBClient
import it.corradoignoti.mypb.ui.MyPBTheme
import org.maplibre.android.MapLibre

class MainActivity : ComponentActivity() {
    private val client = MyPBClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(applicationContext)
        enableEdgeToEdge()
        setContent {
            MyPBTheme {
                CompositionLocalProvider(LocalMyPBClient provides client) {
                    val nearby: NearbyViewModel = viewModel(
                        factory = viewModelFactory { initializer { NearbyViewModel(application, client) } },
                    )
                    NearbyScreen(nearby)
                }
            }
        }
    }
}
