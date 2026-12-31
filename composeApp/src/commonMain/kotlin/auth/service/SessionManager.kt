package auth.service

import auth.model.AuthTokens
import auth.model.SupabaseSessionResponse
import auth.platform.TokenStorage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The only writer of the stored tokens, so they are never refreshed twice at once. */
class SessionManager(private val authService: SupabaseAuthService, private val tokenStorage: TokenStorage) {

    private val mutex = Mutex()

    /** What the user still has to be told about their backup. */
    val notice = MutableStateFlow<SyncNotice?>(null)

    /** Called when the server no longer accepts the session. */
    var onSignedOut: () -> Unit = {}

    suspend fun start(session: SupabaseSessionResponse) = mutex.withLock {
        save(session)
        notice.value = null
    }

    suspend fun clear() = mutex.withLock { tokenStorage.clearTokens() }

    /**
     * Runs [request] with the access token of [userId], refreshing it once if the server answers 401.
     * Refuses to run when somebody else, or nobody, is signed in.
     */
    suspend fun <T> authorized(userId: String, request: suspend (accessToken: String) -> AuthResult<T>): AuthResult<T> {
        val token = accessTokenOf(userId) ?: return AuthResult.Error(SIGNED_OUT)
        val result = request(token)
        if (result !is AuthResult.Error || result.statusCode != UNAUTHORIZED) return result
        refresh(staleToken = token)
        val fresh = accessTokenOf(userId)?.takeIf { it != token } ?: return result
        return request(fresh)
    }

    /** Returns a usable access token, or null if the session could not be renewed. */
    suspend fun refresh(staleToken: String? = tokenStorage.getAccessToken()): String? = mutex.withLock {
        val current = tokenStorage.getAccessToken() ?: return@withLock null
        if (current != staleToken) return@withLock current
        val refreshToken = tokenStorage.getRefreshToken() ?: return@withLock null
        // The server accepts a refresh token once: a cancelled caller must not lose the new one.
        withContext(NonCancellable) { renew(refreshToken) }
    }

    private suspend fun renew(refreshToken: String): String? =
        when (val result = authService.refreshToken(refreshToken)) {
            is AuthResult.Success -> {
                save(result.data)
                result.data.accessToken
            }
            is AuthResult.Error -> {
                // Anything else, such as being offline, keeps the session for a later attempt.
                if (result.statusCode in REFRESH_REJECTED) {
                    tokenStorage.clearTokens()
                    notice.value = SyncNotice.SIGN_IN_AGAIN
                    onSignedOut()
                }
                null
            }
        }

    private fun accessTokenOf(userId: String): String? =
        tokenStorage.getAccessToken()?.takeIf { tokenStorage.getUserId() == userId }

    private fun save(session: SupabaseSessionResponse) {
        tokenStorage.saveTokens(
            AuthTokens(
                accessToken = session.accessToken,
                refreshToken = session.refreshToken,
                userId = session.user.id,
                displayName = session.user.userMetadata?.getDisplayName() ?: ""
            )
        )
    }

    private companion object {
        const val SIGNED_OUT = "Signed out"
        const val UNAUTHORIZED = 401
        val REFRESH_REJECTED = setOf(400, 401, 403)
    }
}
