package auth.repository

import auth.model.AuthState
import auth.model.AuthTokens
import auth.model.SignInResult
import auth.model.SupabaseSessionResponse
import auth.model.SupabaseUser
import auth.model.SupabaseUserMetadata
import auth.model.UserPreferencesDto
import auth.platform.PlatformSignInProvider
import auth.platform.TokenStorage
import auth.service.AuthResult
import auth.service.SessionManager
import auth.service.SupabaseAuthService
import auth.service.SyncService
import common.util.platform.PlatformUtils
import database.repository.SettingsRepository
import io.mockk.MockKAnnotations
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class AuthRepositoryImplTest {

    private val service: SupabaseAuthService = mockk()
    private val tokenStorage: TokenStorage = mockk(relaxUnitFun = true)
    private val signInProvider: PlatformSignInProvider = mockk()
    private val settingsRepository: SettingsRepository = mockk(relaxUnitFun = true)
    private val syncService: SyncService = mockk(relaxUnitFun = true)

    private lateinit var repository: AuthRepositoryImpl

    private val testSession = SupabaseSessionResponse(
        accessToken = "test-access",
        refreshToken = "test-refresh",
        expiresIn = 3600,
        user = SupabaseUser(
            id = "user-123",
            email = "test@test.com",
            userMetadata = SupabaseUserMetadata(fullName = "Test User")
        )
    )

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        mockkObject(PlatformUtils)
        every { PlatformUtils.applyAppLocale(any()) } just runs
        mockkStatic("features.settings.ui.model.AvatarItemKt")
        coEvery { syncService.sync() } returns AuthResult.Success(Unit)
        every { tokenStorage.getAuthTokens() } returns null
        every { tokenStorage.getUserId() } answers { tokenStorage.getAuthTokens()?.userId }
        every { settingsRepository.getLocalDataOwner() } returns null
        every { settingsRepository.getAppLanguage() } returns null
        every { settingsRepository.getAppRegion() } returns null
        every { settingsRepository.getPreferencesOwner() } returns null
        every { settingsRepository.getSyncedLanguage() } returns null
        every { settingsRepository.isLanguageUnsaved() } returns false
        every { settingsRepository.isRegionUnsaved() } returns false
        repository =
            AuthRepositoryImpl(
                service,
                tokenStorage,
                signInProvider,
                settingsRepository,
                syncService,
                SessionManager(service, tokenStorage)
            )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // region restoreSession

    @Test
    fun `restoreSession emits LoggedIn when tokens exist`() {
        val tokens = AuthTokens(
            accessToken = "access",
            refreshToken = "refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        every { tokenStorage.getAuthTokens() } returns tokens

        repository.restoreSession()

        val state = repository.authState.value
        assertIs<AuthState.LoggedIn>(state)
        assertEquals("user-123", state.userId)
        assertEquals("Test User", state.displayName)
    }

    @Test
    fun `restoreSession emits LoggedOut when no tokens`() {
        every { tokenStorage.getAuthTokens() } returns null

        repository.restoreSession()

        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    // endregion

    // region signUpWithEmail

    @Test
    fun `signUpWithEmail stores tokens and emits LoggedIn on success`() = runTest {
        coEvery {
            service.signUpWithEmail("test@test.com", "password", "Test User")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        val result = repository.signUpWithEmail("test@test.com", "password", "Test User")

        assertIs<AuthResult.Success<Unit>>(result)
        verify {
            tokenStorage.saveTokens(
                AuthTokens(
                    accessToken = "test-access",
                    refreshToken = "test-refresh",
                    userId = "user-123",
                    displayName = "Test User"
                )
            )
        }
        val state = repository.authState.value
        assertIs<AuthState.LoggedIn>(state)
        assertEquals("user-123", state.userId)
        assertEquals("Test User", state.displayName)
        verify { settingsRepository.setUserAvatar(any()) }
    }

    // endregion

    // region signInWithEmail

    @Test
    fun `signInWithEmail fetches and applies preferences on success`() = runTest {
        val prefsDto = UserPreferencesDto(
            userId = "user-123",
            avatarKey = "boy_avatar_2",
            appLanguage = "pt-BR",
            appRegion = "BR"
        )
        coEvery {
            service.signInWithEmail("test@test.com", "password")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(listOf(prefsDto))

        val result = repository.signInWithEmail("test@test.com", "password")

        assertIs<AuthResult.Success<Unit>>(result)
        verify { settingsRepository.setUserAvatar("boy_avatar_2") }
        verify { settingsRepository.setAppLanguage("pt-BR") }
        verify { settingsRepository.setAppRegion("BR") }
    }

    @Test
    fun `signInWithEmail returns error on failure`() = runTest {
        coEvery {
            service.signInWithEmail("test@test.com", "wrong")
        } returns AuthResult.Error("Invalid credentials")

        val result = repository.signInWithEmail("test@test.com", "wrong")

        assertIs<AuthResult.Error>(result)
        assertEquals("Invalid credentials", result.message)
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    // endregion

    // region signInWithGoogle

    @Test
    fun `signInWithGoogle exchanges id token with supabase`() = runTest {
        coEvery {
            signInProvider.signInWithGoogle()
        } returns SignInResult.IdToken(token = "google-id-token", provider = "google")
        coEvery {
            service.signInWithIdToken("google", "google-id-token")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        val result = repository.signInWithGoogle()

        assertIs<AuthResult.Success<Unit>>(result)
        coVerify { service.signInWithIdToken("google", "google-id-token") }
        val state = repository.authState.value
        assertIs<AuthState.LoggedIn>(state)
    }

    @Test
    fun `signInWithGoogle refreshes OAuth session to get user info`() = runTest {
        coEvery {
            signInProvider.signInWithGoogle()
        } returns SignInResult.OAuthSession(
            accessToken = "oauth-access",
            refreshToken = "oauth-refresh"
        )
        coEvery {
            service.refreshToken("oauth-refresh")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        val result = repository.signInWithGoogle()

        assertIs<AuthResult.Success<Unit>>(result)
        coVerify { service.refreshToken("oauth-refresh") }
        val state = repository.authState.value
        assertIs<AuthState.LoggedIn>(state)
    }

    @Test
    fun `signInWithGoogle returns error when token exchange fails`() = runTest {
        coEvery {
            signInProvider.signInWithGoogle()
        } returns SignInResult.IdToken(token = "google-id-token", provider = "google")
        coEvery {
            service.signInWithIdToken("google", "google-id-token")
        } returns AuthResult.Error("Unacceptable audience")

        val result = repository.signInWithGoogle()

        assertIs<AuthResult.Error>(result)
        assertEquals("Unacceptable audience", result.message)
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    @Test
    fun `signInWithGoogle returns error when provider throws exception`() = runTest {
        coEvery {
            signInProvider.signInWithGoogle()
        } throws Exception("No credentials available")

        val result = repository.signInWithGoogle()

        assertIs<AuthResult.Error>(result)
        assertEquals("No credentials available", result.message)
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    // endregion

    // region signInWithApple

    @Test
    fun `signInWithApple returns error when provider throws exception`() = runTest {
        coEvery {
            signInProvider.signInWithApple()
        } throws Exception("Apple sign-in cancelled")

        val result = repository.signInWithApple()

        assertIs<AuthResult.Error>(result)
        assertEquals("Apple sign-in cancelled", result.message)
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    // endregion

    // region signOut

    @Test
    fun `signOut clears the avatar and emits LoggedOut`() = runTest {
        coEvery { syncService.signOut() } returns AuthResult.Success(Unit)

        val result = repository.signOut()

        assertIs<AuthResult.Success<Unit>>(result)
        verify { settingsRepository.clearUserAvatar() }
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    @Test
    fun `signOut emits LoggedOut even when the server does not answer`() = runTest {
        coEvery { syncService.signOut() } returns AuthResult.Error("Server error")

        val result = repository.signOut()

        assertIs<AuthResult.Error>(result)
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    // endregion

    // region deleteAccount

    @Test
    fun `deleteAccount clears the avatar and emits LoggedOut on success`() = runTest {
        coEvery { syncService.deleteAccount() } returns AuthResult.Success(Unit)

        val result = repository.deleteAccount()

        assertIs<AuthResult.Success<Unit>>(result)
        verify { settingsRepository.clearUserAvatar() }
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    @Test
    fun `deleteAccount keeps the user signed in on failure`() = runTest {
        every { tokenStorage.getAuthTokens() } returns AuthTokens("access", "refresh", "user-123", "Test User")
        coEvery { syncService.deleteAccount() } returns AuthResult.Error("Forbidden")
        repository.restoreSession()

        val result = repository.deleteAccount()

        assertIs<AuthResult.Error>(result)
        assertIs<AuthState.LoggedIn>(repository.authState.value)
        verify(exactly = 0) { settingsRepository.clearUserAvatar() }
    }

    // endregion

    // region session

    @Test
    fun `restoreSession records the signed-in account as owner of the local lists`() {
        every { tokenStorage.getAuthTokens() } returns AuthTokens("access", "refresh", "user-123", "Test User")

        repository.restoreSession()

        verify { settingsRepository.setLocalDataOwner("user-123") }
    }

    @Test
    fun `restoreSession keeps an owner that is already recorded`() {
        every { tokenStorage.getAuthTokens() } returns AuthTokens("access", "refresh", "user-123", "Test User")
        every { settingsRepository.getLocalDataOwner() } returns "someone-else"

        repository.restoreSession()

        verify(exactly = 0) { settingsRepository.setLocalDataOwner(any()) }
    }

    @Test
    fun `a session the server rejects emits LoggedOut`() = runTest {
        every { tokenStorage.getAuthTokens() } returns AuthTokens("old-access", "old-refresh", "user-123", "Test User")
        every { tokenStorage.getAccessToken() } returns "old-access"
        every { tokenStorage.getRefreshToken() } returns "old-refresh"
        coEvery { service.fetchUserPreferences("old-access", "user-123") } returns AuthResult.Error("expired", 401)
        coEvery { service.refreshToken("old-refresh") } returns AuthResult.Error("Invalid Refresh Token", 400)
        repository.restoreSession()

        repository.fetchAndApplyPreferences()

        assertIs<AuthState.LoggedOut>(repository.authState.value)
        verify { tokenStorage.clearTokens() }
    }

    // endregion

    // region fetchAndApplyPreferences

    @Test
    fun `fetchAndApplyPreferences keeps a newer device language and saves it to the cloud`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns
            AuthTokens("test-access", "test-refresh", "user-123", "Test User")
        every { settingsRepository.getUserAvatar() } returns "girl_avatar_3"
        every { settingsRepository.getAppLanguage() } returns "de-DE"
        every { settingsRepository.getAppRegion() } returns "ES"
        every { settingsRepository.isLanguageUnsaved() } returns true
        val cloud = UserPreferencesDto("user-123", "girl_avatar_3", "fr-FR", "ES")
        coEvery { service.fetchUserPreferences("test-access", "user-123") } returns AuthResult.Success(listOf(cloud))
        coEvery { service.upsertUserPreferences("test-access", any()) } returns AuthResult.Success(Unit)

        repository.fetchAndApplyPreferences()

        verify(exactly = 0) { settingsRepository.setAppLanguage(any()) }
        verify(exactly = 0) { PlatformUtils.applyAppLocale(any()) }
        coVerify { service.upsertUserPreferences("test-access", cloud.copy(appLanguage = "de-DE")) }
    }

    @Test
    fun `fetchAndApplyPreferences keeps the regional variant picked on the device`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns
            AuthTokens("test-access", "test-refresh", "user-123", "Test User")
        every { PlatformUtils.getAppLanguageOverride() } returns "es-MX"
        val cloud = UserPreferencesDto("user-123", "girl_avatar_3", "es-ES", "MX")
        coEvery { service.fetchUserPreferences("test-access", "user-123") } returns AuthResult.Success(listOf(cloud))

        repository.fetchAndApplyPreferences()

        verify { settingsRepository.setAppLanguage("es-ES") }
        verify { PlatformUtils.applyAppLocale("es-MX") }
    }

    @Test
    fun `fetchAndApplyPreferences applies remote values locally`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        val prefs = UserPreferencesDto(
            userId = "user-123",
            avatarKey = "girl_avatar_3",
            appLanguage = "es-ES",
            appRegion = "ES"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(listOf(prefs))

        repository.fetchAndApplyPreferences()

        verify { settingsRepository.setUserAvatar("girl_avatar_3") }
        verify { settingsRepository.setAppLanguage("es-ES") }
        verify { settingsRepository.setAppRegion("ES") }
        verify { PlatformUtils.applyAppLocale("es-ES") }
    }

    @Test
    fun `fetchAndApplyPreferences creates row with random avatar when none exists`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "pt-BR"
        every { settingsRepository.getAppRegion() } returns "BR"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.fetchAndApplyPreferences()

        coVerify {
            service.upsertUserPreferences(
                "test-access",
                match { dto ->
                    dto.userId == "user-123" &&
                        (
                            dto.avatarKey.startsWith("boy_avatar_") ||
                                dto.avatarKey.startsWith("girl_avatar_")
                            ) &&
                        dto.appLanguage == "pt-BR" &&
                        dto.appRegion == "BR"
                }
            )
        }
    }

    // endregion

    // region auth sync integration

    @Test
    fun `signUpWithEmail syncs on success`() = runTest {
        coEvery {
            service.signUpWithEmail("test@test.com", "password", "Test")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.signUpWithEmail("test@test.com", "password", "Test")

        coVerify { syncService.sync() }
    }

    @Test
    fun `signInWithEmail syncs on success`() = runTest {
        coEvery {
            service.signInWithEmail("test@test.com", "password")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.signInWithEmail("test@test.com", "password")

        coVerify { syncService.sync() }
    }

    // endregion

    // region syncPreferenceToRemote

    @Test
    fun `syncPreferenceToRemote sends correct dto`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        every { settingsRepository.getUserAvatar() } returns "boy_avatar_1"
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.syncPreferenceToRemote(language = "pt-BR")

        coVerify {
            service.upsertUserPreferences(
                "test-access",
                UserPreferencesDto(
                    userId = "user-123",
                    avatarKey = "boy_avatar_1",
                    appLanguage = "pt-BR",
                    appRegion = "US"
                )
            )
        }
    }

    // endregion

    // region updatePassword

    @Test
    fun `updatePassword delegates to service`() = runTest {
        coEvery { service.updatePassword("token", "newpass") } returns AuthResult.Success(Unit)

        val result = repository.updatePassword("token", "newpass")

        assertIs<AuthResult.Success<Unit>>(result)
        coVerify { service.updatePassword("token", "newpass") }
    }

    @Test
    fun `updatePassword returns error on failure`() = runTest {
        coEvery { service.updatePassword(any(), any()) } returns
            AuthResult.Error("Password update failed")

        val result = repository.updatePassword("token", "newpass")

        assertIs<AuthResult.Error>(result)
        assertEquals("Password update failed", result.message)
    }

    // endregion

    // region signUpWithEmail additional

    @Test
    fun `signUpWithEmail returns error on service failure`() = runTest {
        coEvery {
            service.signUpWithEmail("test@test.com", "password", "Test")
        } returns AuthResult.Error("Signup failed")

        val result = repository.signUpWithEmail("test@test.com", "password", "Test")

        assertIs<AuthResult.Error>(result)
        assertEquals("Signup failed", result.message)
        assertIs<AuthState.LoggedOut>(repository.authState.value)
    }

    // endregion

    // region signInWithApple additional

    @Test
    fun `signInWithApple exchanges id token with supabase on success`() = runTest {
        coEvery {
            signInProvider.signInWithApple()
        } returns SignInResult.IdToken(token = "apple-id-token", provider = "apple", nonce = "abc")
        coEvery {
            service.signInWithIdToken("apple", "apple-id-token", "abc")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        val result = repository.signInWithApple()

        assertIs<AuthResult.Success<Unit>>(result)
        coVerify { service.signInWithIdToken("apple", "apple-id-token", "abc") }
        val state = repository.authState.value
        assertIs<AuthState.LoggedIn>(state)
    }

    @Test
    fun `signInWithApple handles OAuth session by refreshing token`() = runTest {
        coEvery {
            signInProvider.signInWithApple()
        } returns SignInResult.OAuthSession(
            accessToken = "apple-access",
            refreshToken = "apple-refresh"
        )
        coEvery {
            service.refreshToken("apple-refresh")
        } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        val result = repository.signInWithApple()

        assertIs<AuthResult.Success<Unit>>(result)
        coVerify { service.refreshToken("apple-refresh") }
    }

    // endregion

    // region resetPassword

    @Test
    fun `resetPassword delegates to service`() = runTest {
        coEvery { service.resetPassword("test@test.com") } returns AuthResult.Success(Unit)

        val result = repository.resetPassword("test@test.com")

        assertIs<AuthResult.Success<Unit>>(result)
        coVerify { service.resetPassword("test@test.com") }
    }

    @Test
    fun `resetPassword returns error on failure`() = runTest {
        coEvery { service.resetPassword("test@test.com") } returns AuthResult.Error("Rate limited")

        val result = repository.resetPassword("test@test.com")

        assertIs<AuthResult.Error>(result)
        assertEquals("Rate limited", result.message)
    }

    // endregion

    // region fetchAndApplyPreferences additional

    @Test
    fun `fetchAndApplyPreferences returns early with null access token`() = runTest {
        every { tokenStorage.getAccessToken() } returns null

        repository.fetchAndApplyPreferences()

        coVerify(exactly = 0) { service.fetchUserPreferences(any(), any()) }
    }

    @Test
    fun `fetchAndApplyPreferences returns early with null auth tokens`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns null

        repository.fetchAndApplyPreferences()

        coVerify(exactly = 0) { service.fetchUserPreferences(any(), any()) }
    }

    @Test
    fun `fetchAndApplyPreferences does not crash on service error`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Error("Network error")

        repository.fetchAndApplyPreferences()

        verify(exactly = 0) { settingsRepository.setUserAvatar(any()) }
    }

    @Test
    fun `fetchAndApplyPreferences uses existing avatar when prefs empty and avatar already set`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery {
            service.fetchUserPreferences("test-access", "user-123")
        } returns AuthResult.Success(emptyList())
        every { settingsRepository.getUserAvatar() } returns "girl_avatar_2"
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.fetchAndApplyPreferences()

        coVerify {
            service.upsertUserPreferences(
                "test-access",
                match { it.avatarKey == "girl_avatar_2" }
            )
        }
    }

    // endregion

    // region syncPreferenceToRemote additional

    @Test
    fun `syncPreferenceToRemote returns early with null access token`() = runTest {
        every { tokenStorage.getAccessToken() } returns null

        repository.syncPreferenceToRemote(avatarKey = "test")

        coVerify(exactly = 0) { service.upsertUserPreferences(any(), any()) }
    }

    @Test
    fun `syncPreferenceToRemote returns early with null auth tokens`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns null

        repository.syncPreferenceToRemote(language = "pt-BR")

        coVerify(exactly = 0) { service.upsertUserPreferences(any(), any()) }
    }

    @Test
    fun `syncPreferenceToRemote overrides only avatar when specified`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        every { settingsRepository.getUserAvatar() } returns "boy_avatar_1"
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.syncPreferenceToRemote(avatarKey = "girl_avatar_3")

        coVerify {
            service.upsertUserPreferences(
                "test-access",
                UserPreferencesDto(
                    userId = "user-123",
                    avatarKey = "girl_avatar_3",
                    appLanguage = "en-US",
                    appRegion = "US"
                )
            )
        }
    }

    @Test
    fun `syncPreferenceToRemote overrides only region when specified`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        every { settingsRepository.getUserAvatar() } returns "boy_avatar_1"
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns "US"
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.syncPreferenceToRemote(region = "BR")

        coVerify {
            service.upsertUserPreferences(
                "test-access",
                UserPreferencesDto(
                    userId = "user-123",
                    avatarKey = "boy_avatar_1",
                    appLanguage = "en-US",
                    appRegion = "BR"
                )
            )
        }
    }

    // endregion

    // region createPreferencesOnSignUp additional

    @Test
    fun `createPreferencesOnSignUp returns early with null access token`() = runTest {
        every { tokenStorage.getAccessToken() } returns null

        repository.createPreferencesOnSignUp("avatar", "en-US", "US")

        coVerify(exactly = 0) { service.upsertUserPreferences(any(), any()) }
    }

    @Test
    fun `createPreferencesOnSignUp saves avatar locally and syncs to remote`() = runTest {
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns AuthTokens(
            accessToken = "test-access",
            refreshToken = "test-refresh",
            userId = "user-123",
            displayName = "Test User"
        )
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.createPreferencesOnSignUp("boy_avatar_1", "pt-BR", "BR")

        verify { settingsRepository.setUserAvatar("boy_avatar_1") }
        coVerify {
            service.upsertUserPreferences(
                "test-access",
                UserPreferencesDto(
                    userId = "user-123",
                    avatarKey = "boy_avatar_1",
                    appLanguage = "pt-BR",
                    appRegion = "BR"
                )
            )
        }
    }

    // endregion

    // region language saved to the cloud

    @Test
    fun `signUpWithEmail saves the device language when none was picked`() = runTest {
        assertSignUpSavesLanguage(stored = null, deviceLocale = "fr-FR", expected = "fr-FR")
    }

    @Test
    fun `signUpWithEmail saves the language of the same family for another region`() = runTest {
        assertSignUpSavesLanguage(stored = null, deviceLocale = "pt-PT", expected = "pt-BR")
    }

    @Test
    fun `signUpWithEmail saves English for a language the app does not ship`() = runTest {
        assertSignUpSavesLanguage(stored = null, deviceLocale = "nl-NL", expected = "en-US")
    }

    @Test
    fun `signUpWithEmail saves the picked language over the device language`() = runTest {
        assertSignUpSavesLanguage(stored = "ja-JP", deviceLocale = "fr-FR", expected = "ja-JP")
    }

    @Test
    fun `first sign-in without cloud preferences saves the device language`() = runTest {
        every { tokenStorage.getAuthTokens() } returns
            AuthTokens("test-access", "test-refresh", "user-123", "Test User")
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns null
        every { settingsRepository.getAppRegion() } returns "DE"
        every { PlatformUtils.getLocale() } returns "de-DE"
        coEvery { service.fetchUserPreferences("test-access", "user-123") } returns AuthResult.Success(emptyList())
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.fetchAndApplyPreferences()

        coVerify { service.upsertUserPreferences("test-access", match { it.appLanguage == "de-DE" }) }
    }

    private suspend fun assertSignUpSavesLanguage(stored: String?, deviceLocale: String, expected: String) {
        coEvery { service.signUpWithEmail(any(), any(), any()) } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns
            AuthTokens("test-access", "test-refresh", "user-123", "Test User")
        every { settingsRepository.getAppLanguage() } returns stored
        every { settingsRepository.getAppRegion() } returns "US"
        every { PlatformUtils.getLocale() } returns deviceLocale
        every { PlatformUtils.getUserLanguage() } returns deviceLocale.substringBefore("-")
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.signUpWithEmail("test@test.com", "password", "Test User")

        coVerify { service.upsertUserPreferences("test-access", match { it.appLanguage == expected }) }
    }

    @Test
    fun `signUpWithEmail saves the device region when none was picked`() = runTest {
        assertSignUpSavesRegion(stored = null, deviceCountry = "GB", expected = "GB")
    }

    @Test
    fun `signUpWithEmail saves US for a region the app does not offer`() = runTest {
        assertSignUpSavesRegion(stored = null, deviceCountry = "ZZ", expected = "US")
    }

    @Test
    fun `signUpWithEmail saves the picked region over the device region`() = runTest {
        assertSignUpSavesRegion(stored = "JP", deviceCountry = "GB", expected = "JP")
    }

    @Test
    fun `first sign-in without cloud preferences saves the device region`() = runTest {
        every { tokenStorage.getAuthTokens() } returns
            AuthTokens("test-access", "test-refresh", "user-123", "Test User")
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { settingsRepository.getUserAvatar() } returns null
        every { settingsRepository.getAppLanguage() } returns "de-DE"
        every { settingsRepository.getAppRegion() } returns null
        every { PlatformUtils.getUserCountry() } returns "AT"
        coEvery { service.fetchUserPreferences("test-access", "user-123") } returns AuthResult.Success(emptyList())
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.fetchAndApplyPreferences()

        coVerify { service.upsertUserPreferences("test-access", match { it.appRegion == "AT" }) }
    }

    private suspend fun assertSignUpSavesRegion(stored: String?, deviceCountry: String, expected: String) {
        coEvery { service.signUpWithEmail(any(), any(), any()) } returns AuthResult.Success(testSession)
        every { tokenStorage.getAccessToken() } returns "test-access"
        every { tokenStorage.getAuthTokens() } returns
            AuthTokens("test-access", "test-refresh", "user-123", "Test User")
        every { settingsRepository.getAppLanguage() } returns "en-US"
        every { settingsRepository.getAppRegion() } returns stored
        every { PlatformUtils.getUserCountry() } returns deviceCountry
        coEvery { service.upsertUserPreferences(any(), any()) } returns AuthResult.Success(Unit)

        repository.signUpWithEmail("test@test.com", "password", "Test User")

        coVerify { service.upsertUserPreferences("test-access", match { it.appRegion == expected }) }
    }

    // endregion
}
