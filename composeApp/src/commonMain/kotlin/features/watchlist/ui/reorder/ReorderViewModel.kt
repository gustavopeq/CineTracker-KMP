package features.watchlist.ui.reorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import common.domain.models.content.GenericContent
import features.watchlist.domain.WatchlistInteractor
import features.watchlist.ui.components.WatchlistTabItem
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Behind the "Edit list" page of one list. */
class ReorderViewModel(private val listId: Int, private val watchlistInteractor: WatchlistInteractor) : ViewModel() {

    private val _items = MutableStateFlow<List<GenericContent>?>(null)

    /** The whole list in "My order", whatever filter or sort the watchlist is showing. Null until loaded. */
    val items: StateFlow<List<GenericContent>?> = _items.asStateFlow()

    private val _list = MutableStateFlow<WatchlistTabItem?>(null)

    /** The list being edited, null until it is loaded. */
    val list: StateFlow<WatchlistTabItem?> = _list.asStateFlow()

    private val _isDeleted = MutableStateFlow(false)

    /** The list is gone, deleted here or on another phone, and the page has to close. */
    val isDeleted: StateFlow<Boolean> = _isDeleted.asStateFlow()

    private val saveMutex = Mutex()

    private val itemsJob = viewModelScope.launch {
        watchlistInteractor.getListContentWithRatings(listId).collect { _items.value = it }
    }

    init {
        viewModelScope.launch {
            watchlistInteractor.getAllLists().collect { lists ->
                val found = lists.find { it.listId == listId }
                // The last value stays, so the page does not change while it closes.
                if (found != null) _list.value = found else _isDeleted.value = true
            }
        }
    }

    /** Shows [order] at once and saves it. */
    fun save(order: List<GenericContent>) {
        _items.value = order
        viewModelScope.launch {
            // Leaving the screen right after a drop must not lose it.
            withContext(NonCancellable) {
                saveMutex.withLock { watchlistInteractor.reorderList(listId, order) }
            }
        }
    }

    fun delete() {
        // The page closes showing its titles, not "empty" while the rows are being removed.
        itemsJob.cancel()
        viewModelScope.launch {
            // After any reorder still being saved.
            withContext(NonCancellable) {
                saveMutex.withLock { watchlistInteractor.deleteList(listId) }
            }
        }
    }
}
