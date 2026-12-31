package auth.platform

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import auth.model.SignInResult
import auth.service.AUTH_CALLBACK_URL
import co.touchlab.kermit.Logger
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.projects.cinetracker.BuildKonfig
import io.sentry.kotlin.multiplatform.Sentry
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Credential Manager needs an Activity: with the application context it fails on Android 9 to 13.
private var activityRef = WeakReference<Activity>(null)

fun initSignIn(activity: Activity) {
    activityRef = WeakReference(activity)
}

private val playServicesStatusCode = Regex("""\[\d+]""")

/**
 * What to log for a failed Google sign-in, or null when the user just closed the sheet.
 * Only the error type and status code: messages can carry account details.
 */
internal fun googleSignInFailureReport(error: Exception): String? {
    val code = error.message?.let { playServicesStatusCode.find(it)?.value }
    // A cancellation with a status code is a configuration error, not the user.
    if (error is GetCredentialCancellationException && code == null) return null
    val type = (error as? GetCredentialException)?.type?.substringAfterLast('.') ?: error::class.simpleName
    return listOfNotNull("google_sign_in_failed:", type, code).joinToString(" ")
}

actual class PlatformSignInProvider(private val context: Context) {

    actual suspend fun signInWithGoogle(): SignInResult = try {
        val activity = checkNotNull(activityRef.get()) { "No activity for Google sign-in" }

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(BuildKonfig.GOOGLE_WEB_CLIENT_ID).build())
            .build()

        val result = CredentialManager.create(activity).getCredential(activity, request)
        val idToken = GoogleIdTokenCredential.createFrom(result.credential.data).idToken

        SignInResult.IdToken(token = idToken, provider = "google")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        googleSignInFailureReport(e)?.let { report ->
            Logger.w("SignIn") { report }
            Sentry.captureMessage(report)
        }
        throw e
    }

    actual suspend fun signInWithApple(): SignInResult {
        val deferred = AuthCallbackHandler.createPendingResult()

        val authUrl = "${BuildKonfig.SUPABASE_URL}/auth/v1/authorize" +
            "?provider=apple" +
            "&redirect_to=$AUTH_CALLBACK_URL"

        withContext(Dispatchers.Main) {
            val intent = CustomTabsIntent.Builder().build()
            intent.launchUrl(context, Uri.parse(authUrl))
        }

        val fragment = deferred.await()
        val params = parseFragment(fragment)
        val accessToken = params["access_token"]
            ?: throw Exception("Missing access_token in callback")
        val refreshToken = params["refresh_token"]
            ?: throw Exception("Missing refresh_token in callback")

        return SignInResult.OAuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken
        )
    }

    private fun parseFragment(fragment: String): Map<String, String> = fragment.split("&").associate {
        val parts = it.split("=", limit = 2)
        parts[0] to (parts.getOrNull(1) ?: "")
    }
}
