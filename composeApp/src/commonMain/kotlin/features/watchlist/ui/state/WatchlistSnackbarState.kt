package features.watchlist.ui.state

import common.domain.models.util.SnackbarState
import features.watchlist.ui.model.WatchlistItemAction

data class WatchlistSnackbarState(
    val listId: Int? = null,
    val itemAction: WatchlistItemAction = WatchlistItemAction.ITEM_REMOVED,
    val itemCount: Int = 1,
    // Makes two equal actions in a row different, so that the snackbar restarts.
    val eventId: Int = 0
) : SnackbarState()
