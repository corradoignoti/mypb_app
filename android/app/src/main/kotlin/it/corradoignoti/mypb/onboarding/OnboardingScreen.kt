package it.corradoignoti.mypb.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.corradoignoti.mypb.R

private data class Feature(@DrawableRes val icon: Int, val title: String, val text: String)

private val features = listOf(
    Feature(
        R.drawable.ic_local_gas_station,
        "Prezzi ufficiali",
        "I prezzi comunicati dai gestori al Ministero delle Imprese e del Made in Italy, aggiornati ogni giorno.",
    ),
    Feature(
        R.drawable.ic_sell,
        "Il più economico in zona",
        "Sulla mappa trovi i distributori attorno a te, con il più economico in evidenza. Tocca «Elenco», in basso, per vederli in ordine di prezzo.",
    ),
    Feature(
        R.drawable.ic_ev_station,
        "Colonnine di ricarica",
        "Scegli «Elettrico» per vedere le stazioni di ricarica attorno a te, dalla più vicina, con potenza e connettori.",
    ),
    Feature(
        R.drawable.ic_search,
        "Cerca dove vuoi",
        "Parti dalla tua posizione o tocca la posizione in alto per cercare un indirizzo. Accanto scegli il carburante, o Elettrico; raggio e ordinamento sono nei Filtri.",
    ),
    Feature(
        R.drawable.ic_directions,
        "Portami qui",
        "Tocca un distributore per vedere tutti i prezzi e partire con le indicazioni stradali.",
    ),
    Feature(
        R.drawable.ic_front_hand,
        // not "Nessun dato raccolto" as on iOS: by Play's definitions the app collects
        // location and search text (see docs/PlayStore.md, Data safety)
        "Niente account né tracciamento",
        "Gratuita, senza account, pubblicità o tracciamento. Carburante e raggio predefiniti si cambiano in Impostazioni.",
    ),
)

/**
 * "Benvenuto in MyPB": what the app does and how to use it (iOS
 * `OnboardingView`). Shown before anything else on first launch (so before
 * the location prompt), and again from Impostazioni.
 */
@Composable
fun OnboardingScreen(announcesLocationRequest: Boolean, onContinue: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 560.dp).padding(top = 48.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AppIcon()
                        Text(
                            "Benvenuto in MyPB",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "Trova il distributore più conveniente vicino a te.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        features.forEach { FeatureRow(it) }
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (announcesLocationRequest) {
                    Text(
                        "Ora MyPB ti chiederà di usare la posizione, solo mentre usi l'app. Se preferisci, puoi rifiutare e cercare un indirizzo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Button(onClick = onContinue, modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().height(56.dp)) {
                    Text("Continua", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** The launcher icon's two layers, as on the home screen. */
@Composable
private fun AppIcon() {
    Box(Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
        // adaptive layers are 108dp of which launchers show the middle 72: crop the margins the same way
        Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(144.dp))
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(144.dp))
    }
}

@Composable
private fun FeatureRow(feature: Feature) {
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(feature.icon), null, Modifier.size(32.dp).width(44.dp), tint = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(feature.title, style = MaterialTheme.typography.titleMedium)
            Text(feature.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
