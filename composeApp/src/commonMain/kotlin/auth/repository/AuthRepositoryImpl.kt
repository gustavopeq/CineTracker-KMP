package auth.repository

import auth.model.AuthState
import auth.model.SignInResult
import auth.model.SupabaseSessionResponse
import auth.model.UserPreferencesDto
import auth.platform.PlatformSignInProvider
import auth.platform.TokenStorage
import auth.service.AuthResult
import auth.service.SessionManager
import auth.service.SupabaseAuthService
import auth.service.SyncService
import co.touchlab.kermit.Logger
import database.repository.SettingsRepository
import features.settings.domain.SettingsInteractor
import features.settings.ui.model.DEFAULT_AVATAR_KEY
import features.settings.ui.model.getRandomAvatar
import io.sentry.kotlin.multiplatform.Sentry
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AuthRepositoryImpl(
    private val service: SupabaseAuthService,
    private val tokenStorage: TokenStorage,
    private val signInProvider: PlatformSignInProvider,
    private val settingsRepository: SettingsRepository,
    private val syncService: SyncService,
    private val sessionManager: SessionManager
) : AuthRepository {

    private val log = Logger.withTag("AuthRepository")
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    init {
        sessionManager.onSignedOut = {
            settingsRepository.clearUserAvatar()
            _authState.value = AuthState.LoggedOut
        }
    }

    override fun restoreSession() {
        val tokens = tokenStorage.getAuthTokens()
        if (tokens != null) {
            // Installs from before the owner was stored: the lists belong to the signed-in account.
            if (settingsRepository.getLocalDataOwner() == null) settingsRepository.setLocalDataOwner(tokens.userId)
            claimPreferences(tokens.userId)
            _authState.value = AuthState.LoggedIn(
                userId = tokens.userId,
                displayName = tokens.displayName
            )
        } else {
            _authState.value = AuthState.LoggedOut
        }
    }

    override suspend fun signUpWithEmail(email: String, password: String, name: String): AuthResult<Unit> =
        when (val result = service.signUpWithEmail(email, password, name)) {
            is AuthResult.Success -> {
                sessionManager.start(result.data)
                claimPreferences(result.data.user.id)
                createPreferencesOnSignUp(
                    avatarKey = getRandomAvatar(),
                    language = SettingsInteractor.resolveLanguage(settingsRepository.getAppLanguage()),
                    region = SettingsInteractor.resolveRegion(settingsRepository.getAppRegion())
                )
                emitLoggedIn(result.data)
                syncService.sync()
                AuthResult.Success(Unit)
            }
            is AuthResult.Error -> result
        }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<Unit> =
        when (val result = service.signInWithEmail(email, password)) {
            is AuthResult.Success -> {
                sessionManager.start(result.data)
                claimPreferences(result.data.user.id)
                fetchAndApplyPreferences()
                emitLoggedIn(result.data)
                syncService.sync()
                AuthResult.Success(Unit)
            }
            is AuthResult.Error -> result
        }

    override suspend fun signInWithGoogle(): AuthResult<Unit> = try {
        handlePlatformSignIn(signInProvider.signInWithGoogle()).also { result ->
            // No server message here: it can carry client IDs or account details.
            if (result is AuthResult.Error) Sentry.captureMessage("google_sign_in_failed: token_exchange")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.e { "Google sign-in failed: ${e::class.simpleName}" }
        AuthResult.Error(e.message ?: "Google sign-in failed")
    }

    override suspend fun signInWithApple(): AuthResult<Unit> = try {
        handlePlatformSignIn(signInProvider.signInWithApple())
    } catch (e: Exception) {
        AuthResult.Error(e.message ?: "Apple sign-in failed")
    }

    override suspend fun signOut(): AuthResult<Unit> {
        val result = syncService.signOut()
        settingsRepository.clearUserAvatar()
        _authState.value = AuthState.LoggedOut
        return result
    }

    override suspend fun deleteAccount(): AuthResult<Unit> {
        val result = syncService.deleteAccount()
        if (result is AuthResult.Success) {
            settingsRepository.clearUserAvatar()
            _authState.value = AuthState.LoggedOut
        }
        return result
    }

    override suspend fun resetPassword(email: String): AuthResult<Unit> = service.resetPassword(email)

    override suspend fun updatePassword(accessToken: String, newPassword: String): AuthResult<Unit> =
        service.updatePassword(accessToken, newPassword)

    override suspend fun fetchAndApplyPreferences() {
        val userId = tokenStorage.getUserId() ?: return
        when (val result = sessionManager.authorized(userId) { service.fetchUserPreferences(it, userId) }) {
            is AuthResult.Success -> {
                val prefs = result.data.firstOrNull()
                if (prefs != null) {
                    settingsRepository.setUserAvatar(prefs.avatarKey)
                    applyAccountPreferences(prefs)
                    saveUnsavedPicks()
                } else {
                    val currentAvatar = settingsRepository.getUserAvatar() ?: getRandomAvatar()
                    val currentLanguage = SettingsInteractor.resolveLanguage(settingsRepository.getAppLanguage())
                    val currentRegion = SettingsInteractor.resolveRegion(settingsRepository.getAppRegion())
                    createPreferencesOnSignUp(
                        avatarKey = currentAvatar,
                        language = currentLanguage,
                        region = currentRegion
                    )
                }
            }
            is AuthResult.Error -> {
                log.e { "Failed to fetch preferences: HTTP ${result.statusCode ?: "none"}" }
            }
        }
    }

    override suspend fun syncPreferenceToRemote(avatarKey: String?, language: String?, region: String?) {
        val userId = tokenStorage.getUserId() ?: return
        val dto = UserPreferencesDto(
            userId = userId,
            avatarKey = avatarKey ?: settingsRepository.getUserAvatar() ?: DEFAULT_AVATAR_KEY,
            appLanguage = language ?: settingsRepository.getAppLanguage(),
            appRegion = region ?: settingsRepository.getAppRegion()
        )
        when (val result = sessionManager.authorized(userId) { service.upsertUserPreferences(it, dto) }) {
            is AuthResult.Success -> {
                markSaved(dto)
                log.d { "Preferences synced to remote" }
            }
            is AuthResult.Error -> log.e { "Failed to sync preferences: HTTP ${result.statusCode ?: "none"}" }
        }
    }

    override suspend fun createPreferencesOnSignUp(avatarKey: String, language: String, region: String) {
        val userId = tokenStorage.getUserId() ?: return
        settingsRepository.setUserAvatar(avatarKey)
        val dto = UserPreferencesDto(
            userId = userId,
            avatarKey = avatarKey,
            appLanguage = language,
            appRegion = region
        )
        when (val result = sessionManager.authorized(userId) { service.upsertUserPreferences(it, dto) }) {
            is AuthResult.Success -> {
                markSaved(dto)
                log.d { "Preferences created on sign-up" }
            }
            is AuthResult.Error -> log.e { "Failed to create preferences: HTTP ${result.statusCode ?: "none"}" }
        }
    }

    /**
     * The same account coming back keeps the picks made while it was signed out. Any other account starts
     * without them, so that its own settings are applied.
     */
    private fun claimPreferences(userId: String) {
        if (settingsRepository.getPreferencesOwner() == userId) return

        settingsRepository.setPreferencesOwner(userId)
        settingsRepository.setSyncedLanguage(null)
        settingsRepository.setLanguageUnsaved(false)
        settingsRepository.setRegionUnsaved(false)
    }

    private fun applyAccountPreferences(prefs: UserPreferencesDto) {
        prefs.appLanguage?.let { language ->
            // An account language that has not changed does not override "System default".
            val followsPhone = settingsRepository.getAppLanguage() == null &&
                language == settingsRepository.getSyncedLanguage()
            if (!followsPhone && !settingsRepository.isLanguageUnsaved()) {
                settingsRepository.setSyncedLanguage(language)
                settingsRepository.setAppLanguage(language)
                SettingsInteractor.applyLanguage(language, settingsRepository)
            }
        }
        prefs.appRegion?.let { region ->
            if (!settingsRepository.isRegionUnsaved()) settingsRepository.setAppRegion(region)
        }
    }

    /** Retries picks that did not reach the account, such as ones made offline or in the phone's settings. */
    private suspend fun saveUnsavedPicks() {
        val languageUnsaved = settingsRepository.isLanguageUnsaved()
        if (!languageUnsaved && !settingsRepository.isRegionUnsaved()) return

        val language = SettingsInteractor.resolveLanguage(settingsRepository.getAppLanguage())
        syncPreferenceToRemote(language = language.takeIf { languageUnsaved })
    }

    /** Notes what the account now holds. A pick made while it was being saved stays unsaved. */
    private fun markSaved(dto: UserPreferencesDto) {
        dto.appLanguage?.let { language ->
            settingsRepository.setSyncedLanguage(language)
            if (language == SettingsInteractor.resolveLanguage(settingsRepository.getAppLanguage())) {
                settingsRepository.setLanguageUnsaved(false)
            }
        }
        if (dto.appRegion == settingsRepository.getAppRegion()) settingsRepository.setRegionUnsaved(false)
    }

    private suspend fun handlePlatformSignIn(signInResult: SignInResult): AuthResult<Unit> {
        val sessionResult = when (signInResult) {
            is SignInResult.IdToken -> {
                service.signInWithIdToken(
                    signInResult.provider,
                    signInResult.token,
                    signInResult.nonce
                )
            }
            is SignInResult.OAuthSession -> {
                service.refreshToken(signInResult.refreshToken)
            }
        }
        return when (sessionResult) {
            is AuthResult.Success -> {
                sessionManager.start(sessionResult.data)
                claimPreferences(sessionResult.data.user.id)
                fetchAndApplyPreferences()
                emitLoggedIn(sessionResult.data)
                syncService.sync()
                AuthResult.Success(Unit)
            }
            is AuthResult.Error -> sessionResult
        }
    }

    private fun emitLoggedIn(session: SupabaseSessionResponse) {
        val displayName = session.user.userMetadata?.getDisplayName() ?: ""
        _authState.value = AuthState.LoggedIn(
            userId = session.user.id,
            displayName = displayName
        )
    }
}
