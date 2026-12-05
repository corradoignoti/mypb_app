package it.corradoignoti.mypb.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.core.Fuel
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.SearchFilters
import it.corradoignoti.mypb.core.SearchPreferences
import it.corradoignoti.mypb.nearby.Choice

/** "Impostazioni": the saved search defaults, the presentation and Informazioni. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: SearchPreferences,
    onChange: (SearchPreferences) -> Unit,
    onShowOnboarding: () -> Unit,
    onShowInfo: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), "Indietro") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                "Ricerca predefinita",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Choice(
                    label = "Carburante",
                    options = Fuel.entries.map { it to it.displayName },
                    selected = preferences.fuel,
                    onSelect = { onChange(preferences.copy(fuel = it)) },
                )
                Choice(
                    label = "Raggio",
                    options = SearchFilters.radiusChoices.map { it to "${MyPBFormat.number(it)} km" },
                    selected = preferences.radiusKm,
                    onSelect = { onChange(preferences.copy(radiusKm = it)) },
                )
                Text(
                    "Ogni ricerca parte da questi valori all'apertura dell'app e quando tocchi «Ripristina predefiniti» nei Filtri. Le modifiche fatte in «Qui attorno» valgono fino alla chiusura dell'app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(Modifier.padding(top = 24.dp))
            LinkItem(R.drawable.ic_help, "Come si usa MyPB", onShowOnboarding)
            LinkItem(R.drawable.ic_info, "Informazioni", onShowInfo)
        }
    }
}

@Composable
internal fun LinkItem(@DrawableRes icon: Int, title: String, onClick: () -> Unit, supporting: String? = null) {
    ListItem(
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), null) },
        modifier = Modifier.clickable(onClick = onClick),
    ) { Text(title) }
}
