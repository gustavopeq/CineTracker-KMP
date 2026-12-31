package features.watchlist.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.ic_delete
import common.ui.theme.PrimaryRedColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.painterResource

private val REVEAL_WIDTH = 80.dp

private enum class RevealValue { Closed, Open }

/**
 * Swiping only uncovers the remove button, [onRemoveClick] runs on its tap and never on a gesture.
 * Only the row with [isActive] may be off its closed position, any other row returns to it.
 */
@Composable
fun SwipeToRevealBox(
    isActive: Boolean,
    onActivate: () -> Unit,
    onDeactivate: () -> Unit,
    removeLabel: String,
    onRemoveClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    // Not saveable on purpose: a recycled or restored row must start closed.
    val state = remember(density) {
        AnchoredDraggableState(
            initialValue = RevealValue.Closed,
            anchors = DraggableAnchors {
                RevealValue.Closed at 0f
                RevealValue.Open at with(density) { -REVEAL_WIDTH.toPx() }
            }
        )
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isRevealed by remember(state) { derivedStateOf { state.offset != 0f } }
    val currentOnActivate by rememberUpdatedState(onActivate)
    val currentOnDeactivate by rememberUpdatedState(onDeactivate)

    LaunchedEffect(isDragged) {
        if (isDragged) currentOnActivate()
    }
    LaunchedEffect(state, isActive, state.settledValue) {
        if (isActive) {
            snapshotFlow { !isDragged && abs(state.offset) < 1f }.first { it }
            currentOnDeactivate()
        } else {
            state.animateTo(RevealValue.Closed)
        }
    }
    DisposableEffect(Unit) {
        onDispose { currentOnDeactivate() }
    }

    Box(
        modifier = Modifier.anchoredDraggable(
            state = state,
            orientation = Orientation.Horizontal,
            interactionSource = interactionSource
        )
    ) {
        if (isRevealed) {
            Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                Box(
                    modifier = Modifier
                        .width(REVEAL_WIDTH)
                        .fillMaxHeight()
                        .clip(CardDefaults.shape)
                        .background(PrimaryRedColor)
                        .clickable(enabled = isActive, role = Role.Button, onClick = onRemoveClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(resource = Res.drawable.ic_delete),
                        contentDescription = removeLabel,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
        Box(modifier = Modifier.offset { IntOffset(x = state.offset.roundToInt(), y = 0) }) {
            content()
        }
    }
}
