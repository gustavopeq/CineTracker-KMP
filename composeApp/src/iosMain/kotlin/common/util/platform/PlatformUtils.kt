package common.util.platform

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import platform.Foundation.NSBundle
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.countryCode
import platform.Foundation.currentLocale
import platform.Foundation.localizedStringForCountryCode
import platform.Foundation.preferredLanguages
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

const val DEFAULT_LANGUAGE = "en"
const val DEFAULT_COUNTRY = "US"
private const val APPLE_LANGUAGES_KEY = "AppleLanguages"

actual object PlatformUtils {
    actual val isIOS: Boolean = true

    @OptIn(ExperimentalNativeApi::class)
    actual val isDebugBuild: Boolean = Platform.isDebugBinary
    actual fun getUserLanguage(): String {
        val languageTag = (NSLocale.preferredLanguages.firstOrNull() as String?)
        return languageTag?.split("-")?.first() ?: DEFAULT_LANGUAGE
    }
    actual fun getUserCountry(): String = NSLocale.currentLocale.countryCode ?: DEFAULT_COUNTRY
    actual fun getLocale(): String {
        val locale = (NSLocale.preferredLanguages.firstOrNull() as String?)
        val language = getUserLanguage()
        val country = getUserCountry()

        return locale ?: "$language-$country"
    }
    actual fun getDisplayCountry(isoCode: String): String {
        val preferredLanguage = (NSLocale.preferredLanguages.firstOrNull() as String?) ?: "en"
        val locale = NSLocale(localeIdentifier = preferredLanguage)
        return locale.localizedStringForCountryCode(isoCode) ?: isoCode
    }
    actual fun applyAppLocale(languageTag: String) {
        NSUserDefaults.standardUserDefaults.setObject(listOf(languageTag), forKey = APPLE_LANGUAGES_KEY)
        NSUserDefaults.standardUserDefaults.synchronize()
        AppNotifications.rescheduleEngagementRemindersIfEnabled()
    }
    actual fun getAppLanguageOverride(): String? {
        val bundleId = NSBundle.mainBundle.bundleIdentifier ?: return null
        val appDefaults = NSUserDefaults.standardUserDefaults.persistentDomainForName(bundleId)
        return (appDefaults?.get(APPLE_LANGUAGES_KEY) as? List<*>)?.firstOrNull() as? String
    }

    actual val showsReviewDialog: Boolean = false

    actual fun openStoreReview() = Unit

    actual fun isReduceMotionEnabled(): Boolean = UIAccessibilityIsReduceMotionEnabled()
}
