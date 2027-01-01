package database.repository

import com.russhwolf.settings.Settings
import common.domain.models.util.ReviewPromptState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

class SettingsRepositoryImpl(private val settings: Settings) : SettingsRepository {

    private val appLanguage = MutableStateFlow(settings.getStringOrNull(KEY_APP_LANGUAGE))
    override val appLanguageChanges: Flow<String?> = appLanguage.asStateFlow()

    override fun hasCompletedOnboarding(): Boolean = settings.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    override fun setOnboardingCompleted() {
        settings.putBoolean(KEY_ONBOARDING_COMPLETED, true)
    }

    override fun hasSeenDetailsOverlay(): Boolean = settings.getBoolean(KEY_DETAILS_OVERLAY_SEEN, false)

    override fun setDetailsOverlaySeen() {
        settings.putBoolean(KEY_DETAILS_OVERLAY_SEEN, true)
    }

    override fun areEngagementRemindersEnabled(): Boolean = settings.getBoolean(KEY_ENGAGEMENT_REMINDERS_ENABLED, false)

    override fun setEngagementRemindersEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_ENGAGEMENT_REMINDERS_ENABLED, enabled)
    }

    override fun getAppLanguage(): String? = settings.getStringOrNull(KEY_APP_LANGUAGE)

    override fun setAppLanguage(languageTag: String?) {
        putOrRemove(KEY_APP_LANGUAGE, languageTag)
        appLanguage.value = languageTag
    }

    override fun hasOwnAppLanguage(): Boolean = settings.getBoolean(KEY_HAS_OWN_APP_LANGUAGE, false)

    override fun setHasOwnAppLanguage(value: Boolean) {
        settings.putBoolean(KEY_HAS_OWN_APP_LANGUAGE, value)
    }

    override fun getPreferencesOwner(): String? = settings.getStringOrNull(KEY_PREFERENCES_OWNER)

    override fun setPreferencesOwner(userId: String) {
        settings.putString(KEY_PREFERENCES_OWNER, userId)
    }

    override fun getSyncedLanguage(): String? = settings.getStringOrNull(KEY_SYNCED_LANGUAGE)

    override fun setSyncedLanguage(languageTag: String?) = putOrRemove(KEY_SYNCED_LANGUAGE, languageTag)

    override fun isLanguageUnsaved(): Boolean = settings.getBoolean(KEY_LANGUAGE_UNSAVED, false)

    override fun setLanguageUnsaved(value: Boolean) {
        settings.putBoolean(KEY_LANGUAGE_UNSAVED, value)
    }

    override fun isRegionUnsaved(): Boolean = settings.getBoolean(KEY_REGION_UNSAVED, false)

    override fun setRegionUnsaved(value: Boolean) {
        settings.putBoolean(KEY_REGION_UNSAVED, value)
    }

    override fun getSavedTitlesLanguage(): String? = settings.getStringOrNull(KEY_SAVED_TITLES_LANGUAGE)

    override fun setSavedTitlesLanguage(languageTag: String) {
        settings.putString(KEY_SAVED_TITLES_LANGUAGE, languageTag)
    }

    override fun getAppRegion(): String? = settings.getStringOrNull(KEY_APP_REGION)

    override fun setAppRegion(regionCode: String) {
        settings.putString(KEY_APP_REGION, regionCode)
    }

    override fun getUserAvatar(): String? = settings.getStringOrNull(KEY_USER_AVATAR)

    override fun setUserAvatar(avatarKey: String) {
        settings.putString(KEY_USER_AVATAR, avatarKey)
    }

    override fun clearUserAvatar() {
        settings.remove(KEY_USER_AVATAR)
    }

    override fun hasLocalChanges(): Boolean = settings.getBoolean(KEY_HAS_LOCAL_CHANGES, false)

    override fun setHasLocalChanges(value: Boolean) {
        settings.putBoolean(KEY_HAS_LOCAL_CHANGES, value)
    }

    override fun getLocalDataOwner(): String? = settings.getStringOrNull(KEY_LOCAL_DATA_OWNER)

    override fun setLocalDataOwner(userId: String?) = putOrRemove(KEY_LOCAL_DATA_OWNER, userId)

    override fun getBackupHash(): String? = settings.getStringOrNull(KEY_BACKUP_HASH)

    override fun setBackupHash(hash: String?) = putOrRemove(KEY_BACKUP_HASH, hash)

    override fun getSendingBackupHash(): String? = settings.getStringOrNull(KEY_BACKUP_HASH_SENDING)

    override fun setSendingBackupHash(hash: String?) = putOrRemove(KEY_BACKUP_HASH_SENDING, hash)

    override fun getSyncedListNames(): Map<Int, String> = settings.getStringOrNull(KEY_SYNCED_LIST_NAMES)
        ?.let { runCatching { Json.decodeFromString<Map<Int, String>>(it) }.getOrNull() }
        .orEmpty()

    override fun setSyncedListNames(names: Map<Int, String>) =
        putOrRemove(KEY_SYNCED_LIST_NAMES, names.takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) })

    private fun putOrRemove(key: String, value: String?) {
        if (value == null) settings.remove(key) else settings.putString(key, value)
    }

    override fun hasSeenAccountAnnouncement(): Boolean = settings.getBoolean(KEY_ACCOUNT_ANNOUNCEMENT_SEEN, false)

    override fun setAccountAnnouncementSeen() {
        settings.putBoolean(KEY_ACCOUNT_ANNOUNCEMENT_SEEN, true)
    }

    override fun getReviewPromptState(): ReviewPromptState = settings.getStringOrNull(KEY_REVIEW_PROMPT)
        ?.let { runCatching { Json.decodeFromString<ReviewPromptState>(it) }.getOrNull() }
        ?: ReviewPromptState()

    override fun setReviewPromptState(state: ReviewPromptState) {
        settings.putString(KEY_REVIEW_PROMPT, Json.encodeToString(state))
    }

    companion object {
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_DETAILS_OVERLAY_SEEN = "details_overlay_seen"
        private const val KEY_ENGAGEMENT_REMINDERS_ENABLED = "engagement_reminders_enabled"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_HAS_OWN_APP_LANGUAGE = "has_own_app_language"
        private const val KEY_PREFERENCES_OWNER = "preferences_owner"
        private const val KEY_SYNCED_LANGUAGE = "synced_language"
        private const val KEY_LANGUAGE_UNSAVED = "language_unsaved"
        private const val KEY_REGION_UNSAVED = "region_unsaved"
        private const val KEY_SAVED_TITLES_LANGUAGE = "saved_titles_language"
        private const val KEY_APP_REGION = "app_region"
        private const val KEY_USER_AVATAR = "user_avatar"
        private const val KEY_HAS_LOCAL_CHANGES = "has_local_changes"
        private const val KEY_LOCAL_DATA_OWNER = "local_data_owner"
        private const val KEY_BACKUP_HASH = "backup_hash"
        private const val KEY_BACKUP_HASH_SENDING = "backup_hash_sending"
        private const val KEY_SYNCED_LIST_NAMES = "synced_list_names"
        private const val KEY_ACCOUNT_ANNOUNCEMENT_SEEN = "account_announcement_seen"
        private const val KEY_REVIEW_PROMPT = "review_prompt"
    }
}
