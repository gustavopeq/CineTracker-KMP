package features.watchlist.ui.model

import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.watchlist_sort_personal_rating
import cinetracker_kmp.composeapp.generated.resources.watchlist_sort_public_rating
import cinetracker_kmp.composeapp.generated.resources.watchlist_sort_recently_added
import common.domain.models.content.GenericContent
import common.ui.WatchlistSort
import org.jetbrains.compose.resources.StringResource

/** Ways to view a list other than its own order ("My order"), which is the default and is null. */
sealed class WatchlistSortOption(val titleRes: StringResource) {
    data object RecentlyAdded : WatchlistSortOption(
        titleRes = Res.string.watchlist_sort_recently_added
    )
    data object PublicRating : WatchlistSortOption(
        titleRes = Res.string.watchlist_sort_public_rating
    )
    data object PersonalRating : WatchlistSortOption(
        titleRes = Res.string.watchlist_sort_personal_rating
    )
}

/**
 * Dragging a card stores the rows on screen as "My order", so they must already be that whole order.
 * "Recently added" counts while it looks the same, and then switching to "My order" moves nothing.
 */
internal fun canDragToReorder(sort: WatchlistSort, saved: List<GenericContent>, shown: List<GenericContent>): Boolean =
    sort.mediaType == null &&
        (sort.sortOption == null || sort.sortOption == WatchlistSortOption.RecentlyAdded) &&
        shown.size > 1 &&
        shown == saved
