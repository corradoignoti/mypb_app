package it.corradoignoti.mypb.nearby

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import it.corradoignoti.mypb.core.MyPBFormat
import it.corradoignoti.mypb.core.NearbySearchResult
import it.corradoignoti.mypb.core.SortMode
import it.corradoignoti.mypb.core.Station
import it.corradoignoti.mypb.shared.HighlightedStationCard
import it.corradoignoti.mypb.shared.PriceStatusFooter
import it.corradoignoti.mypb.shared.StationRow
import it.corradoignoti.mypb.shared.StatusSource
import it.corradoignoti.mypb.shared.showsPower
import it.corradoignoti.mypb.ui.Cheapest

/** The search as a list: the cheapest (or nearest, for Elettrico) on top, then every result in order. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationList(
    result: NearbySearchResult,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpen: (Station) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val highlighted = result.highlighted
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = contentPadding.calculateTopPadding()),
            )
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            if (highlighted != null) {
                item(key = "highlighted") {
                    Card(
                        onClick = { onOpen(highlighted.item.station) },
                        colors = CardDefaults.cardColors(containerColor = Cheapest.container()),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        HighlightedStationCard(highlighted.kind, highlighted.rank, highlighted.item, Modifier.padding(16.dp))
                    }
                }
            }
            item(key = "header") {
                Text(
                    headerText(result),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            itemsIndexed(result.results, key = { _, item -> item.id }) { index, item ->
                StationRow(
                    rank = index + 1,
                    item = item,
                    showsPrice = result.sort == SortMode.PRICE,
                    showsPower = result.showsPower,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(item.station) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
                if (index < result.results.lastIndex) HorizontalDivider(Modifier.padding(start = 54.dp))
            }
            item(key = "footer") {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp)) {
                    PriceStatusFooter(source = if (result.showsPower) StatusSource.CHARGING else StatusSource.FUELS)
                }
            }
        }
    }
}

private fun headerText(result: NearbySearchResult): String {
    val radius = MyPBFormat.number(result.radiusKm)
    return if (result.isTruncated && result.total != null) {
        "Primi ${result.count} di ${result.total} impianti entro $radius km"
    } else {
        "${result.count} impianti entro $radius km"
    }
}
