package features.watchlist.ui.reorder

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

private const val EDGE_SCROLL_STEP = 12

/** How long a card is held still before it lifts. Longer than a long press, so that scrolling does not grab it. */
private const val CARD_DRAG_HOLD_MILLIS = 700L

/** Scrolls the list while the dragged row is past its top or bottom edge. */
@Composable
internal fun DragAutoScroll(drag: DragReorderState, listState: LazyListState) {
    val maxStep = with(LocalDensity.current) { EDGE_SCROLL_STEP.dp.toPx() }
    LaunchedEffect(drag.draggingKey) {
        while (drag.draggingKey != null) {
            val step = drag.edgeScroll(maxStep)
            if (step != 0f) drag.scrolled(listState.scrollBy(step))
            withFrameNanos {}
        }
    }
}

/**
 * Press and hold, then drag vertically. Unlike `detectDragGesturesAfterLongPress`, events are taken before
 * the content sees them, so letting go does not also click what is under the finger.
 */
internal suspend fun PointerInputScope.detectVerticalDragAfterLongPress(
    onStart: () -> Boolean,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!awaitStillHold(down) || !onStart()) return@awaitEachGesture

        var finished = false
        try {
            while (!finished) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.find { it.id == down.id } ?: break
                // A gesture the system takes away arrives as a release that is already consumed.
                if (!change.pressed && change.isConsumed) break
                val delta = change.positionChange().y
                event.changes.forEach { it.consume() }
                if (change.pressed) {
                    onDrag(delta)
                } else {
                    finished = true
                    onDrop()
                }
            }
        } finally {
            // Also runs when the row leaves the screen, for example on a tab change.
            if (!finished) onCancel()
        }
    }
}

/**
 * True once [down] was held still for the hold time. Letting go, moving past touch slop or a scroll or swipe taking
 * the pointer ends it. A longer "touch and hold delay" set in the system wins.
 */
private suspend fun AwaitPointerEventScope.awaitStillHold(down: PointerInputChange): Boolean {
    val holdMillis = maxOf(CARD_DRAG_HOLD_MILLIS, viewConfiguration.longPressTimeoutMillis)
    // Null when the time runs out with the finger still there.
    return withTimeoutOrNull(holdMillis) {
        do {
            val change = awaitPointerEvent().changes.find { it.id == down.id }
            val isStill = change != null &&
                change.pressed &&
                !change.isConsumed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
            // A list or a swipe takes the pointer after the first pass.
            val isTaken = awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }
        } while (isStill && !isTaken)
    } == null
}
