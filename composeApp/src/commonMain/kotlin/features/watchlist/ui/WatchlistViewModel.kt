package features.watchlist.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import common.domain.models.content.GenericContent
import common.domain.models.util.DataLoadStatus
import common.domain.models.util.MediaType
import common.ui.WatchlistSort
import features.watchlist.domain.WatchlistInteractor
import features.watchlist.events.WatchlistEvent
import features.watchlist.ui.components.WatchlistTabItem
import features.watchlist.ui.model.WatchlistItemAction
import features.watchlist.ui.state.WatchlistSnackbarState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class WatchlistViewModel(private val watchlistInteractor: WatchlistInteractor) : ViewModel() {

    private val _loadState: MutableStateFlow<DataLoadStatus> = MutableStateFlow(DataLoadStatus.Empty)
    val loadState: StateFlow<DataLoadStatus> get() = _loadState

    private val _allLists = MutableStateFlow(listOf<WatchlistTabItem>())
    val allLists: StateFlow<List<WatchlistTabItem>> get() = _allLists

    private val _listContent = MutableStateFlow<List<GenericContent>>(emptyList())
    val listContent: StateFlow<List<GenericContent>> get() = _listContent

    val selectedList = mutableStateOf(1)

    private val sortType: MutableState<WatchlistSort> = mutableStateOf(WatchlistSort())

    private val _snackbarState: MutableState<WatchlistSnackbarState> = mutableStateOf(WatchlistSnackbarState())
    val snackbarState: MutableState<WatchlistSnackbarState> get() = _snackbarState
    private var lastItemAction: WatchlistItemAction? = null
    private var lastEventId = 0
    private val itemActionMutex = Mutex()

    private var _selectedTabIndex = MutableStateFlow(0)
    val selectedTabIndex: StateFlow<Int> get() = _selectedTabIndex

    private var listContentJob: Job? = null

    init {
        collectAllLists()
    }

    fun onEvent(event: WatchlistEvent) {
        when (event) {
            is WatchlistEvent.RemoveItem -> removeListItem(event.contentId, event.mediaType)
            is WatchlistEvent.SelectList -> updateSelectedTab(event.tabItem)
            is WatchlistEvent.UpdateSortType -> sortType.value = event.watchlistSort
            is WatchlistEvent.UpdateItemListId -> {
                updateItemListId(event.contentId, event.mediaType, event.listId)
            }
            is WatchlistEvent.OnSnackbarDismiss -> snackbarDismiss()
            is WatchlistEvent.UndoItemAction -> undoItemRemoved()
            is WatchlistEvent.Reorder -> reorderList(event.order)
        }
    }

    private fun collectAllLists() {
        viewModelScope.launch(Dispatchers.IO) {
            watchlistInteractor.getAllLists().collectLatest { lists ->
                val selected = lists.find {
                    it.listId == selectedList.value && it != WatchlistTabItem.AddNewTab
                }
                // The selected tab can move, or be gone: deleted here or on another phone.
                if (selected != null) _selectedTabIndex.value = selected.tabIndex
                _allLists.value = lists
                if (selected == null || _loadState.value == DataLoadStatus.Empty) {
                    updateSelectedTab(lists.firstOrNull())
                }
            }
        }
    }

    private fun collectListContent(listId: Int) {
        listContentJob?.cancel()
        listContentJob = viewModelScope.launch(Dispatchers.IO) {
            watchlistInteractor.getListContentWithRatings(listId).collectLatest { content ->
                _listContent.value = content
                if (_loadState.value != DataLoadStatus.Success) {
                    _loadState.value = DataLoadStatus.Success
                }
            }
        }
    }

    private fun removeListItem(contentId: Int, mediaType: MediaType) {
        val listId = selectedList.value
        viewModelScope.launch(Dispatchers.IO) {
            itemActionMutex.withLock {
                // Removals from one list share the visible snackbar, and its Undo restores them all.
                val current = _snackbarState.value
                val addToUndo = current.displaySnackbar.value &&
                    current.itemAction == WatchlistItemAction.ITEM_REMOVED &&
                    current.listId == listId
                val removed = watchlistInteractor.removeContentFromDatabase(
                    contentId = contentId,
                    mediaType = mediaType,
                    listId = listId,
                    addToUndo = addToUndo
                )
                if (removed) {
                    triggerSnackbar(
                        listId = listId,
                        itemAction = WatchlistItemAction.ITEM_REMOVED,
                        itemCount = if (addToUndo) current.itemCount + 1 else 1
                    )
                }
            }
        }
    }

    private fun updateItemListId(contentId: Int, mediaType: MediaType, listId: Int) {
        val currentListId = selectedList.value
        viewModelScope.launch(Dispatchers.IO) {
            itemActionMutex.withLock {
                watchlistInteractor.moveItemToList(
                    contentId = contentId,
                    mediaType = mediaType,
                    currentListId = currentListId,
                    newListId = listId
                )
                triggerSnackbar(listId = listId, itemAction = WatchlistItemAction.ITEM_MOVED)
            }
        }
    }

    private fun triggerSnackbar(listId: Int, itemAction: WatchlistItemAction, itemCount: Int = 1) {
        _snackbarState.value = WatchlistSnackbarState(
            listId = listId,
            itemAction = itemAction,
            itemCount = itemCount,
            eventId = ++lastEventId
        ).apply { setSnackbarVisible() }
        lastItemAction = itemAction
    }

    private fun undoItemRemoved() {
        viewModelScope.launch(Dispatchers.IO) {
            itemActionMutex.withLock {
                lastItemAction?.let { action ->
                    if (action == WatchlistItemAction.ITEM_REMOVED) {
                        watchlistInteractor.undoItemRemoved()
                    } else {
                        watchlistInteractor.undoMovedItem()
                    }
                }
            }
        }
    }

    private fun snackbarDismiss() {
        _snackbarState.value = WatchlistSnackbarState()
    }

    private fun updateSelectedTab(tabItem: WatchlistTabItem?) {
        if (tabItem != null) {
            selectedList.value = tabItem.listId
            _selectedTabIndex.value = tabItem.tabIndex
            collectListContent(tabItem.listId)
        }
    }

    /** Shows [order] at once, so the dropped row does not jump back while it is saved. */
    private fun reorderList(order: List<GenericContent>) {
        val listId = selectedList.value
        _listContent.value = order
        viewModelScope.launch(Dispatchers.IO) {
            // Leaving the screen right after a drop must not lose it.
            withContext(NonCancellable) {
                itemActionMutex.withLock { watchlistInteractor.reorderList(listId, order) }
            }
        }
    }
}
