package common.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import auth.model.AuthState
import auth.repository.AuthRepository
import auth.service.SyncNotice
import auth.service.SyncService
import common.domain.models.util.MediaType
import common.domain.models.util.SortTypeItem
import common.util.platform.AppNotifications
import database.repository.DatabaseRepository
import database.repository.SettingsRepository
import features.watchlist.ui.model.WatchlistRatingSort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WatchlistSort(val mediaType: MediaType? = null, val ratingSort: WatchlistRatingSort? = null)

class MainViewModel(
    private val databaseRepository: DatabaseRepository,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val syncService: SyncService
) : ViewModel() {

    private val _hasSeenOnboarding = MutableStateFlow<Boolean?>(null)
    val hasSeenOnboarding: StateFlow<Boolean?> get() = _hasSeenOnboarding

    private val _shouldShowNotificationDialog = MutableStateFlow(false)
    val shouldShowNotificationDialog: StateFlow<Boolean> get() = _shouldShowNotificationDialog

    val authState: StateFlow<AuthState> = authRepository.authState
    val syncNotice: StateFlow<SyncNotice?> = syncService.notice

    private val _shouldShowAnnouncement = MutableStateFlow(false)
    val shouldShowAnnouncement: StateFlow<Boolean> = _shouldShowAnnouncement.asStateFlow()

    private val _pendingAuthNavigation = MutableStateFlow(false)
    val pendingAuthNavigation: StateFlow<Boolean> = _pendingAuthNavigation.asStateFlow()

    init {
        _hasSeenOnboarding.value = settingsRepository.hasCompletedOnboarding()
        _shouldShowNotificationDialog.value = !settingsRepository.areEngagementRemindersEnabled()
        authRepository.restoreSession()
        if (authRepository.authState.value is AuthState.LoggedIn) {
            viewModelScope.launch { authRepository.fetchAndApplyPreferences() }
        }
        if (settingsRepository.hasCompletedOnboarding() &&
            !settingsRepository.hasSeenAccountAnnouncement() &&
            authRepository.authState.value is AuthState.LoggedOut
        ) {
            _shouldShowAnnouncement.value = true
        }
    }

    fun onAppForegrounded() = syncService.retryPending()

    fun onRetryBackup() {
        viewModelScope.launch { syncService.sync() }
    }

    fun onSyncNoticeShown() = syncService.noticeShown()

    fun updateOnboardingUiState() {
        _hasSeenOnboarding.value = true
        _pendingAuthNavigation.value = true
    }

    fun enableEngagementReminders() {
        settingsRepository.setEngagementRemindersEnabled(true)
        AppNotifications.scheduleEngagementReminders()
        _shouldShowNotificationDialog.value = false
    }

    fun skipEngagementReminders() {
        _shouldShowNotificationDialog.value = false
    }

    private val _movieSortType = MutableStateFlow<SortTypeItem>(SortTypeItem.NowPlaying)
    val movieSortType: StateFlow<SortTypeItem> get() = _movieSortType

    private val _showSortType = MutableStateFlow<SortTypeItem>(SortTypeItem.AiringToday)
    val showSortType: StateFlow<SortTypeItem> get() = _showSortType

    private val _currentMediaTypeSelected = MutableStateFlow(MediaType.MOVIE)
    val currentMediaTypeSelected: StateFlow<MediaType> get() = _currentMediaTypeSelected

    private val _watchlistSort = MutableStateFlow(WatchlistSort())
    val watchlistSort: StateFlow<WatchlistSort> get() = _watchlistSort

    /* Create New List  */
    private val _displayCreateNewList = MutableStateFlow(false)
    val displayCreateNewList: StateFlow<Boolean> get() = _displayCreateNewList

    private val _newListTextFieldValue = mutableStateOf(TextFieldValue())
    val newListTextFieldValue: MutableState<TextFieldValue> get() = _newListTextFieldValue

    private val _isDuplicatedListName = MutableStateFlow(false)
    val isDuplicatedListName: StateFlow<Boolean> get() = _isDuplicatedListName

    fun updateSortType(sortTypeItem: SortTypeItem) {
        when (_currentMediaTypeSelected.value) {
            MediaType.MOVIE -> _movieSortType.value = sortTypeItem
            MediaType.SHOW -> _showSortType.value = sortTypeItem
            else -> {}
        }
    }

    fun updateMediaType(mediaType: MediaType) {
        _currentMediaTypeSelected.value = mediaType
    }

    fun updateWatchlistSort(mediaType: MediaType?) {
        _watchlistSort.value = _watchlistSort.value.copy(mediaType = mediaType)
    }

    fun updateWatchlistRatingSort(ratingSort: WatchlistRatingSort?) {
        _watchlistSort.value = _watchlistSort.value.copy(ratingSort = ratingSort)
    }

    fun updateDisplayCreateNewList(open: Boolean) {
        _newListTextFieldValue.value = TextFieldValue()
        _isDuplicatedListName.value = false
        _displayCreateNewList.value = open
    }

    fun updateCreateNewListTextField(value: TextFieldValue) {
        _newListTextFieldValue.value = value
        if (_isDuplicatedListName.value) {
            _isDuplicatedListName.value = false
        }
    }

    suspend fun createNewList(closeSheet: suspend () -> Unit) {
        val listCreated = databaseRepository.addNewList(
            listName = _newListTextFieldValue.value.text
        )

        if (listCreated) {
            closeSheet()
        } else {
            _isDuplicatedListName.value = true
        }
    }

    fun onAnnouncementCreateAccount() {
        settingsRepository.setAccountAnnouncementSeen()
        _shouldShowAnnouncement.value = false
        _pendingAuthNavigation.value = true
    }

    fun onAnnouncementDismiss() {
        settingsRepository.setAccountAnnouncementSeen()
        _shouldShowAnnouncement.value = false
    }

    fun onAuthNavigationHandled() {
        _pendingAuthNavigation.value = false
    }
}
