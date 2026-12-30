package database.repository

interface SettingsRepository {
    fun hasCompletedOnboarding(): Boolean
    fun setOnboardingCompleted()
    fun hasSeenDetailsOverlay(): Boolean
    fun setDetailsOverlaySeen()
    fun areEngagementRemindersEnabled(): Boolean
    fun setEngagementRemindersEnabled(enabled: Boolean)
    fun getAppLanguage(): String?
    fun setAppLanguage(languageTag: String)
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
}
