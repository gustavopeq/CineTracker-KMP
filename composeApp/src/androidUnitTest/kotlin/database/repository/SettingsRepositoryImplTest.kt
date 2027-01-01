package database.repository

import com.russhwolf.settings.Settings
import common.domain.models.util.ReviewPromptState
import io.mockk.MockKAnnotations
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class SettingsRepositoryImplTest {

    private val settings: Settings = mockk(relaxUnitFun = true)

    private lateinit var repository: SettingsRepositoryImpl

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        every { settings.getStringOrNull("app_language") } returns null
        repository = SettingsRepositoryImpl(settings)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `hasCompletedOnboarding returns true when flag is set`() {
        every { settings.getBoolean("onboarding_completed", false) } returns true

        val result = repository.hasCompletedOnboarding()

        assertTrue(result)
    }

    @Test
    fun `hasCompletedOnboarding returns false when flag is not set`() {
        every { settings.getBoolean("onboarding_completed", false) } returns false

        val result = repository.hasCompletedOnboarding()

        assertFalse(result)
    }

    @Test
    fun `setOnboardingCompleted stores true value`() {
        repository.setOnboardingCompleted()

        verify { settings.putBoolean("onboarding_completed", true) }
    }

    @Test
    fun `hasSeenDetailsOverlay returns true when flag is set`() {
        every { settings.getBoolean("details_overlay_seen", false) } returns true

        val result = repository.hasSeenDetailsOverlay()

        assertTrue(result)
    }

    @Test
    fun `hasSeenDetailsOverlay returns false when flag is not set`() {
        every { settings.getBoolean("details_overlay_seen", false) } returns false

        val result = repository.hasSeenDetailsOverlay()

        assertFalse(result)
    }

    @Test
    fun `setDetailsOverlaySeen stores true value`() {
        repository.setDetailsOverlaySeen()

        verify { settings.putBoolean("details_overlay_seen", true) }
    }

    @Test
    fun `areEngagementRemindersEnabled returns false by default`() {
        every { settings.getBoolean("engagement_reminders_enabled", false) } returns false

        val result = repository.areEngagementRemindersEnabled()

        assertFalse(result)
    }

    @Test
    fun `areEngagementRemindersEnabled returns true when enabled`() {
        every { settings.getBoolean("engagement_reminders_enabled", false) } returns true

        val result = repository.areEngagementRemindersEnabled()

        assertTrue(result)
    }

    @Test
    fun `setEngagementRemindersEnabled stores true`() {
        repository.setEngagementRemindersEnabled(true)

        verify { settings.putBoolean("engagement_reminders_enabled", true) }
    }

    @Test
    fun `setEngagementRemindersEnabled stores false`() {
        repository.setEngagementRemindersEnabled(false)

        verify { settings.putBoolean("engagement_reminders_enabled", false) }
    }

    @Test
    fun `getAppLanguage returns stored value when present`() {
        every { settings.getStringOrNull("app_language") } returns "pt-BR"

        val result = repository.getAppLanguage()

        assertEquals("pt-BR", result)
    }

    @Test
    fun `getAppLanguage returns null when no value stored`() {
        every { settings.getStringOrNull("app_language") } returns null

        val result = repository.getAppLanguage()

        assertNull(result)
    }

    @Test
    fun `setAppLanguage stores value`() {
        repository.setAppLanguage("es-MX")

        verify { settings.putString("app_language", "es-MX") }
    }

    @Test
    fun `setAppLanguage with null removes the stored value`() {
        repository.setAppLanguage(null)

        verify { settings.remove("app_language") }
    }

    @Test
    fun `hasOwnAppLanguage reads the stored flag`() {
        every { settings.getBoolean("has_own_app_language", false) } returns true

        assertTrue(repository.hasOwnAppLanguage())
    }

    @Test
    fun `setHasOwnAppLanguage stores the flag`() {
        repository.setHasOwnAppLanguage(true)

        verify { settings.putBoolean("has_own_app_language", true) }
    }

    @Test
    fun `getAppRegion returns stored value when present`() {
        every { settings.getStringOrNull("app_region") } returns "BR"

        val result = repository.getAppRegion()

        assertEquals("BR", result)
    }

    @Test
    fun `getAppRegion returns null when no value stored`() {
        every { settings.getStringOrNull("app_region") } returns null

        val result = repository.getAppRegion()

        assertNull(result)
    }

    @Test
    fun `setAppRegion stores value`() {
        repository.setAppRegion("US")

        verify { settings.putString("app_region", "US") }
    }

    @Test
    fun `hasLocalChanges defaults to false`() {
        every { settings.getBoolean("has_local_changes", false) } returns false

        assertFalse(repository.hasLocalChanges())
    }

    @Test
    fun `setHasLocalChanges stores true`() {
        repository.setHasLocalChanges(true)

        verify { settings.putBoolean("has_local_changes", true) }
    }

    @Test
    fun `setHasLocalChanges stores false`() {
        repository.setHasLocalChanges(false)

        verify { settings.putBoolean("has_local_changes", false) }
    }

    @Test
    fun `hasSeenAccountAnnouncement defaults to false`() {
        every { settings.getBoolean("account_announcement_seen", false) } returns false

        assertFalse(repository.hasSeenAccountAnnouncement())
    }

    @Test
    fun `setAccountAnnouncementSeen stores true`() {
        repository.setAccountAnnouncementSeen()

        verify { settings.putBoolean("account_announcement_seen", true) }
    }

    @Test
    fun `synced list names are saved and read back`() {
        var stored: String? = null
        every { settings.putString("synced_list_names", any()) } answers { stored = secondArg() }
        every { settings.getStringOrNull("synced_list_names") } answers { stored }
        assertEquals(emptyMap(), repository.getSyncedListNames())

        repository.setSyncedListNames(mapOf(3 to "horror", 4 to "sci fi"))

        assertEquals(mapOf(3 to "horror", 4 to "sci fi"), repository.getSyncedListNames())
        repository.setSyncedListNames(emptyMap())
        verify { settings.remove("synced_list_names") }
    }

    @Test
    fun `review prompt state is saved and read back`() {
        var stored: String? = null
        every { settings.putString("review_prompt", any()) } answers { stored = secondArg() }
        every { settings.getStringOrNull("review_prompt") } answers { stored }
        assertEquals(ReviewPromptState(), repository.getReviewPromptState())
        val state = ReviewPromptState(setOf("MOVIE:1"), timesShown = 2, lastShownAt = 5L, accepted = true)

        repository.setReviewPromptState(state)

        assertEquals(state, repository.getReviewPromptState())
    }

    @Test
    fun `unreadable review prompt state falls back to the default`() {
        every { settings.getStringOrNull("review_prompt") } returns "not json"

        assertEquals(ReviewPromptState(), repository.getReviewPromptState())
    }

    @Test
    fun `appLanguageChanges holds the language that was set last`() = runTest {
        every { settings.getStringOrNull("app_language") } returns "en-US"
        val repository = SettingsRepositoryImpl(settings)
        assertEquals("en-US", repository.appLanguageChanges.first())

        repository.setAppLanguage("fr-FR")

        assertEquals("fr-FR", repository.appLanguageChanges.first())
    }

    @Test
    fun `setPreferencesOwner stores the user id`() {
        repository.setPreferencesOwner("user-1")

        verify { settings.putString("preferences_owner", "user-1") }
    }

    @Test
    fun `setSyncedLanguage stores the language and removes it when cleared`() {
        repository.setSyncedLanguage("it-IT")
        repository.setSyncedLanguage(null)

        verify { settings.putString("synced_language", "it-IT") }
        verify { settings.remove("synced_language") }
    }

    @Test
    fun `unsaved picks are flagged and read back`() {
        every { settings.getBoolean("language_unsaved", false) } returns true
        every { settings.getBoolean("region_unsaved", false) } returns false

        repository.setLanguageUnsaved(true)
        repository.setRegionUnsaved(false)

        verify { settings.putBoolean("language_unsaved", true) }
        verify { settings.putBoolean("region_unsaved", false) }
        assertTrue(repository.isLanguageUnsaved())
        assertFalse(repository.isRegionUnsaved())
    }

    @Test
    fun `setSavedTitlesLanguage stores the language`() {
        repository.setSavedTitlesLanguage("it-IT")

        verify { settings.putString("saved_titles_language", "it-IT") }
    }
}
