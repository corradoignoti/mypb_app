package it.corradoignoti.mypb.nearby

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.corradoignoti.mypb.core.ChargingPower
import it.corradoignoti.mypb.core.Fuel
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.SearchFilters
import it.corradoignoti.mypb.core.ServiceType
import it.corradoignoti.mypb.core.SortMode
import it.corradoignoti.mypb.core.SortOrder

/**
 * The web app's "Ricerca avanzata" (iOS `FiltersView`). Changes apply
 * immediately and last until the app quits; the saved defaults live in
 * Impostazioni and "Ripristina predefiniti" goes back to them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersSheet(
    filters: SearchFilters,
    defaults: SearchFilters,
    onChange: (SearchFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded), // opens fully, no half step
        )) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Filtri", style = MaterialTheme.typography.titleLarge)

            // Elettrico is always sorted by distance
            if (!filters.fuel.isElectric) {
                Choice(
                    label = "Ordina per",
                    options = listOf(SortMode.PRICE to "Prezzo", SortMode.ALPHABETICAL to "Alfabetico"),
                    selected = filters.sort,
                    onSelect = { onChange(filters.copy(sort = it)) },
                )
            }
            Choice(
                label = "Ordine",
                options = listOf(SortOrder.ASCENDING to "Crescente", SortOrder.DESCENDING to "Decrescente"),
                selected = filters.order,
                onSelect = { onChange(filters.copy(order = it)) },
            )
            // with Elettrico (no sort choice) too, so there is a way back to the fuels
            if (filters.sort == SortMode.PRICE || filters.fuel.isElectric) {
                Choice(
                    label = "Carburante",
                    options = Fuel.entries.map { it to it.displayName },
                    selected = filters.fuel,
                    onSelect = { onChange(filters.withFuel(it)) },
                )
            }
            Choice(
                label = "Raggio",
                options = SearchFilters.radiusChoices.map { it to "${MyPBFormat.number(it)} km" },
                selected = filters.radiusKm,
                onSelect = { onChange(filters.copy(radiusKm = it)) },
            )
            if (filters.fuel.isElectric) {
                Choice(
                    label = "Potenza",
                    options = listOf<Pair<ChargingPower?, String>>(null to "Tutte") +
                        ChargingPower.entries.map { it to it.displayName },
                    selected = filters.power,
                    onSelect = { onChange(filters.copy(power = it)) },
                )
            } else {
                Choice(
                    label = "Tipo",
                    options = listOf<Pair<ServiceType?, String>>(
                        null to "Tutti",
                        ServiceType.SELF_SERVICE to "Self",
                        ServiceType.ATTENDED to "Servito",
                    ),
                    selected = filters.service,
                    onSelect = { onChange(filters.copy(service = it)) },
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onChange(defaults) }, enabled = filters != defaults) {
                    Text("Ripristina predefiniti")
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss) { Text("Fine") }
            }
        }
    }
}

/** A labelled single-choice segmented row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, text) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    icon = {}, // no check mark: keeps five radius choices on one line
                    // five fuels fit only if "Elettrico" shrinks a little on narrow phones
                    label = {
                        Text(
                            text,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = LocalTextStyle.current.fontSize),
                        )
                    },
                )
            }
        }
    }
}
