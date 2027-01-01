package common.util.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import co.touchlab.kermit.Logger
import com.projects.cinetracker.BuildConfig
import java.util.Locale

private const val TAG = "PlatformUtils"
private const val PLAY_STORE_PACKAGE = "com.android.vending"

/** Not the context's package name, which debug builds suffix. */
private const val STORE_PAGE_URL = "https://play.google.com/store/apps/details?id=gustavo.projects.restapi"

private var platformContext: Context? = null

/** Gives [PlatformUtils] the context it needs to read the phone's own locales. */
fun initPlatformUtils(context: Context) {
    platformContext = context.applicationContext
}

actual object PlatformUtils {
    actual val isIOS: Boolean = false
    actual val isDebugBuild: Boolean = BuildConfig.DEBUG
    actual fun getUserLanguage(): String = Locale.getDefault().language

    /**
     * The first country among the phone's own locales, or "" when none has one. [Locale.getDefault] is not
     * used because the language picked for the app replaces it.
     */
    actual fun getUserCountry(): String {
        val context = platformContext ?: return ""
        val locales = LocaleManagerCompat.getSystemLocales(context)

        return (0 until locales.size())
            .firstNotNullOfOrNull { index -> locales[index]?.country?.ifEmpty { null } }
            .orEmpty()
    }
    actual fun getLocale(): String {
        val language = getUserLanguage()
        val country = Locale.getDefault().country

        return "$language-$country"
    }
    actual fun getDisplayCountry(isoCode: String): String =
        Locale("", isoCode).getDisplayCountry(Locale.getDefault()).ifEmpty { isoCode }
    actual fun applyAppLocale(languageTag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
    }

    /** Null below Android 13, where the phone's settings have no per-app language to read. */
    actual fun getAppLanguageOverride(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val context = platformContext ?: return null

        return LocaleManagerCompat.getApplicationLocales(context)[0]?.toLanguageTag()
    }

    actual val showsReviewDialog: Boolean = true

    actual fun openStoreReview() {
        val context = platformContext ?: return
        val storePage = Intent(Intent.ACTION_VIEW, STORE_PAGE_URL.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(Intent(storePage).setPackage(PLAY_STORE_PACKAGE))
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(storePage)
            } catch (exception: ActivityNotFoundException) {
                Logger.e(TAG, exception) { "No app can open the store page" }
            }
        }
    }

    actual fun isReduceMotionEnabled(): Boolean {
        val resolver = platformContext?.contentResolver ?: return false

        return Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
