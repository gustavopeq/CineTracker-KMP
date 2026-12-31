package features.settings.domain

import app.cash.turbine.test
import auth.model.AuthState
import auth.repository.AuthRepository
import common.util.platform.PlatformUtils
import database.repository.SettingsRepository
import io.mockk.MockKAnnotations
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsInteractorTest {

    private val settingsRepository: SettingsRepository = mockk(relaxUnitFun = true)
    private val authRepository: AuthRepository = mockk(relaxUnitFun = true)
    private val authStateFlow = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    private val testScope = TestScope()

    private lateinit var interactor: SettingsInteractor

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        mockkObject(PlatformUtils)
        every { PlatformUtils.applyAppLocale(any()) } just runs
        every { authRepository.authState } returns authStateFlow
        every { settingsRepository.hasOwnAppLanguage() } returns false
        interactor = SettingsInteractor(settingsRepository, authRepository, testScope)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // region getAppLanguage

    @Test
    fun `getAppLanguage returns stored value when present`() {
        every { settingsRepository.getAppLanguage() } returns "pt-BR"

        val result = interactor.getAppLanguage()

        assertEquals("pt-BR", result)
    }

    @Test
    fun `getAppLanguage returns device locale when stored is null and locale is supported`() {
        every { settingsRepository.getAppLanguage() } returns null
        every { PlatformUtils.getLocale() } returns "pt-BR"

        val result = interactor.getAppLanguage()

        assertEquals("pt-BR", result)
    }

    @Test
    fun `getAppLanguage falls back to language family when locale not supported`() {
        every { settingsRepository.getAppLanguage() } returns null
        every { PlatformUtils.getLocale() } returns "pt-PT"
        every { PlatformUtils.getUserLanguage() } returns "pt"

        val result = interactor.getAppLanguage()

        assertEquals("pt-BR", result)
    }

    @Test
    fun `getAppLanguage falls back to es-ES for unsupported Spanish locale`() {
        every { settingsRepository.getAppLanguage() } returns null
        every { PlatformUtils.getLocale() } returns "es-AR"
        every { PlatformUtils.getUserLanguage() } returns "es"

        val result = interactor.getAppLanguage()

        assertEquals("es-ES", result)
    }

    @Test
    fun `getAppLanguage falls back to en-US for unsupported language`() {
        every { settingsRepository.getAppLanguage() } returns null
        every { PlatformUtils.getLocale() } returns "nl-NL"
        every { PlatformUtils.getUserLanguage() } returns "nl"

        val result = interactor.getAppLanguage()

        assertEquals("en-US", result)
    }

    @Test
    fun `getAppLanguage maps every device locale of a supported language to its tag`() {
        every { settingsRepository.getAppLanguage() } returns null
        val expectedTags = mapOf(
            "fr-CA" to "fr-FR",
            "de-AT" to "de-DE",
            "it-CH" to "it-IT",
            "ja-US" to "ja-JP",
            "ko-US" to "ko-KR",
            "ru-KZ" to "ru-RU",
            "zh-Hans-CN" to "zh-CN",
            "zh-Hans-US" to "zh-CN",
            "zh-TW" to "zh-CN",
            "en-GB" to "en-US"
        )

        expectedTags.forEach { (deviceLocale, expectedTag) ->
            every { PlatformUtils.getLocale() } returns deviceLocale
            every { PlatformUtils.getUserLanguage() } returns deviceLocale.substringBefore("-")

            assertEquals(expectedTag, interactor.getAppLanguage(), deviceLocale)
        }
    }

    @Test
    fun `getAppLanguage keeps the saved language when the device uses a new one`() {
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { PlatformUtils.getLocale() } returns "fr-FR"
        every { PlatformUtils.getUserLanguage() } returns "fr"

        assertEquals("en-US", interactor.getAppLanguage())
    }

    // endregion

    // region setAppLanguage

    @Test
    fun `setAppLanguage delegates to repository`() {
        every { settingsRepository.getAppLanguage() } returns "en-US"

        interactor.setAppLanguage("es-ES")

        verify { settingsRepository.setAppLanguage("es-ES") }
        verify { settingsRepository.setLanguageUnsaved(true) }
    }

    @Test
    fun `setAppLanguage applies locale when language changes`() {
        every { settingsRepository.getAppLanguage() } returns "en-US"

        interactor.setAppLanguage("pt-BR")

        verify { PlatformUtils.applyAppLocale("pt-BR") }
    }

    @Test
    fun `setAppLanguage skips locale application when language unchanged`() {
        every { settingsRepository.getAppLanguage() } returns "pt-BR"

        interactor.setAppLanguage("pt-BR")

        verify(exactly = 0) { PlatformUtils.applyAppLocale(any()) }
    }

    @Test
    fun `setAppLanguage emits settingsChanged when language changes`() = runTest {
        every { settingsRepository.getAppLanguage() } returns "en-US"

        interactor.settingsChanged.test {
            interactor.setAppLanguage("pt-BR")
            awaitItem()
        }
    }

    @Test
    fun `setAppLanguage does not emit settingsChanged when language unchanged`() = runTest {
        every { settingsRepository.getAppLanguage() } returns "pt-BR"

        interactor.settingsChanged.test {
            interactor.setAppLanguage("pt-BR")
            expectNoEvents()
        }
    }

    // endregion

    // region getAppRegion

    @Test
    fun `getAppRegion returns stored region when present`() {
        every { settingsRepository.getAppRegion() } returns "BR"

        val result = interactor.getAppRegion()

        assertEquals("BR", result)
    }

    @Test
    fun `getAppRegion returns device country when stored is null and country is in list`() {
        every { settingsRepository.getAppRegion() } returns null
        every { PlatformUtils.getUserCountry() } returns "GB"

        val result = interactor.getAppRegion()

        assertEquals("GB", result)
    }

    @Test
    fun `getAppRegion falls back to US when device country not in list`() {
        every { settingsRepository.getAppRegion() } returns null
        every { PlatformUtils.getUserCountry() } returns "ZZ"

        val result = interactor.getAppRegion()

        assertEquals("US", result)
    }

    @Test
    fun `resolveRegion keeps the stored pick over the device country`() {
        every { PlatformUtils.getUserCountry() } returns "GB"

        assertEquals("JP", SettingsInteractor.resolveRegion("JP"))
    }

    @Test
    fun `resolveRegion falls back to US when the device has no country`() {
        every { PlatformUtils.getUserCountry() } returns ""

        assertEquals("US", SettingsInteractor.resolveRegion(null))
    }

    // endregion

    // region setAppRegion

    @Test
    fun `setAppRegion delegates to repository`() {
        every { settingsRepository.getAppRegion() } returns "US"
        every { PlatformUtils.getUserCountry() } returns "US"

        interactor.setAppRegion("BR")

        verify { settingsRepository.setAppRegion("BR") }
        verify { settingsRepository.setRegionUnsaved(true) }
    }

    @Test
    fun `setAppRegion emits settingsChanged when region changes`() = runTest {
        every { settingsRepository.getAppRegion() } returns "US"
        every { PlatformUtils.getUserCountry() } returns "US"

        interactor.settingsChanged.test {
            interactor.setAppRegion("BR")
            awaitItem()
        }
    }

    @Test
    fun `setAppRegion does not emit settingsChanged when region unchanged`() = runTest {
        every { settingsRepository.getAppRegion() } returns "BR"
        every { PlatformUtils.getUserCountry() } returns "BR"

        interactor.settingsChanged.test {
            interactor.setAppRegion("BR")
            expectNoEvents()
        }
    }

    // endregion

    // region getSupportedLanguages

    @Test
    fun `getSupportedLanguages returns each language once with its own name`() {
        val expected = mapOf(
            "en-US" to "English",
            "es-ES" to "Espa\u00f1ol",
            "pt-BR" to "Portugu\u00eas",
            "fr-FR" to "Fran\u00e7ais",
            "de-DE" to "Deutsch",
            "it-IT" to "Italiano",
            "ja-JP" to "日本語",
            "ko-KR" to "한국어",
            "zh-CN" to "简体中文",
            "ru-RU" to "Русский"
        )

        val languages = interactor.getSupportedLanguages()

        assertEquals(expected.size, languages.size)
        assertEquals(expected, languages.associate { it.tag to it.displayName })
    }

    @Test
    fun `getSupportedLanguages contains en-US with correct display name`() {
        val languages = interactor.getSupportedLanguages()
        val enUS = languages.find { it.tag == "en-US" }

        assertEquals("English", enUS?.displayName)
    }

    @Test
    fun `getSupportedLanguages contains pt-BR with correct display name`() {
        val languages = interactor.getSupportedLanguages()
        val ptBR = languages.find { it.tag == "pt-BR" }

        assertEquals("Portugu\u00eas", ptBR?.displayName)
    }

    // endregion

    // region getSupportedRegions

    @Test
    fun `getSupportedRegions returns 40 entries`() {
        every { PlatformUtils.getDisplayCountry(any()) } answers { firstArg() }

        val regions = interactor.getSupportedRegions()

        assertEquals(40, regions.size)
    }

    @Test
    fun `getSupportedRegions entries are sorted alphabetically by displayName`() {
        every { PlatformUtils.getDisplayCountry(any()) } answers { firstArg() }

        val regions = interactor.getSupportedRegions()
        val displayNames = regions.map { it.displayName }

        assertEquals(displayNames.sorted(), displayNames)
    }

    // endregion

    // region areNotificationsEnabled

    @Test
    fun `areNotificationsEnabled returns true when repository returns true`() {
        every { settingsRepository.areEngagementRemindersEnabled() } returns true

        val result = interactor.areNotificationsEnabled()

        assertTrue(result)
    }

    @Test
    fun `areNotificationsEnabled returns false when repository returns false`() {
        every { settingsRepository.areEngagementRemindersEnabled() } returns false

        val result = interactor.areNotificationsEnabled()

        assertFalse(result)
    }

    // endregion

    // region setNotificationsEnabled

    @Test
    fun `setNotificationsEnabled delegates true to repository`() {
        interactor.setNotificationsEnabled(true)

        verify { settingsRepository.setEngagementRemindersEnabled(true) }
    }

    @Test
    fun `setNotificationsEnabled delegates false to repository`() {
        interactor.setNotificationsEnabled(false)

        verify { settingsRepository.setEngagementRemindersEnabled(false) }
    }

    // endregion

    // region getUserAvatar

    @Test
    fun `getUserAvatar returns stored avatar when present`() {
        every { settingsRepository.getUserAvatar() } returns "boy_avatar_2"

        val result = interactor.getUserAvatar()

        assertEquals("boy_avatar_2", result)
    }

    @Test
    fun `getUserAvatar returns anonymous_avatar when no stored value`() {
        every { settingsRepository.getUserAvatar() } returns null

        val result = interactor.getUserAvatar()

        assertEquals("anonymous_avatar", result)
    }

    // endregion

    // region setUserAvatar

    @Test
    fun `setUserAvatar saves to repository`() {
        interactor.setUserAvatar("girl_avatar_1")

        verify { settingsRepository.setUserAvatar("girl_avatar_1") }
    }

    @Test
    fun `setUserAvatar emits settingsChanged`() = runTest {
        interactor.settingsChanged.test {
            interactor.setUserAvatar("animal_avatar_3")
            awaitItem()
        }
    }

    @Test
    fun `setUserAvatar syncs to remote when logged in`() = runTest {
        authStateFlow.value = AuthState.LoggedIn(userId = "user-123", displayName = "Test")

        interactor.setUserAvatar("boy_avatar_1")
        testScope.advanceUntilIdle()

        coVerify { authRepository.syncPreferenceToRemote(avatarKey = "boy_avatar_1") }
    }

    @Test
    fun `setUserAvatar does not sync when logged out`() = runTest {
        authStateFlow.value = AuthState.LoggedOut

        interactor.setUserAvatar("boy_avatar_1")
        testScope.advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.syncPreferenceToRemote(any(), any(), any()) }
    }

    // endregion

    // region setAppLanguage remote sync

    @Test
    fun `setAppLanguage syncs to remote when logged in`() = runTest {
        authStateFlow.value = AuthState.LoggedIn(userId = "user-123", displayName = "Test")
        every { settingsRepository.getAppLanguage() } returns "en-US"

        interactor.setAppLanguage("pt-BR")
        testScope.advanceUntilIdle()

        coVerify { authRepository.syncPreferenceToRemote(language = "pt-BR") }
    }

    @Test
    fun `setAppLanguage does not sync when logged out`() = runTest {
        authStateFlow.value = AuthState.LoggedOut
        every { settingsRepository.getAppLanguage() } returns "en-US"

        interactor.setAppLanguage("pt-BR")
        testScope.advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.syncPreferenceToRemote(any(), any(), any()) }
    }

    @Test
    fun `setAppLanguage does not sync when language unchanged`() = runTest {
        authStateFlow.value = AuthState.LoggedIn(userId = "user-123", displayName = "Test")
        every { settingsRepository.getAppLanguage() } returns "pt-BR"

        interactor.setAppLanguage("pt-BR")
        testScope.advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.syncPreferenceToRemote(any(), any(), any()) }
    }

    // endregion

    // region setAppRegion remote sync

    @Test
    fun `setAppRegion syncs to remote when logged in`() = runTest {
        authStateFlow.value = AuthState.LoggedIn(userId = "user-123", displayName = "Test")
        every { settingsRepository.getAppRegion() } returns "US"
        every { PlatformUtils.getUserCountry() } returns "US"

        interactor.setAppRegion("BR")
        testScope.advanceUntilIdle()

        coVerify { authRepository.syncPreferenceToRemote(region = "BR") }
    }

    @Test
    fun `setAppRegion does not sync when logged out`() = runTest {
        authStateFlow.value = AuthState.LoggedOut
        every { settingsRepository.getAppRegion() } returns "US"
        every { PlatformUtils.getUserCountry() } returns "US"

        interactor.setAppRegion("BR")
        testScope.advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.syncPreferenceToRemote(any(), any(), any()) }
    }

    @Test
    fun `setAppRegion does not sync when region unchanged`() = runTest {
        authStateFlow.value = AuthState.LoggedIn(userId = "user-123", displayName = "Test")
        every { settingsRepository.getAppRegion() } returns "BR"
        every { PlatformUtils.getUserCountry() } returns "BR"

        interactor.setAppRegion("BR")
        testScope.advanceUntilIdle()

        coVerify(exactly = 0) { authRepository.syncPreferenceToRemote(any(), any(), any()) }
    }

    // endregion

    @Test
    fun `getAppLanguageFlow emits the language shown and only when it changes`() = runTest {
        every { settingsRepository.appLanguageChanges } returns flowOf(null, "en-US", "fr-FR")
        every { settingsRepository.getAppLanguage() } returnsMany listOf(null, "en-US", "fr-FR")
        every { PlatformUtils.getLocale() } returns "en-US"

        val languages = interactor.getAppLanguageFlow().toList()

        assertEquals(listOf("en-US", "fr-FR"), languages)
    }

    // region reapplyAppLanguage

    @Test
    fun `reapplyAppLanguage applies the stored language`() {
        every { settingsRepository.getAppLanguage() } returns "de-DE"

        interactor.reapplyAppLanguage()

        verify { PlatformUtils.applyAppLocale("de-DE") }
    }

    @Test
    fun `reapplyAppLanguage leaves the app following the device when nothing was picked`() {
        every { settingsRepository.getAppLanguage() } returns null

        interactor.reapplyAppLanguage()

        verify(exactly = 0) { PlatformUtils.applyAppLocale(any()) }
    }

    // endregion

    // region adoptSystemLanguage

    @Test
    fun `adoptSystemLanguage stores a language picked outside the app`() {
        every { PlatformUtils.getAppLanguageOverride() } returns "de-DE"
        every { settingsRepository.getAppLanguage() } returns "fr-FR"

        assertTrue(interactor.adoptSystemLanguage())

        verify { settingsRepository.setAppLanguage("de-DE") }
        verify { settingsRepository.setLanguageUnsaved(true) }
    }

    @Test
    fun `adoptSystemLanguage maps a tag carrying the device region to the shipped language`() {
        every { PlatformUtils.getAppLanguageOverride() } returns "zh-Hans-US"
        every { settingsRepository.getAppLanguage() } returns null

        assertTrue(interactor.adoptSystemLanguage())

        verify { settingsRepository.setAppLanguage("zh-CN") }
    }

    @Test
    fun `adoptSystemLanguage keeps the stored language when the pick is a variant of it`() {
        every { PlatformUtils.getAppLanguageOverride() } returns "es-MX"
        every { settingsRepository.getAppLanguage() } returns "es-ES"

        assertFalse(interactor.adoptSystemLanguage())

        verify(exactly = 0) { settingsRepository.setAppLanguage(any()) }
    }

    @Test
    fun `adoptSystemLanguage does nothing while the app follows the device`() {
        every { PlatformUtils.getAppLanguageOverride() } returns null

        assertFalse(interactor.adoptSystemLanguage())

        verify(exactly = 0) { settingsRepository.setAppLanguage(any()) }
    }

    @Test
    fun `adoptSystemLanguage notes that the system holds a language for the app`() {
        every { PlatformUtils.getAppLanguageOverride() } returns "de-DE"
        every { settingsRepository.getAppLanguage() } returns "de-DE"

        interactor.adoptSystemLanguage()

        verify { settingsRepository.setHasOwnAppLanguage(true) }
    }

    @Test
    fun `adoptSystemLanguage follows the phone again after the app's own language is removed`() {
        every { PlatformUtils.getAppLanguageOverride() } returns null
        every { PlatformUtils.getLocale() } returns "fr-FR"
        every { settingsRepository.hasOwnAppLanguage() } returns true
        every { settingsRepository.getAppLanguage() } returns null

        assertTrue(interactor.adoptSystemLanguage())

        verify { settingsRepository.setAppLanguage(null) }
        verify { settingsRepository.setLanguageUnsaved(true) }
        verify { settingsRepository.setHasOwnAppLanguage(false) }
    }

    @Test
    fun `applyLanguage notes whether the system now holds the language`() {
        every { PlatformUtils.getAppLanguageOverride() } returns "it-IT"

        SettingsInteractor.applyLanguage("it-IT", settingsRepository)

        verify { PlatformUtils.applyAppLocale("it-IT") }
        verify { settingsRepository.setHasOwnAppLanguage(true) }
    }

    @Test
    fun `localeToApply keeps a regional variant and replaces another language`() {
        every { PlatformUtils.getAppLanguageOverride() } returns "es-MX"

        assertEquals("es-MX", SettingsInteractor.localeToApply("es-ES"))
        assertEquals("fr-FR", SettingsInteractor.localeToApply("fr-FR"))
    }

    // endregion
}
