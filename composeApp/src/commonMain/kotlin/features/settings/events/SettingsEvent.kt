package features.settings.events

sealed class SettingsEvent {
    data object Refresh : SettingsEvent()
    data class NotificationPermissionResult(val granted: Boolean) : SettingsEvent()
    data object DisableNotifications : SettingsEvent()
    data object SignOut : SettingsEvent()
    data object DeleteAccount : SettingsEvent()
}
