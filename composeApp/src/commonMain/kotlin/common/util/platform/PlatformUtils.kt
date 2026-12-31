package common.util.platform

expect object PlatformUtils {
    val isIOS: Boolean
    val isDebugBuild: Boolean
    fun getUserLanguage(): String
    fun getUserCountry(): String
    fun getLocale(): String
    fun getDisplayCountry(isoCode: String): String
    fun applyAppLocale(languageTag: String)

    /** The language set for this app alone, by the picker or the iOS Settings app. Always null on Android. */
    fun getAppLanguageOverride(): String?
}
