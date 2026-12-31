package common.util.platform

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import com.projects.cinetracker.BuildConfig
import java.util.Locale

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
    actual fun getAppLanguageOverride(): String? = null
}
