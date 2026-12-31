package features.watchlist.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.empty_list_header
import cinetracker_kmp.composeapp.generated.resources.empty_list_message
import cinetracker_kmp.composeapp.generated.resources.empty_movie_list_message
import cinetracker_kmp.composeapp.generated.resources.empty_show_list_message
import cinetracker_kmp.composeapp.generated.resources.remove_option_popup_menu
import cinetracker_kmp.composeapp.generated.resources.snackbar_item_moved_to_list
import cinetracker_kmp.composeapp.generated.resources.snackbar_item_removed_from_list
import cinetracker_kmp.composeapp.generated.resources.snackbar_items_removed_from_list
import common.domain.models.content.GenericContent
import common.domain.models.util.DataLoadStatus
import common.domain.models.util.MediaType
import common.ui.MainViewModel
import common.ui.WatchlistSort
import common.ui.components.popup.ClassicSnackbar
import common.ui.components.tab.GenericTabDivider
import common.ui.components.tab.GenericTabRow
import common.util.UiConstants.DEFAULT_PADDING
import common.util.UiConstants.SMALL_MARGIN
import common.util.capitalized
import common.util.platform.AppHaptics
import features.watchlist.events.WatchlistEvent
import features.watchlist.ui.components.EditListButton
import features.watchlist.ui.components.WatchlistBodyPlaceholder
import features.watchlist.ui.components.WatchlistCard
import features.watchlist.ui.components.WatchlistTabItem
import features.watchlist.ui.model.DefaultLists
import features.watchlist.ui.model.DefaultLists.Companion.getListLocalizedName
import features.watchlist.ui.model.WatchlistItemAction
import features.watchlist.ui.model.WatchlistSortOption
import features.watchlist.ui.model.canDragToReorder
import features.watchlist.ui.reorder.DragAutoScroll
import features.watchlist.ui.reorder.DragReorderState
import features.watchlist.ui.reorder.detectVerticalDragAfterLongPress
import features.watchlist.ui.reorder.reorderKey
import features.watchlist.ui.state.WatchlistSnackbarState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val LIFTED_CARD_SCALE = 1.03f
private const val LIFTED_CARD_ELEVATION = 12

@Composable
fun Watchlist(goToDetails: (Int, MediaType, String) -> Unit, goToReorder: (Int) -> Unit, goToErrorScreen: () -> Unit) {
    Watchlist(
        viewModel = koinViewModel(),
        mainViewModel = koinViewModel(),
        goToDetails = goToDetails,
        goToReorder = goToReorder,
        goToErrorScreen = goToErrorScreen
    )
}

@Composable
private fun Watchlist(
    viewModel: WatchlistViewModel,
    mainViewModel: MainViewModel,
    goToDetails: (Int, MediaType, String) -> Unit,
    goToReorder: (Int) -> Unit,
    goToErrorScreen: () -> Unit
) {
    val loadState by viewModel.loadState.collectAsState()
    val allLists by viewModel.allLists.collectAsState()
    val listContent by viewModel.listContent.collectAsState()
    val selectedList by viewModel.selectedList
    val watchlistSort by mainViewModel.watchlistSort.collectAsState()
    val snackbarState by viewModel.snackbarState
    val snackbarHostState = remember { SnackbarHostState() }

    if (allLists.isNotEmpty()) {
        AllListsLoadedState(
            tabList = allLists,
            viewModel = viewModel,
            watchlistSort = watchlistSort,
            mainViewModel = mainViewModel,
            snackbarState = snackbarState,
            snackbarHostState = snackbarHostState,
            loadState = loadState,
            listContent = listContent,
            selectedList = selectedList,
            goToDetails = goToDetails,
            goToReorder = goToReorder,
            goToErrorScreen = goToErrorScreen
        )
    }
}

@Composable
private fun AllListsLoadedState(
    tabList: List<WatchlistTabItem>,
    viewModel: WatchlistViewModel,
    watchlistSort: WatchlistSort,
    mainViewModel: MainViewModel,
    snackbarState: WatchlistSnackbarState,
    snackbarHostState: SnackbarHostState,
    loadState: DataLoadStatus,
    listContent: List<GenericContent>,
    selectedList: Int,
    goToDetails: (Int, MediaType, String) -> Unit,
    goToReorder: (Int) -> Unit,
    goToErrorScreen: () -> Unit
) {
    val selectedTabIndex by viewModel.selectedTabIndex.collectAsState()
    val updateSelectedTab: (Int) -> Unit = { index ->
        if (tabList[index].listId == WatchlistTabItem.AddNewTab.listId) {
            mainViewModel.updateDisplayCreateNewList(true)
        } else {
            viewModel.onEvent(
                WatchlistEvent.SelectList(tabList[index])
            )
        }
    }

    val removeItem: (Int, MediaType) -> Unit = { contentId, mediaType ->
        viewModel.onEvent(
            WatchlistEvent.RemoveItem(contentId, mediaType)
        )
    }

    val moveItemToList: (Int, MediaType, Int) -> Unit = { contentId, mediaType, listId ->
        viewModel.onEvent(
            WatchlistEvent.UpdateItemListId(contentId, mediaType, listId)
        )
    }

    val reorder: (List<GenericContent>) -> Unit = { order ->
        viewModel.onEvent(WatchlistEvent.Reorder(order))
        mainViewModel.onListReordered()
    }

    LaunchedEffect(watchlistSort) {
        viewModel.onEvent(
            WatchlistEvent.UpdateSortType(watchlistSort)
        )
    }

    SnackbarLaunchedEffect(snackbarState, snackbarHostState, viewModel, tabList)

    ClassicSnackbar(
        snackbarHostState = snackbarHostState,
        onActionClick = {
            viewModel.onEvent(WatchlistEvent.UndoItemAction)
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            val selectedTab = tabList.find { it.listId == selectedList && it != WatchlistTabItem.AddNewTab }
            val customTab = selectedTab as? WatchlistTabItem.CustomTab
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    GenericTabRow(
                        // The index can be one frame ahead of a list that was just removed.
                        selectedTabIndex = selectedTabIndex.coerceIn(0, tabList.lastIndex),
                        tabList = tabList,
                        updateSelectedTab = { index, _ ->
                            updateSelectedTab(index)
                        },
                        onLongClick = { index ->
                            (tabList[index] as? WatchlistTabItem.CustomTab)?.let { tab ->
                                AppHaptics.heavy()
                                // Also selected, so that deleting it there falls back to the Watchlist.
                                viewModel.onEvent(WatchlistEvent.SelectList(tab))
                                goToReorder(tab.listId)
                            }
                        },
                        showDivider = false
                    )
                }
                // The default lists cannot be renamed or deleted, so there must be something to reorder.
                val hasOrder = loadState == DataLoadStatus.Success && listContent.size > 1
                if (selectedTab != null && (customTab != null || hasOrder)) {
                    EditListButton(
                        listName = selectedTab.tabResId?.let { stringResource(it) } ?: selectedTab.tabName.orEmpty(),
                        onClick = { goToReorder(selectedList) }
                    )
                }
            }
            GenericTabDivider()
            when (loadState) {
                DataLoadStatus.Empty -> {
                    // Display empty screen
                }

                DataLoadStatus.Loading -> {
                    WatchlistBodyPlaceholder()
                }

                DataLoadStatus.Success -> {
                    WatchlistBody(
                        contentList = listContent,
                        watchlistSort = watchlistSort,
                        selectedList = selectedList,
                        allLists = tabList,
                        goToDetails = goToDetails,
                        removeItem = removeItem,
                        moveItemToList = moveItemToList,
                        reorder = reorder
                    )
                }

                DataLoadStatus.Failed -> {
                    goToErrorScreen()
                }
            }
        }
    }
}

@Composable
private fun SnackbarLaunchedEffect(
    snackbarState: WatchlistSnackbarState,
    snackbarHostState: SnackbarHostState,
    viewModel: WatchlistViewModel,
    tabList: List<WatchlistTabItem>
) {
    // Leaving the screen cancels showSnackbar before it dismisses, which would bring back a stale Undo later.
    DisposableEffect(viewModel) {
        onDispose { viewModel.onEvent(WatchlistEvent.OnSnackbarDismiss) }
    }

    LaunchedEffect(snackbarState) {
        if (snackbarState.displaySnackbar.value) {
            val watchlistTabItem = tabList.find { it.listId == snackbarState.listId }
            val tabName = if (watchlistTabItem?.tabName.isNullOrEmpty()) {
                getString(
                    getListLocalizedName(DefaultLists.getListById(snackbarState.listId ?: 0))
                )
            } else {
                watchlistTabItem?.tabName
            }

            tabName?.let {
                val message = when {
                    snackbarState.itemAction == WatchlistItemAction.ITEM_MOVED -> getString(
                        Res.string.snackbar_item_moved_to_list,
                        it.capitalized()
                    )
                    snackbarState.itemCount > 1 -> getString(
                        Res.string.snackbar_items_removed_from_list,
                        snackbarState.itemCount,
                        it.capitalized()
                    )
                    else -> getString(
                        Res.string.snackbar_item_removed_from_list,
                        it.capitalized()
                    )
                }
                snackbarHostState.showSnackbar(message)
                // A newer action may already own the snackbar.
                if (viewModel.snackbarState.value == snackbarState) {
                    viewModel.onEvent(WatchlistEvent.OnSnackbarDismiss)
                }
            }
        }
    }
}

@Composable
private fun WatchlistBody(
    contentList: List<GenericContent>,
    watchlistSort: WatchlistSort,
    selectedList: Int,
    allLists: List<WatchlistTabItem>,
    goToDetails: (Int, MediaType, String) -> Unit,
    removeItem: (Int, MediaType) -> Unit,
    moveItemToList: (Int, MediaType, Int) -> Unit,
    reorder: (List<GenericContent>) -> Unit
) {
    if (contentList.isNotEmpty()) {
        WatchlistContentLazyList(
            watchlistSort = watchlistSort,
            contentList = contentList,
            selectedList = selectedList,
            allLists = allLists,
            goToDetails = goToDetails,
            removeItem = removeItem,
            moveItemToList = moveItemToList,
            reorder = reorder
        )
    } else {
        EmptyListMessage()
    }
}

@Composable
private fun WatchlistContentLazyList(
    watchlistSort: WatchlistSort,
    contentList: List<GenericContent>,
    selectedList: Int,
    allLists: List<WatchlistTabItem>,
    goToDetails: (Int, MediaType, String) -> Unit,
    removeItem: (Int, MediaType) -> Unit,
    moveItemToList: (Int, MediaType, Int) -> Unit,
    reorder: (List<GenericContent>) -> Unit
) {
    val sortedItems = remember(contentList, watchlistSort) {
        val filteredItems = if (watchlistSort.mediaType != null) {
            contentList.filter { it.mediaType == watchlistSort.mediaType }
        } else {
            contentList
        }

        when (watchlistSort.sortOption) {
            WatchlistSortOption.RecentlyAdded -> filteredItems.sortedByDescending { it.addedAt }
            WatchlistSortOption.PublicRating -> filteredItems.sortedByDescending { it.rating }
            WatchlistSortOption.PersonalRating -> filteredItems.sortedByDescending { it.personalRating ?: 0f }
            null -> filteredItems
        }
    }

    val listState = rememberLazyListState()
    // The only row allowed to be swiped open. Starts over when the tab or the sort changes.
    val activeRow = remember(selectedList, watchlistSort) { mutableStateOf<String?>(null) }
    var activeRowKey by activeRow

    // Also watches the row, to catch one that is swiped while the list is still moving.
    LaunchedEffect(activeRow, listState) {
        snapshotFlow { activeRow.value.takeIf { listState.isScrollInProgress } }.collect {
            if (it != null) activeRow.value = null
        }
    }

    val drag = remember(listState) { DragReorderState(listState) }
    val canDrag = remember(watchlistSort, contentList, sortedItems) {
        canDragToReorder(watchlistSort, contentList, sortedItems)
    }
    val selectedTab = allLists.find { it.listId == selectedList }
    val listName = selectedTab?.tabResId?.let { stringResource(resource = it) } ?: selectedTab?.tabName
    val removeLabel = stringResource(
        resource = Res.string.remove_option_popup_menu,
        listName.orEmpty().capitalized()
    )
    val currentItems by rememberUpdatedState(sortedItems)
    val currentReorder by rememberUpdatedState(reorder)
    val cardShape = CardDefaults.shape
    DragAutoScroll(drag, listState)

    if (sortedItems.isNotEmpty()) {
        // Rows are keyed, so the list would follow the old top row and leave a title that Undo put back off screen.
        DisposableEffect(sortedItems.size) {
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            onDispose {}
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(selectedList, watchlistSort) {
                    detectTapGestures { activeRowKey = null }
                },
            contentPadding = PaddingValues(all = SMALL_MARGIN.dp)
        ) {
            items(
                if (drag.draggingKey != null) drag.rows else sortedItems,
                key = { mediaInfo -> mediaInfo.reorderKey }
            ) { mediaInfo ->
                val rowKey = mediaInfo.reorderKey
                val isDragged = drag.draggingKey == rowKey
                val dragModifier = if (canDrag) {
                    Modifier.pointerInput(rowKey, selectedList, watchlistSort) {
                        detectVerticalDragAfterLongPress(
                            onStart = {
                                // One drag at a time.
                                if (drag.draggingKey != null) return@detectVerticalDragAfterLongPress false
                                activeRowKey = null
                                drag.show(currentItems)
                                drag.start(rowKey)
                                AppHaptics.heavy()
                                true
                            },
                            onDrag = { drag.dragBy(it) },
                            onDrop = { drag.drop()?.let { currentReorder(it) } },
                            onCancel = { drag.cancel() }
                        )
                    }
                } else {
                    Modifier
                }
                Column(
                    modifier = when {
                        isDragged -> Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset }
                        drag.draggingKey != null -> Modifier.animateItem()
                        else -> Modifier
                    }
                ) {
                    // The gesture comes before the scale, which would otherwise distort the finger's movement.
                    Box(
                        modifier = dragModifier.graphicsLayer {
                            if (isDragged) {
                                scaleX = LIFTED_CARD_SCALE
                                scaleY = LIFTED_CARD_SCALE
                                shadowElevation = LIFTED_CARD_ELEVATION.dp.toPx()
                                shape = cardShape
                            }
                        }
                    ) {
                        WatchlistCard(
                            title = mediaInfo.name,
                            rating = mediaInfo.rating,
                            personalRating = mediaInfo.personalRating,
                            posterUrl = mediaInfo.posterPath,
                            mediaType = mediaInfo.mediaType,
                            selectedList = selectedList,
                            allLists = allLists,
                            removeLabel = removeLabel,
                            isSwipeActive = activeRowKey == rowKey,
                            onSwipeActivate = { activeRowKey = rowKey },
                            onSwipeDeactivate = { if (activeRowKey == rowKey) activeRowKey = null },
                            onCardClick = {
                                if (activeRowKey != null) {
                                    activeRowKey = null
                                } else {
                                    goToDetails(mediaInfo.id, mediaInfo.mediaType, mediaInfo.posterPath)
                                }
                            },
                            onMoreOptionsClick = { activeRowKey = null },
                            onRemoveClick = {
                                removeItem(mediaInfo.id, mediaInfo.mediaType)
                            },
                            onMoveItemToList = { listId ->
                                moveItemToList(mediaInfo.id, mediaInfo.mediaType, listId)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(DEFAULT_PADDING.dp))
                }
            }
        }
    } else {
        EmptyListMessage(mediaType = watchlistSort.mediaType)
    }
}

@Composable
internal fun EmptyListMessage(mediaType: MediaType? = null) {
    val messageText = when (mediaType) {
        MediaType.MOVIE -> stringResource(resource = Res.string.empty_movie_list_message)
        MediaType.SHOW -> stringResource(resource = Res.string.empty_show_list_message)
        else -> stringResource(resource = Res.string.empty_list_message)
    }
    Column(
        modifier = Modifier
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.weight(0.3f))
        Text(
            text = stringResource(resource = Res.string.empty_list_header),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = messageText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.weight(0.7f))
    }
}
