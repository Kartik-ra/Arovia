package com.arovia.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.arovia.app.data.AroviaDb
import com.arovia.app.data.DoseActions
import com.arovia.app.data.PrefsRepo
import com.arovia.app.logic.Schedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try { handle(app, intent) } catch (_: Exception) { } finally { pending.finish() }
        }
    }

    private suspend fun handle(ctx: Context, intent: Intent) {
        val db = AroviaDb.get(ctx)
        val medId = intent.getLongExtra(ReminderScheduler.EXTRA_MED, -1L)
        val time = intent.getStringExtra(ReminderScheduler.EXTRA_TIME) ?: ""
        val day = intent.getLongExtra(ReminderScheduler.EXTRA_DAY, LocalDate.now().toEpochDay())

        when (intent.action) {
            ReminderScheduler.ACTION_DOSE, ReminderScheduler.ACTION_REMIND -> {
                val med = db.medicines().get(medId) ?: return
                if (!med.active) return
                if (db.doses().find(medId, day, time) == null) {
                    Notifications.showDose(ctx, med, time, day)
                    ReminderScheduler.scheduleMissedCheck(ctx, medId, time, day)
                }
                if (intent.action == ReminderScheduler.ACTION_DOSE) {
                    val from = Schedule.due(day, time).plusMinutes(1)
                    Schedule.nextOccurrence(med, time, from)?.let { ReminderScheduler.scheduleDose(ctx, med, time, it) }
                }
            }
            ReminderScheduler.ACTION_MISSED -> {
                val med = db.medicines().get(medId) ?: return
                if (db.doses().find(medId, day, time) == null) Notifications.showMissed(ctx, med, time, day)
            }
            ReminderScheduler.ACTION_TAKEN -> DoseActions.record(ctx, medId, day, time, "TAKEN")
            ReminderScheduler.ACTION_SKIP -> DoseActions.record(ctx, medId, day, time, "SKIPPED")
            ReminderScheduler.ACTION_SNOOZE -> {
                Notifications.cancel(ctx, ReminderScheduler.code(medId, time, 0))
                ReminderScheduler.scheduleSnooze(ctx, medId, time, day)
            }
            ReminderScheduler.ACTION_GENERAL -> {
                val kind = intent.getStringExtra(ReminderScheduler.EXTRA_KIND) ?: return
                val p = PrefsRepo.get(ctx).current
                val enabled = when (kind) {
                    "hydration" -> p.hydrationReminders
                    "activity" -> p.activityReminder
                    "sleep" -> p.sleepReminder
                    else -> false
                }
                if (!enabled) return
                val quiet = Schedule.inQuietHours(p.quietEnabled, p.quietStart, p.quietEnd, LocalTime.now())
                // The sleep routine reminder is meant for the evening, so quiet hours don't suppress it.
                if (!quiet || kind == "sleep") {
                    when (kind) {
                        "hydration" -> Notifications.showGeneral(ctx, 9101, "Time for some water", "A glass of water is a good idea about now.", "home")
                        "activity" -> Notifications.showGeneral(ctx, 9102, "Move a little", "A short walk helps you reach today's activity goal.", "health")
                        "sleep" -> Notifications.showGeneral(ctx, 9103, "Wind down", "Your bedtime routine reminder.", "health")
                    }
                }
                ReminderScheduler.scheduleGeneral(ctx, kind, time, LocalDateTime.now().plusDays(1).with(LocalTime.parse(time)))
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try { ReminderScheduler.rescheduleAll(app) } catch (_: Exception) { } finally { pending.finish() }
        }
    }
}
