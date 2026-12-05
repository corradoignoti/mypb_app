package it.corradoignoti.mypb

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import it.corradoignoti.mypb.core.MyPBClient
import it.corradoignoti.mypb.core.MyPBException
import it.corradoignoti.mypb.core.MyPBFormat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                PlaceholderScreen()
            }
        }
    }
}

/** Phase 1 smoke screen: proves the app, the core module and the network work. */
@Composable
private fun PlaceholderScreen(client: MyPBClient = remember { MyPBClient() }) {
    var status by remember { mutableStateOf("Carico lo stato dei prezzi…") }
    LaunchedEffect(Unit) {
        status = try {
            val s = client.priceStatus()
            "Prezzi aggiornati al " + (s.lastCommunication?.let(MyPBFormat::dateTime) ?: "-")
        } catch (e: MyPBException) {
            e.message.orEmpty()
        }
    }
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("MyPB", style = MaterialTheme.typography.headlineLarge)
            Text(status, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
