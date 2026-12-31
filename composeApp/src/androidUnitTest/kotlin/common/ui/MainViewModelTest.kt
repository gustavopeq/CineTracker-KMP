package common.ui

import androidx.compose.ui.text.input.TextFieldValue
import auth.model.AuthState
import auth.repository.AuthRepository
import auth.service.SyncService
import common.domain.models.util.MediaType
import common.domain.models.util.SortTypeItem
import common.util.platform.AppNotifications
import database.repository.DatabaseRepository
import database.repository.SettingsRepository
import features.settings.domain.SettingsInteractor
import features.watchlist.ui.model.WatchlistSortOption
import io.mockk.MockKAnnotations
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val databaseRepository: DatabaseRepository = mockk()
    private val settingsRepository: SettingsRepository = mockk {
        every { hasCompletedOnboarding() } returns true
        every { areEngagementRemindersEnabled() } returns false
        every { hasSeenAccountAnnouncement() } returns true
        every { setAccountAnnouncementSeen() } just runs
    }
    private val authRepository: AuthRepository = mockk(relaxUnitFun = true)
    private val syncService: SyncService = mockk(relaxed = true)
    private val settingsInteractor: SettingsInteractor = mockk {
        every { adoptSystemLanguage() } returns false
    }
    private val authStateFlow = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        Dispatchers.setMain(testDispatcher)
        every { authRepository.authState } returns authStateFlow
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun createViewModel() =
        MainViewModel(databaseRepository, settingsRepository, authRepository, syncService, settingsInteractor)

    // ── updateSortType ────────────────────────────────────────────────────────

    @Test
    fun `updateSortType sets movieSortType when media type is MOVIE`() {
        val viewModel = createViewModel()
        // default is MOVIE
        viewModel.updateSortType(SortTypeItem.TopRated)

        assertIs<SortTypeItem.TopRated>(viewModel.movieSortType.value)
    }

    @Test
    fun `updateSortType sets showSortType when media type is SHOW`() {
        val viewModel = createViewModel()
        viewModel.updateMediaType(MediaType.SHOW)
        viewModel.updateSortType(SortTypeItem.ShowTopRated)

        assertIs<SortTypeItem.ShowTopRated>(viewModel.showSortType.value)
    }

    @Test
    fun `updateSortType does nothing for PERSON media type`() {
        val viewModel = createViewModel()
        viewModel.updateMediaType(MediaType.PERSON)
        viewModel.updateSortType(SortTypeItem.Popular)

        // should remain at defaults
        assertIs<SortTypeItem.NowPlaying>(viewModel.movieSortType.value)
        assertIs<SortTypeItem.AiringToday>(viewModel.showSortType.value)
    }

    // ── saveList ──────────────────────────────────────────────────────────────

    private fun MainViewModel.type(name: String) = updateCreateNewListTextField(TextFieldValue(name))

    @Test
    fun `saveList creates the trimmed name and closes the sheet`() = runTest {
        coEvery { databaseRepository.addNewList(any()) } returns true
        val viewModel = createViewModel()
        viewModel.type("  SCI FI  ")
        var sheetClosed = false

        viewModel.saveList(emptyList()) { sheetClosed = true }

        coVerify { databaseRepository.addNewList("SCI FI") }
        assertTrue(sheetClosed)
        assertFalse(viewModel.isDuplicatedListName.value)
    }

    @Test
    fun `saveList flags a name that is already used`() = runTest {
        coEvery { databaseRepository.addNewList(any()) } returns false
        val viewModel = createViewModel()
        viewModel.type("horror")
        var sheetClosed = false

        viewModel.saveList(emptyList()) { sheetClosed = true }

        assertFalse(sheetClosed)
        assertTrue(viewModel.isDuplicatedListName.value)
    }

    @Test
    fun `saveList ignores a blank name`() = runTest {
        val viewModel = createViewModel()
        viewModel.type("   ")

        viewModel.saveList(emptyList()) { error("must stay open") }

        coVerify(exactly = 0) { databaseRepository.addNewList(any()) }
    }

    @Test
    fun `saveList rejects a default list name as shown on screen`() = runTest {
        val viewModel = createViewModel()
        viewModel.type("Assistidos")

        viewModel.saveList(listOf("assistidos")) { error("must stay open") }

        coVerify(exactly = 0) { databaseRepository.addNewList(any()) }
        assertTrue(viewModel.isDuplicatedListName.value)
    }

    @Test
    fun `openRenameList prefills the name and saveList renames that list`() = runTest {
        coEvery { databaseRepository.renameList(any(), any()) } returns true
        val viewModel = createViewModel()

        viewModel.openRenameList(3, "horror")
        assertEquals("HORROR", viewModel.newListTextFieldValue.value.text)
        assertTrue(viewModel.displayCreateNewList.value)
        viewModel.type("SCARY ")
        viewModel.saveList(emptyList()) {}

        coVerify { databaseRepository.renameList(3, "SCARY") }
        coVerify(exactly = 0) { databaseRepository.addNewList(any()) }
    }

    @Test
    fun `saving a rename without changes only closes the sheet`() = runTest {
        val viewModel = createViewModel()
        viewModel.openRenameList(3, "horror")
        var sheetClosed = false

        viewModel.saveList(emptyList()) { sheetClosed = true }

        assertTrue(sheetClosed)
        coVerify(exactly = 0) { databaseRepository.renameList(any(), any()) }
    }

    @Test
    fun `reordering goes back to My order`() {
        val viewModel = createViewModel()
        viewModel.updateWatchlistSortOption(WatchlistSortOption.PublicRating)

        viewModel.onListReordered()

        assertNull(viewModel.watchlistSort.value.sortOption)
    }

    // ── updateDisplayCreateNewList ────────────────────────────────────────────

    @Test
    fun `updateDisplayCreateNewList resets text field and duplicate flag`() {
        val viewModel = createViewModel()
        viewModel.updateCreateNewListTextField(TextFieldValue("something"))

        viewModel.updateDisplayCreateNewList(true)

        assertEquals("", viewModel.newListTextFieldValue.value.text)
        assertFalse(viewModel.isDuplicatedListName.value)
        assertTrue(viewModel.displayCreateNewList.value)
    }

    // ── updateCreateNewListTextField ──────────────────────────────────────────

    @Test
    fun `updateCreateNewListTextField clears duplicate flag when true`() = runTest {
        coEvery { databaseRepository.addNewList(any()) } returns false
        val viewModel = createViewModel()
        viewModel.type("horror")
        viewModel.saveList(emptyList()) {} // sets isDuplicatedListName = true

        assertTrue(viewModel.isDuplicatedListName.value)

        viewModel.updateCreateNewListTextField(TextFieldValue("new name"))

        assertFalse(viewModel.isDuplicatedListName.value)
        assertEquals("new name", viewModel.newListTextFieldValue.value.text)
    }

    // ── shouldShowNotificationDialog ──────────────────────────────────────────────

    @Test
    fun `shouldShowNotificationDialog is true when reminders are not enabled`() {
        every { settingsRepository.areEngagementRemindersEnabled() } returns false
        val viewModel = createViewModel()

        assertTrue(viewModel.shouldShowNotificationDialog.value)
    }

    @Test
    fun `shouldShowNotificationDialog is false when reminders are already enabled`() {
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        val viewModel = createViewModel()

        assertFalse(viewModel.shouldShowNotificationDialog.value)
    }

    @Test
    fun `skipEngagementReminders dismisses the dialog`() {
        every { settingsRepository.areEngagementRemindersEnabled() } returns false
        val viewModel = createViewModel()

        viewModel.skipEngagementReminders()

        assertFalse(viewModel.shouldShowNotificationDialog.value)
    }

    @Test
    fun `enableEngagementReminders saves preference, schedules reminders, and dismisses dialog`() {
        mockkObject(AppNotifications)
        every { AppNotifications.scheduleEngagementReminders() } just runs
        every { settingsRepository.areEngagementRemindersEnabled() } returns false
        every { settingsRepository.setEngagementRemindersEnabled(any()) } just runs
        val viewModel = createViewModel()

        viewModel.enableEngagementReminders()

        verify { settingsRepository.setEngagementRemindersEnabled(true) }
        verify { AppNotifications.scheduleEngagementReminders() }
        assertFalse(viewModel.shouldShowNotificationDialog.value)
    }

    @Test
    fun `init fetches preferences when user is logged in`() = runTest {
        authStateFlow.value = AuthState.LoggedIn(userId = "user-123", displayName = "Test")

        createViewModel()
        advanceUntilIdle()

        coVerify { authRepository.fetchAndApplyPreferences() }
    }

    @Test
    fun `init does not fetch preferences when user is logged out`() = runTest {
        authStateFlow.value = AuthState.LoggedOut

        createViewModel()
        advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.fetchAndApplyPreferences() }
    }

    @Test
    fun `onAppForegrounded saves a language picked in system settings while the app was away`() = runTest {
        val viewModel = createViewModel()
        every { settingsInteractor.adoptSystemLanguage() } returns true

        viewModel.onAppForegrounded()
        advanceUntilIdle()

        coVerify { authRepository.fetchAndApplyPreferences() }
    }

    @Test
    fun `onAppForegrounded does not fetch preferences when the language did not change`() = runTest {
        val viewModel = createViewModel()

        viewModel.onAppForegrounded()
        advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.fetchAndApplyPreferences() }
    }

    @Test
    fun `init takes over a system settings pick before fetching preferences`() = runTest {
        authStateFlow.value = AuthState.LoggedIn("user-1", "Test")

        createViewModel()
        advanceUntilIdle()

        coVerifyOrder {
            authRepository.restoreSession()
            settingsInteractor.adoptSystemLanguage()
            authRepository.fetchAndApplyPreferences()
        }
    }

    @Test
    fun `init adopts the system language when logged out`() {
        createViewModel()

        verify { settingsInteractor.adoptSystemLanguage() }
    }

    // ── shouldShowAnnouncement ───────────────────────────────────────────────

    @Test
    fun `shouldShowAnnouncement is true when onboarding complete and announcement not seen and logged out`() {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.hasSeenAccountAnnouncement() } returns false
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)

        val viewModel = createViewModel()

        assertTrue(viewModel.shouldShowAnnouncement.value)
    }

    @Test
    fun `shouldShowAnnouncement is false when already seen`() {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.hasSeenAccountAnnouncement() } returns true
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)

        val viewModel = createViewModel()

        assertFalse(viewModel.shouldShowAnnouncement.value)
    }

    @Test
    fun `shouldShowAnnouncement is false when logged in`() {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.hasSeenAccountAnnouncement() } returns false
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedIn("user-1", "Test"))

        val viewModel = createViewModel()

        assertFalse(viewModel.shouldShowAnnouncement.value)
    }

    @Test
    fun `onAnnouncementDismiss sets flag and hides announcement`() {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.hasSeenAccountAnnouncement() } returns false
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)

        val viewModel = createViewModel()
        viewModel.onAnnouncementDismiss()

        assertFalse(viewModel.shouldShowAnnouncement.value)
        verify { settingsRepository.setAccountAnnouncementSeen() }
    }

    @Test
    fun `onAnnouncementCreateAccount sets pending auth navigation`() {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.hasSeenAccountAnnouncement() } returns false
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)

        val viewModel = createViewModel()
        viewModel.onAnnouncementCreateAccount()

        assertFalse(viewModel.shouldShowAnnouncement.value)
        assertTrue(viewModel.pendingAuthNavigation.value)
        verify { settingsRepository.setAccountAnnouncementSeen() }
    }

    @Test
    fun `updateOnboardingUiState sets hasSeenOnboarding true and pendingAuthNavigation true`() {
        val viewModel = createViewModel()

        viewModel.updateOnboardingUiState()

        assertTrue(viewModel.hasSeenOnboarding.value == true)
        assertTrue(viewModel.pendingAuthNavigation.value)
    }

    @Test
    fun `onAuthNavigationHandled sets pendingAuthNavigation to false`() {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.hasSeenAccountAnnouncement() } returns false
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)

        val viewModel = createViewModel()
        viewModel.onAnnouncementCreateAccount()
        assertTrue(viewModel.pendingAuthNavigation.value)

        viewModel.onAuthNavigationHandled()

        assertFalse(viewModel.pendingAuthNavigation.value)
    }

    @Test
    fun `init calls restoreSession`() {
        createViewModel()

        verify { authRepository.restoreSession() }
    }

    @Test
    fun `shouldShowAnnouncement is false when onboarding not completed`() {
        every { settingsRepository.hasCompletedOnboarding() } returns false
        every { settingsRepository.hasSeenAccountAnnouncement() } returns false
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)

        val viewModel = createViewModel()

        assertFalse(viewModel.shouldShowAnnouncement.value)
    }

    @Test
    fun `hasSeenOnboarding reflects repository value`() {
        every { settingsRepository.hasCompletedOnboarding() } returns false

        val viewModel = createViewModel()

        assertFalse(viewModel.hasSeenOnboarding.value == true)
    }

    @Test
    fun `returning to the app and retrying ask for a backup`() = runTest {
        every { settingsRepository.hasCompletedOnboarding() } returns true
        every { settingsRepository.areEngagementRemindersEnabled() } returns true
        every { authRepository.authState } returns MutableStateFlow(AuthState.LoggedOut)
        val viewModel = createViewModel()

        viewModel.onAppForegrounded()
        viewModel.onRetryBackup()
        advanceUntilIdle()

        verify { syncService.retryPending() }
        coVerify { syncService.sync() }
    }
}
