package auth.repository

import auth.model.AuthTokens
import auth.model.SupabaseSessionResponse
import auth.model.SupabaseUser
import auth.model.UserPreferencesDto
import auth.platform.TokenStorage
import auth.service.AuthResult
import auth.service.SessionManager
import auth.service.SupabaseAuthService
import auth.service.SyncService
import com.russhwolf.settings.Settings
import common.util.platform.PlatformUtils
import database.repository.SettingsRepositoryImpl
import features.settings.domain.SettingsInteractor
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Follows the language and region of one phone and two accounts across sign-ins and launches. */
class AccountSettingsSyncTest {

    private val cloud = mutableMapOf<String, UserPreferencesDto>()
    private var online = true
    private var tokens: AuthTokens? = null

    /** What the system holds for the app alone (iOS, Android 13+). */
    private var systemLanguage: String? = null

    private val service: SupabaseAuthService = mockk()
    private val tokenStorage: TokenStorage = mockk()
    private val syncService: SyncService = mockk()
    private val settings = SettingsRepositoryImpl(inMemorySettings())

    private lateinit var repository: AuthRepositoryImpl
    private lateinit var interactor: SettingsInteractor

    @Before
    fun setUp() {
        mockkObject(PlatformUtils)
        every { PlatformUtils.applyAppLocale(any()) } answers { systemLanguage = firstArg() }
        every { PlatformUtils.getAppLanguageOverride() } answers { systemLanguage }
        every { PlatformUtils.getLocale() } returns "en-US"
        every { PlatformUtils.getUserCountry() } returns "US"
        stubTokenStorage()
        stubServer()
        repository = AuthRepositoryImpl(
            service,
            tokenStorage,
            mockk(),
            settings,
            syncService,
            SessionManager(service, tokenStorage)
        )
        interactor = SettingsInteractor(settings, repository, CoroutineScope(Dispatchers.Unconfined))
        cloud["ana"] = UserPreferencesDto("ana", "girl_avatar_1", "en-US", "US")
        cloud["ben"] = UserPreferencesDto("ben", "boy_avatar_1", "fr-FR", "BR")
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `a pick made offline in the phone's settings survives the next launch and reaches the account`() = runTest {
        signIn("ana")
        online = false
        systemLanguage = "de-DE"
        launchApp()

        online = true
        launchApp()

        assertEquals("de-DE", settings.getAppLanguage())
        assertEquals("de-DE", cloud.getValue("ana").appLanguage)
    }

    @Test
    fun `picks made in the app while offline reach the account at the next launch`() = runTest {
        signIn("ana")
        online = false
        interactor.setAppLanguage("it-IT")
        interactor.setAppRegion("IT")

        online = true
        launchApp()

        assertEquals("it-IT", settings.getAppLanguage())
        assertEquals("IT", settings.getAppRegion())
        assertEquals("it-IT", cloud.getValue("ana").appLanguage)
        assertEquals("IT", cloud.getValue("ana").appRegion)
    }

    @Test
    fun `changes made on another device arrive when nothing newer was picked here`() = runTest {
        signIn("ana")
        interactor.setAppLanguage("it-IT")
        cloud["ana"] = cloud.getValue("ana").copy(appLanguage = "es-ES", appRegion = "ES")

        launchApp()

        assertEquals("es-ES", settings.getAppLanguage())
        assertEquals("ES", settings.getAppRegion())
        assertEquals("es-ES", systemLanguage)
    }

    @Test
    fun `System default stays while the account language does not change`() = runTest {
        cloud["ana"] = cloud.getValue("ana").copy(appLanguage = "de-DE")
        signIn("ana")

        systemLanguage = null
        launchApp()
        launchApp()

        assertNull(settings.getAppLanguage())
        assertNull(systemLanguage)
        assertEquals("en-US", cloud.getValue("ana").appLanguage)

        cloud["ana"] = cloud.getValue("ana").copy(appLanguage = "it-IT")
        launchApp()

        assertEquals("it-IT", settings.getAppLanguage())
    }

    @Test
    fun `another account gets its own settings, at sign-in and at the next launch`() = runTest {
        signIn("ana")
        systemLanguage = "de-DE"
        online = false
        launchApp()
        online = true
        repository.signOut()

        signIn("ben")
        launchApp()

        assertEquals("fr-FR", settings.getAppLanguage())
        assertEquals("BR", settings.getAppRegion())
        assertEquals("fr-FR", systemLanguage)
        assertEquals("fr-FR", cloud.getValue("ben").appLanguage)
        assertEquals("BR", cloud.getValue("ben").appRegion)
    }

    @Test
    fun `the same account keeps picks made while signed out, also after a restart`() = runTest {
        signIn("ana")
        repository.signOut()
        interactor.setAppLanguage("it-IT")
        interactor.setAppRegion("IT")
        launchApp()

        signIn("ana")

        assertEquals("it-IT", settings.getAppLanguage())
        assertEquals("IT", settings.getAppRegion())
        assertEquals("it-IT", cloud.getValue("ana").appLanguage)
        assertEquals("IT", cloud.getValue("ana").appRegion)
    }

    @Test
    fun `picks made while signed out do not reach a different account`() = runTest {
        signIn("ana")
        repository.signOut()
        interactor.setAppLanguage("it-IT")
        interactor.setAppRegion("IT")

        signIn("ben")
        launchApp()

        assertEquals("fr-FR", settings.getAppLanguage())
        assertEquals("BR", settings.getAppRegion())
        assertEquals("fr-FR", cloud.getValue("ben").appLanguage)
        assertEquals("BR", cloud.getValue("ben").appRegion)
        assertEquals("en-US", cloud.getValue("ana").appLanguage)
    }

    @Test
    fun `a guest's picks give way to the settings of the account signed into`() = runTest {
        systemLanguage = "it-IT"
        launchApp()

        signIn("ben")
        launchApp()

        assertEquals("fr-FR", settings.getAppLanguage())
        assertEquals("fr-FR", cloud.getValue("ben").appLanguage)
    }

    @Test
    fun `the first launch after an update keeps a pick made in the phone's settings`() = runTest {
        tokens = AuthTokens("access", "refresh", "ana", "Ana")
        settings.setAppLanguage("en-US")
        systemLanguage = "de-DE"

        launchApp()

        assertEquals("de-DE", settings.getAppLanguage())
        assertEquals("de-DE", cloud.getValue("ana").appLanguage)
    }

    /** What happens at launch: see MainViewModel. */
    private suspend fun launchApp() {
        repository.restoreSession()
        interactor.adoptSystemLanguage()
        repository.fetchAndApplyPreferences()
    }

    private suspend fun signIn(userId: String) {
        repository.signInWithEmail("$userId@test.com", "password")
    }

    private fun stubTokenStorage() {
        every { tokenStorage.saveTokens(any()) } answers { tokens = firstArg() }
        every { tokenStorage.clearTokens() } answers { tokens = null }
        every { tokenStorage.getAuthTokens() } answers { tokens }
        every { tokenStorage.getUserId() } answers { tokens?.userId }
        every { tokenStorage.getAccessToken() } answers { tokens?.accessToken }
    }

    private fun stubServer() {
        coEvery { service.signInWithEmail(any(), any()) } answers {
            val userId = firstArg<String>().substringBefore("@")
            val user = SupabaseUser(id = userId, email = firstArg(), userMetadata = null)
            AuthResult.Success(SupabaseSessionResponse("access", "refresh", 3600, user))
        }
        coEvery { service.fetchUserPreferences(any(), any()) } answers {
            if (online) AuthResult.Success(listOfNotNull(cloud[secondArg()])) else AuthResult.Error("offline")
        }
        coEvery { service.upsertUserPreferences(any(), any()) } answers {
            if (online) save(secondArg())
            if (online) AuthResult.Success(Unit) else AuthResult.Error("offline")
        }
        coEvery { syncService.sync() } returns AuthResult.Success(Unit)
        coEvery { syncService.signOut() } answers {
            tokens = null
            AuthResult.Success(Unit)
        }
    }

    /** An upsert leaves out the columns that are not sent. */
    private fun save(sent: UserPreferencesDto) {
        val old = cloud[sent.userId]
        cloud[sent.userId] = sent.copy(
            appLanguage = sent.appLanguage ?: old?.appLanguage,
            appRegion = sent.appRegion ?: old?.appRegion
        )
    }

    private fun inMemorySettings(): Settings {
        val values = mutableMapOf<String, Any>()
        return mockk {
            every { getStringOrNull(any()) } answers { values[firstArg()] as String? }
            every { getBoolean(any(), any()) } answers { values[firstArg()] as Boolean? ?: secondArg() }
            every { putString(any(), any()) } answers { values[firstArg()] = secondArg<String>() }
            every { putBoolean(any(), any()) } answers { values[firstArg()] = secondArg<Boolean>() }
            every { remove(any()) } answers { values.remove(firstArg<String>()) }
        }
    }
}
