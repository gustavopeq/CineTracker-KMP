package features.watchlist.ui

import common.domain.models.util.MediaType
import common.ui.WatchlistSort
import features.watchlist.ui.model.WatchlistSortOption
import features.watchlist.ui.model.canDragToReorder
import features.watchlist.util.fakeGenericContent
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class DragToReorderTest {

    private val saved = listOf(fakeGenericContent(id = 1), fakeGenericContent(id = 2))

    @Test
    fun `cards can be dragged in My order`() {
        assertTrue(canDragToReorder(WatchlistSort(), saved, saved))
    }

    @Test
    fun `Recently added allows dragging only while it matches My order`() {
        val sort = WatchlistSort(sortOption = WatchlistSortOption.RecentlyAdded)

        assertTrue(canDragToReorder(sort, saved, saved.toList()))
        assertFalse(canDragToReorder(sort, saved, saved.reversed()))
    }

    @Test
    fun `rating sorts and type filters do not allow dragging`() {
        listOf(
            WatchlistSort(sortOption = WatchlistSortOption.PublicRating),
            WatchlistSort(sortOption = WatchlistSortOption.PersonalRating),
            WatchlistSort(mediaType = MediaType.MOVIE),
            WatchlistSort(mediaType = MediaType.SHOW)
        ).forEach { sort -> assertFalse(canDragToReorder(sort, saved, saved), sort.toString()) }
    }

    @Test
    fun `a single title cannot be dragged`() {
        assertFalse(canDragToReorder(WatchlistSort(), saved.take(1), saved.take(1)))
    }
}
