package features.watchlist.ui.reorder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.ic_drag_handle
import cinetracker_kmp.composeapp.generated.resources.move_down
import cinetracker_kmp.composeapp.generated.resources.move_title
import cinetracker_kmp.composeapp.generated.resources.move_to_bottom
import cinetracker_kmp.composeapp.generated.resources.move_to_top
import cinetracker_kmp.composeapp.generated.resources.move_up
import common.domain.models.content.GenericContent
import common.ui.MainViewModel
import common.ui.components.NetworkImage
import common.ui.components.popup.GenericPopupMenu
import common.ui.components.popup.PopupMenuItem
import common.ui.theme.MainBarGreyColor
import common.util.Constants.BASE_500_IMAGE_URL
import common.util.UiConstants.DEFAULT_PADDING
import common.util.UiConstants.SMALL_MARGIN
import common.util.UiConstants.SMALL_PADDING
import common.util.platform.AppHaptics
import features.watchlist.ui.EmptyListMessage
import features.watchlist.ui.components.CreateListBottomSheet
import features.watchlist.ui.components.DeleteListDialog
import features.watchlist.ui.components.WatchlistTabItem
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val ROW_HEIGHT = 72
private const val POSTER_WIDTH = 40
private const val POSTER_HEIGHT = 60
private const val HANDLE_SIZE = 48

/** The "Edit list" page. The header stays outside the lazy list, whose indexes are the draggable rows. */
@Composable
fun ReorderScreen(listId: Int, onBack: () -> Unit) {
    val viewModel = koinViewModel<ReorderViewModel> { parametersOf(listId) }
    // The app-wide instance: koinViewModel() would tie it to this screen and clear it on back.
    val mainViewModel = koinInject<MainViewModel>()
    val items by viewModel.items.collectAsState()
    val list by viewModel.list.collectAsState()
    val isDeleted by viewModel.isDeleted.collectAsState()
    val customList = list as? WatchlistTabItem.CustomTab
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isDeleted) { if (isDeleted) onBack() }

    val name = list?.let { it.tabResId?.let { id -> stringResource(id) } ?: it.tabName }.orEmpty()
    Column(modifier = Modifier.fillMaxSize()) {
        EditListHeader(
            name = name,
            items = items.orEmpty(),
            onBack = onBack,
            onRename = customList?.let { { mainViewModel.openRenameList(it.listId, name) } },
            onDelete = customList?.let { { confirmDelete = true } }
        )
        // Null until the list is loaded, so the empty message does not flash.
        items?.let { titles ->
            if (titles.isEmpty()) {
                EmptyListMessage()
            } else {
                if (titles.size > 1) OrderSectionHeader()
                ReorderList(
                    items = titles,
                    onReorder = { order ->
                        viewModel.save(order)
                        mainViewModel.onListReordered()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (confirmDelete) {
        DeleteListDialog(
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
    // The rename sheet; the one on the main screen is not there while this page is shown.
    CreateListBottomSheet(mainViewModel = mainViewModel)
}

@Composable
private fun ReorderList(items: List<GenericContent>, onReorder: (List<GenericContent>) -> Unit, modifier: Modifier) {
    val listState = rememberLazyListState()
    val drag = remember(listState) { DragReorderState(listState) }
    val currentOnReorder by rememberUpdatedState(onReorder)

    LaunchedEffect(items) { drag.show(items) }

    DragAutoScroll(drag, listState)

    val move: (Int, Int) -> Unit = { from, to -> currentOnReorder(drag.move(from, to)) }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(all = SMALL_MARGIN.dp),
        verticalArrangement = Arrangement.spacedBy(SMALL_PADDING.dp)
    ) {
        itemsIndexed(drag.rows, key = { _, item -> item.reorderKey }) { index, item ->
            val key = item.reorderKey
            val isDragged = drag.draggingKey == key
            ReorderRow(
                item = item,
                moves = movesFor(index, drag.rows.lastIndex) { to -> move(index, to) },
                showHandle = drag.rows.size > 1,
                modifier = if (isDragged) {
                    Modifier.zIndex(1f).graphicsLayer {
                        translationY = drag.offset
                        shadowElevation = 8.dp.toPx()
                    }
                } else {
                    Modifier.animateItem()
                },
                dragModifier = Modifier.pointerInput(key) {
                    detectDragGestures(
                        onDragStart = {
                            AppHaptics.light()
                            drag.start(key)
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            drag.dragBy(amount.y)
                        },
                        onDragEnd = { drag.drop()?.let { currentOnReorder(it) } },
                        onDragCancel = { drag.cancel() }
                    )
                }
            )
        }
    }
}

/** The moves possible from [index], for the handle menu and for screen readers. */
@Composable
private fun movesFor(index: Int, lastIndex: Int, moveTo: (Int) -> Unit): List<PopupMenuItem> {
    val top = stringResource(Res.string.move_to_top)
    val up = stringResource(Res.string.move_up)
    val down = stringResource(Res.string.move_down)
    val bottom = stringResource(Res.string.move_to_bottom)
    return buildList {
        if (index > 0) {
            add(PopupMenuItem(top) { moveTo(0) })
            add(PopupMenuItem(up) { moveTo(index - 1) })
        }
        if (index < lastIndex) {
            add(PopupMenuItem(down) { moveTo(index + 1) })
            add(PopupMenuItem(bottom) { moveTo(lastIndex) })
        }
    }
}

@Composable
private fun ReorderRow(
    item: GenericContent,
    moves: List<PopupMenuItem>,
    showHandle: Boolean,
    modifier: Modifier,
    dragModifier: Modifier
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT.dp)
            .clip(RoundedCornerShape(SMALL_PADDING.dp))
            .background(MainBarGreyColor)
            .semantics(mergeDescendants = true) {
                customActions = moves.map { move ->
                    CustomAccessibilityAction(move.title) {
                        move.onClick()
                        true
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        NetworkImage(
            imageUrl = BASE_500_IMAGE_URL + item.posterPath,
            widthDp = POSTER_WIDTH.dp,
            heightDp = POSTER_HEIGHT.dp,
            modifier = Modifier.padding(start = SMALL_PADDING.dp)
        )
        Text(
            text = item.name,
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = DEFAULT_PADDING.dp)
        )
        // A single title has nowhere to go.
        if (showHandle) {
            Box(
                modifier = Modifier
                    .size(HANDLE_SIZE.dp)
                    .then(dragModifier)
                    .clickable { showMenu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_drag_handle),
                    contentDescription = stringResource(Res.string.move_title, item.name),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                GenericPopupMenu(
                    showMenu = showMenu,
                    backgroundColor = MaterialTheme.colorScheme.primary,
                    onDismissRequest = { showMenu = false },
                    menuItems = moves
                )
            }
        }
    }
}
