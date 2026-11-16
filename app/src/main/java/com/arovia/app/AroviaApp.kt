package com.arovia.app

import android.app.Application
import com.arovia.app.reminders.Notifications
import com.arovia.app.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AroviaApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.arovia.app.util.CrashLog.install(this)
        Notifications.createChannels(this)
        // Re-arm all alarms on every cold start (cheap, idempotent).
        appScope.launch { runCatching { ReminderScheduler.rescheduleAll(this@AroviaApp) } }
    }
}
