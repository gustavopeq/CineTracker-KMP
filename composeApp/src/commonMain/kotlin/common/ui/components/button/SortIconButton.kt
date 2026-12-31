package common.ui.components.button

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.ic_sort
import cinetracker_kmp.composeapp.generated.resources.sort_by_header
import cinetracker_kmp.composeapp.generated.resources.watchlist_sort_options_header
import common.ui.MainViewModel
import common.util.UiConstants.BROWSE_SORT_ICON_SIZE
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun SortIconButton(mainViewModel: MainViewModel, isWatchlistScreen: Boolean, displaySortScreen: (Boolean) -> Unit) {
    val watchlistSortSelected by mainViewModel.watchlistSort.collectAsState()

    val isWatchlistSortActive = watchlistSortSelected.mediaType != null ||
        watchlistSortSelected.sortOption != null

    val iconColor = if (isWatchlistScreen && isWatchlistSortActive) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    IconButton(
        onClick = { displaySortScreen(true) }
    ) {
        Icon(
            modifier = Modifier.size(BROWSE_SORT_ICON_SIZE.dp),
            painter = painterResource(resource = Res.drawable.ic_sort),
            tint = iconColor,
            contentDescription = stringResource(
                resource = if (isWatchlistScreen) {
                    Res.string.watchlist_sort_options_header
                } else {
                    Res.string.sort_by_header
                }
            )
        )
    }
}
