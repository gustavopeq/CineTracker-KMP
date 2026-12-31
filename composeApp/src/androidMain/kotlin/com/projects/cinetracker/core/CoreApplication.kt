package com.projects.cinetracker.core

import android.app.Application
import android.os.Build
import com.projects.cinetracker.BuildKonfig
import common.util.platform.AppNotifications
import common.util.platform.PlatformUtils
import common.util.platform.initNotifications
import common.util.platform.initPlatformUtils
import core.di.KoinInitializer
import database.repository.SettingsRepository
import features.settings.domain.SettingsInteractor
import io.sentry.kotlin.multiplatform.Sentry
import org.koin.mp.KoinPlatform

class CoreApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initPlatformUtils(this@CoreApplication)
        KoinInitializer(this@CoreApplication).init()
        initSentry()
        initNotifications(this@CoreApplication)
        rescheduleEngagementRemindersIfEnabled()
        restoreAppLanguage()
    }

    /** Android 13+ keeps the pick itself, and the user may have changed it in the phone's settings. */
    private fun restoreAppLanguage() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            KoinPlatform.getKoin().get<SettingsInteractor>().reapplyAppLanguage()
        }
    }

    private fun rescheduleEngagementRemindersIfEnabled() {
        val settingsRepository: SettingsRepository = KoinPlatform.getKoin().get()
        if (settingsRepository.areEngagementRemindersEnabled()) {
            AppNotifications.scheduleEngagementReminders()
        }
    }

    private fun initSentry() {
        val dsn = BuildKonfig.SENTRY_DSN
        if (dsn.isNotEmpty()) {
            Sentry.init { options ->
                options.dsn = dsn
                options.environment = if (PlatformUtils.isDebugBuild) "debug" else "release"
                options.debug = false
            }
        }
    }
}
