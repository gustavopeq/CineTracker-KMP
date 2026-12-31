package features.settings.domain

import auth.model.AuthState
import auth.repository.AuthRepository
import common.util.platform.PlatformUtils
import database.repository.SettingsRepository
import features.settings.ui.model.DEFAULT_AVATAR_KEY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class LanguageItem(val tag: String, val displayName: String)

data class RegionItem(val code: String, val displayName: String)

class SettingsInteractor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val scope: CoroutineScope
) {

    private val _settingsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val settingsChanged: SharedFlow<Unit> = _settingsChanged

    fun getAppLanguage(): String = resolveLanguage(settingsRepository.getAppLanguage())

    /** The language the app is showing, again each time it changes. */
    fun getAppLanguageFlow(): Flow<String> =
        settingsRepository.appLanguageChanges.map { getAppLanguage() }.distinctUntilChanged()

    fun getSavedTitlesLanguage(): String? = settingsRepository.getSavedTitlesLanguage()

    fun setSavedTitlesLanguage(languageTag: String) = settingsRepository.setSavedTitlesLanguage(languageTag)

    fun setAppLanguage(languageTag: String) {
        val previousLanguage = getAppLanguage()
        settingsRepository.setAppLanguage(languageTag)
        if (previousLanguage != languageTag) {
            _settingsChanged.tryEmit(Unit)
            applyLanguage(languageTag, settingsRepository)
            settingsRepository.setLanguageUnsaved(true)
            syncIfLoggedIn { authRepository.syncPreferenceToRemote(language = languageTag) }
        }
    }

    /** Applies the stored pick again, for where only the app remembers it (Android 12 and older). */
    fun reapplyAppLanguage() {
        settingsRepository.getAppLanguage()?.let { PlatformUtils.applyAppLocale(it) }
    }

    /**
     * Takes over what was picked for the app in the phone's settings (iOS, Android 13+), which bypasses
     * [setAppLanguage]. Returns true when that changed the language, which is then still to be saved.
     */
    fun adoptSystemLanguage(): Boolean {
        val override = PlatformUtils.getAppLanguageOverride() ?: return followPhoneAgain()
        settingsRepository.setHasOwnAppLanguage(true)
        val picked = matchLanguage(override) ?: return false
        if (settingsRepository.getAppLanguage()?.let(::matchLanguage) == picked) return false

        takeSystemPick(picked)
        return true
    }

    /** "System default" in Android's settings: the app had a language of its own and no longer does. */
    private fun followPhoneAgain(): Boolean {
        if (!settingsRepository.hasOwnAppLanguage()) return false

        settingsRepository.setHasOwnAppLanguage(false)
        takeSystemPick(null)
        return true
    }

    private fun takeSystemPick(languageTag: String?) {
        settingsRepository.setAppLanguage(languageTag)
        settingsRepository.setLanguageUnsaved(true)
        _settingsChanged.tryEmit(Unit)
    }

    fun getAppRegion(): String = resolveRegion(settingsRepository.getAppRegion())

    fun setAppRegion(regionCode: String) {
        val previousRegion = getAppRegion()
        settingsRepository.setAppRegion(regionCode)
        if (previousRegion != regionCode) {
            _settingsChanged.tryEmit(Unit)
            settingsRepository.setRegionUnsaved(true)
            syncIfLoggedIn { authRepository.syncPreferenceToRemote(region = regionCode) }
        }
    }

    fun getUserAvatar(): String = settingsRepository.getUserAvatar() ?: DEFAULT_AVATAR_KEY

    fun setUserAvatar(avatarKey: String) {
        settingsRepository.setUserAvatar(avatarKey)
        _settingsChanged.tryEmit(Unit)
        syncIfLoggedIn { authRepository.syncPreferenceToRemote(avatarKey = avatarKey) }
    }

    private fun syncIfLoggedIn(action: suspend () -> Unit) {
        if (authRepository.authState.value is AuthState.LoggedIn) {
            scope.launch { action() }
        }
    }

    fun getSupportedLanguages(): List<LanguageItem> = SUPPORTED_LANGUAGES

    fun getSupportedRegions(): List<RegionItem> = supportedRegionCodes.map { code ->
        RegionItem(
            code = code,
            displayName = PlatformUtils.getDisplayCountry(code)
        )
    }.sortedBy { it.displayName }

    fun areNotificationsEnabled(): Boolean = settingsRepository.areEngagementRemindersEnabled()

    fun setNotificationsEnabled(enabled: Boolean) {
        settingsRepository.setEngagementRemindersEnabled(enabled)
    }

    companion object {
        /** The [stored] pick, else the device language when the app ships it, else English. */
        fun resolveLanguage(stored: String?): String = stored
            ?: matchLanguage(PlatformUtils.getLocale())
            ?: DEFAULT_LANGUAGE_TAG

        /** The [stored] pick, else the device country when the app offers it, else the US. */
        fun resolveRegion(stored: String?): String = stored
            ?: PlatformUtils.getUserCountry().takeIf { it in supportedRegionCodes }
            ?: DEFAULT_REGION_CODE

        /** Gives the app [language] on this device, noting whether the system now holds it (iOS, Android 13+). */
        fun applyLanguage(language: String, settingsRepository: SettingsRepository) {
            PlatformUtils.applyAppLocale(localeToApply(language))
            settingsRepository.setHasOwnAppLanguage(PlatformUtils.getAppLanguageOverride() != null)
        }

        /**
         * What to hand to [PlatformUtils.applyAppLocale] for [language]: the app's current override when it
         * is a variant of it (es-MX for es-ES), so that a pick made in the phone's settings survives.
         */
        fun localeToApply(language: String): String = PlatformUtils.getAppLanguageOverride()
            ?.takeIf { matchLanguage(it) == language }
            ?: language

        /** The shipped language for [tag]: the same tag, else the same language, else null. */
        private fun matchLanguage(tag: String): String? = tag.takeIf { it in supportedLanguageTags }
            ?: supportedLanguageTags.firstOrNull { it.substringBefore("-") == tag.substringBefore("-") }

        private const val DEFAULT_LANGUAGE_TAG = "en-US"
        private const val DEFAULT_REGION_CODE = "US"

        private val SUPPORTED_LANGUAGES = listOf(
            LanguageItem(DEFAULT_LANGUAGE_TAG, "English"),
            LanguageItem("es-ES", "Espa\u00f1ol"),
            LanguageItem("pt-BR", "Portugu\u00eas"),
            LanguageItem("fr-FR", "Fran\u00e7ais"),
            LanguageItem("de-DE", "Deutsch"),
            LanguageItem("it-IT", "Italiano"),
            LanguageItem("ja-JP", "日本語"),
            LanguageItem("ko-KR", "한국어"),
            LanguageItem("zh-CN", "简体中文"),
            LanguageItem("ru-RU", "Русский")
        )

        private val supportedLanguageTags = SUPPORTED_LANGUAGES.map { it.tag }.toSet()

        private val supportedRegionCodes = listOf(
            "US", "CA", "GB", "IE", "AU", "NZ",
            "BR", "PT", "ES", "MX", "AR", "CL", "CO", "PE", "VE", "EC", "BO", "PY", "UY", "CR", "PR",
            "FR", "DE", "IT", "NL", "BE", "AT", "CH",
            "JP", "KR", "IN", "CN",
            "SE", "NO", "DK", "FI",
            "PL", "RU", "ZA", "TR"
        )
    }
}
