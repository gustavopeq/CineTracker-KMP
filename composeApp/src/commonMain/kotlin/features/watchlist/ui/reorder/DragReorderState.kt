package features.watchlist.ui.reorder

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import common.domain.models.content.GenericContent

internal val GenericContent.reorderKey: String get() = "${id}_$mediaType"

/** How far, in pixels, the finger has to go back before the drag counts as going the other way. */
private const val TURN_DISTANCE = 24f

/** The rows while they can be dragged, and where the dragged one is. */
internal class DragReorderState(private val listState: LazyListState) {
    var rows by mutableStateOf<List<GenericContent>>(emptyList())
        private set
    var draggingKey by mutableStateOf<String?>(null)
        private set

    /** How far the dragged row is from its place in the list, in pixels. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** Positive while the finger heads down. [offset] cannot tell, because it changes on every swap. */
    private var heading = 0f
    private var latest = emptyList<GenericContent>()
    private var rowsAtStart = emptyList<GenericContent>()

    fun show(items: List<GenericContent>) {
        latest = items
        if (draggingKey == null) rows = items
    }

    fun start(key: String) {
        rowsAtStart = rows
        offset = 0f
        heading = 0f
        draggingKey = key
    }

    fun dragBy(delta: Float) {
        offset += delta
        heading = (heading + delta).coerceIn(-TURN_DISTANCE, TURN_DISTANCE)
        moveToRowUnderDrag()
    }

    /** Ends the drag and returns the new order, or null if nothing moved. */
    fun drop(): List<GenericContent>? {
        if (draggingKey == null) return null
        draggingKey = null
        offset = 0f
        val moved = rows.map { it.reorderKey } != rowsAtStart.map { it.reorderKey }
        if (!moved) rows = latest
        return rows.takeIf { moved }
    }

    fun cancel() {
        draggingKey = null
        offset = 0f
        rows = latest
    }

    /** How far the list should scroll now, because the dragged row is past its top or bottom. */
    fun edgeScroll(maxStep: Float): Float {
        val dragged = listState.layoutInfo.visibleItemsInfo.find { it.key == draggingKey } ?: return 0f
        val top = dragged.offset + offset
        val above = top - listState.layoutInfo.viewportStartOffset
        val below = top + dragged.size - listState.layoutInfo.viewportEndOffset
        return when {
            heading < 0 && above < 0 -> above.coerceAtLeast(-maxStep)
            heading > 0 && below > 0 -> below.coerceAtMost(maxStep)
            else -> 0f
        }
    }

    /** The list moved under the finger by [distance], so the row keeps its place on screen. */
    fun scrolled(distance: Float) {
        offset += distance
        moveToRowUnderDrag()
    }

    private fun moveToRowUnderDrag() {
        val key = draggingKey ?: return
        val visible = listState.layoutInfo.visibleItemsInfo
        val dragged = visible.find { it.key == key } ?: return
        val from = rows.indexOfFirst { it.reorderKey == key }
        // The layout has not caught up with the last move yet.
        if (from != dragged.index) return
        val center = dragged.offset + dragged.size / 2 + offset
        val target = visible.find { it.key != key && center >= it.offset && center < it.offset + it.size } ?: return
        offset += dragged.offset - target.offset
        move(from, target.index)
    }

    /** Moves a row while keeping the list where it is, and returns the new order. */
    fun move(from: Int, to: Int): List<GenericContent> {
        // LazyColumn follows the key of its first row, which would scroll away from this move.
        if (minOf(from, to) == listState.firstVisibleItemIndex) {
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
        rows = rows.toMutableList().apply { add(to, removeAt(from)) }
        return rows
    }
}
