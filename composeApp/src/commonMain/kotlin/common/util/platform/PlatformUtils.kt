package common.util.platform

expect object PlatformUtils {
    val isIOS: Boolean
    val isDebugBuild: Boolean
    fun getUserLanguage(): String
    fun getUserCountry(): String
    fun getLocale(): String
    fun getDisplayCountry(isoCode: String): String
    fun applyAppLocale(languageTag: String)

    /**
     * The language set for this app alone, by the picker or the phone's settings. Null while the app follows the
     * phone, and always below Android 13.
     */
    fun getAppLanguageOverride(): String?

    /** False on iOS, where App Review guideline 5.6.1 disallows custom review prompts. */
    val showsReviewDialog: Boolean

    /** Opens the app's Google Play page, where the user can leave a review. Does nothing on iOS. */
    fun openStoreReview()

    /** True when the phone is set to show no animations. */
    fun isReduceMotionEnabled(): Boolean
}
