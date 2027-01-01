package database.repository

import common.domain.models.util.ReviewPromptState
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun hasCompletedOnboarding(): Boolean
    fun setOnboardingCompleted()
    fun hasSeenDetailsOverlay(): Boolean
    fun setDetailsOverlaySeen()
    fun areEngagementRemindersEnabled(): Boolean
    fun setEngagementRemindersEnabled(enabled: Boolean)
    fun getAppLanguage(): String?

    /** Null goes back to following the phone. */
    fun setAppLanguage(languageTag: String?)

    /** Whether the system was last seen holding a language for this app alone. */
    fun hasOwnAppLanguage(): Boolean
    fun setHasOwnAppLanguage(value: Boolean)

    /** User id of the account that was signed in last: unsaved picks and [getSyncedLanguage] belong to it. */
    fun getPreferencesOwner(): String?
    fun setPreferencesOwner(userId: String)

    /** The language the account was last known to hold. */
    fun getSyncedLanguage(): String?
    fun setSyncedLanguage(languageTag: String?)

    /** Whether this device holds a language or region pick that is newer than the account's. */
    fun isLanguageUnsaved(): Boolean
    fun setLanguageUnsaved(value: Boolean)
    fun isRegionUnsaved(): Boolean
    fun setRegionUnsaved(value: Boolean)

    /** The stored language tag, again each time the language picker or the cloud preferences change it. */
    val appLanguageChanges: Flow<String?>

    /** Language the saved titles were last fetched in. */
    fun getSavedTitlesLanguage(): String?
    fun setSavedTitlesLanguage(languageTag: String)
    fun getAppRegion(): String?
    fun setAppRegion(regionCode: String)
    fun getUserAvatar(): String?
    fun setUserAvatar(avatarKey: String)
    fun clearUserAvatar()
    fun hasLocalChanges(): Boolean
    fun setHasLocalChanges(value: Boolean)

    /** User id whose account the local lists belong to; null for a guest or an install from before this was stored. */
    fun getLocalDataOwner(): String?
    fun setLocalDataOwner(userId: String?)

    /** Fingerprint of the cloud backup that the local lists already include. */
    fun getBackupHash(): String?
    fun setBackupHash(hash: String?)

    /** Fingerprint of an upload that may have reached the server without an answer. */
    fun getSendingBackupHash(): String?
    fun setSendingBackupHash(hash: String?)

    /** Custom list names by list id as of the last backup, to tell which phone renamed a list. */
    fun getSyncedListNames(): Map<Int, String>
    fun setSyncedListNames(names: Map<Int, String>)
    fun hasSeenAccountAnnouncement(): Boolean
    fun setAccountAnnouncementSeen()
    fun getReviewPromptState(): ReviewPromptState
    fun setReviewPromptState(state: ReviewPromptState)
}
