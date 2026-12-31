package features.browse.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import common.domain.models.content.GenericContent
import common.domain.models.util.ContentListType
import common.domain.models.util.MediaType
import common.domain.models.util.SortTypeItem
import features.browse.domain.BrowseInteractor
import features.browse.events.BrowseEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class BrowseViewModel(private val interactor: BrowseInteractor) : ViewModel() {

    private val _moviePager: MutableStateFlow<PagingData<GenericContent>> = MutableStateFlow(
        PagingData.empty()
    )
    val moviePager: StateFlow<PagingData<GenericContent>> get() = _moviePager

    private val _showPager: MutableStateFlow<PagingData<GenericContent>> = MutableStateFlow(
        PagingData.empty()
    )
    val showPager: StateFlow<PagingData<GenericContent>> get() = _showPager

    /** Sort type and language of the list each pager holds. */
    private var movieListLoaded: Pair<ContentListType, String>? = null
    private var showListLoaded: Pair<ContentListType, String>? = null
    private var moviePagerJob: Job? = null
    private var showPagerJob: Job? = null

    private val mediaTypeSelected = MutableStateFlow(MediaType.MOVIE)

    fun onEvent(event: BrowseEvent) {
        when (event) {
            is BrowseEvent.UpdateSortType -> updateSortType(event.movieListType, event.mediaType)
            is BrowseEvent.UpdateMediaType -> updateMediaType(event.mediaType)
            is BrowseEvent.OnError -> resetBrowse()
        }
    }

    private fun updateSortType(sortTypeItem: SortTypeItem, mediaType: MediaType) {
        val loaded = when (mediaType) {
            MediaType.MOVIE -> movieListLoaded
            MediaType.SHOW -> showListLoaded
            else -> return
        }
        val requested = sortTypeItem.listType to interactor.getAppLanguage()
        if (requested == loaded) return

        val job = viewModelScope.launch {
            interactor.getMediaContentListPager(
                sortTypeItem.listType,
                mediaType
            )
                .distinctUntilChanged()
                .cachedIn(viewModelScope)
                .collect {
                    when (mediaType) {
                        MediaType.MOVIE -> {
                            movieListLoaded = requested
                            _moviePager.value = it
                        }
                        MediaType.SHOW -> {
                            showListLoaded = requested
                            _showPager.value = it
                        }
                        else -> {}
                    }
                }
        }
        if (mediaType == MediaType.MOVIE) {
            moviePagerJob?.cancel()
            moviePagerJob = job
        } else {
            showPagerJob?.cancel()
            showPagerJob = job
        }
    }

    private fun updateMediaType(mediaType: MediaType) {
        mediaTypeSelected.value = mediaType
    }

    private fun resetBrowse() {
        movieListLoaded = null
        showListLoaded = null
        _moviePager.value = PagingData.empty()
        _showPager.value = PagingData.empty()
    }
}
