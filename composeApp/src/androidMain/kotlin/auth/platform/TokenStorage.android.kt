package auth.platform

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import auth.model.AuthTokens
import co.touchlab.kermit.Logger
import io.sentry.kotlin.multiplatform.Sentry
import java.security.KeyStore

actual class TokenStorage(context: Context) {
    // Null when the Keystore is unusable: the app then runs signed out and stores no tokens.
    private val prefs: SharedPreferences? = openOrReset(context)

    private fun openOrReset(context: Context): SharedPreferences? = try {
        open(context)
    } catch (e: Exception) {
        // A restored backup brings the file back without its Keystore key, so it can never be read.
        report("token_storage_reset", e)
        try {
            context.deleteSharedPreferences(PREFS_NAME)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                .deleteEntry(MasterKeys.AES256_GCM_SPEC.keystoreAlias)
            open(context)
        } catch (retryError: Exception) {
            report("token_storage_unavailable", retryError)
            null
        }
    }

    private fun open(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
        PREFS_NAME,
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private fun report(event: String, error: Exception) {
        val report = "$event: ${error::class.simpleName}"
        Logger.w("TokenStorage") { report }
        Sentry.captureMessage(report)
    }

    actual fun saveTokens(tokens: AuthTokens) {
        // commit, not apply: a lost refresh token cannot be asked for again.
        prefs?.edit()
            ?.putString(KEY_ACCESS_TOKEN, tokens.accessToken)
            ?.putString(KEY_REFRESH_TOKEN, tokens.refreshToken)
            ?.putString(KEY_USER_ID, tokens.userId)
            ?.putString(KEY_DISPLAY_NAME, tokens.displayName)
            ?.commit()
    }

    actual fun getAccessToken(): String? = prefs?.getString(KEY_ACCESS_TOKEN, null)
    actual fun getRefreshToken(): String? = prefs?.getString(KEY_REFRESH_TOKEN, null)
    actual fun getUserId(): String? = prefs?.getString(KEY_USER_ID, null)
    actual fun getDisplayName(): String? = prefs?.getString(KEY_DISPLAY_NAME, null)

    actual fun clearTokens() {
        prefs?.edit()?.clear()?.apply()
    }

    actual fun getAuthTokens(): AuthTokens? {
        val accessToken = getAccessToken() ?: return null
        val refreshToken = getRefreshToken() ?: return null
        val userId = getUserId() ?: return null
        val displayName = getDisplayName() ?: return null
        return AuthTokens(accessToken, refreshToken, userId, displayName)
    }

    companion object {
        private const val PREFS_NAME = "cinetracker_auth"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_DISPLAY_NAME = "display_name"
    }
}
