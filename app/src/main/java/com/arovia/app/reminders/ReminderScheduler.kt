package com.arovia.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.arovia.app.data.AroviaDb
import com.arovia.app.data.Medicine
import com.arovia.app.data.PrefsRepo
import com.arovia.app.logic.Schedule
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object ReminderScheduler {
    const val ACTION_DOSE = "com.arovia.app.action.DOSE"
    const val ACTION_REMIND = "com.arovia.app.action.REMIND_AGAIN"
    const val ACTION_MISSED = "com.arovia.app.action.MISSED_CHECK"
    const val ACTION_TAKEN = "com.arovia.app.action.TAKEN"
    const val ACTION_SKIP = "com.arovia.app.action.SKIP"
    const val ACTION_SNOOZE = "com.arovia.app.action.SNOOZE"
    const val ACTION_GENERAL = "com.arovia.app.action.GENERAL"

    const val EXTRA_MED = "med"
    const val EXTRA_TIME = "time"
    const val EXTRA_DAY = "day"
    const val EXTRA_KIND = "kind"

    const val SNOOZE_MIN = 10L
    const val MISSED_CHECK_MIN = 60L

    private val HYDRATION_TIMES = listOf("10:00", "12:30", "15:00", "17:30", "20:00")
    private const val ACTIVITY_TIME = "18:00"

    fun code(medId: Long, time: String, salt: Int): Int = ((medId * 31 + time.hashCode()) * 7 + salt).toInt()

    fun canScheduleExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun millis(dt: LocalDateTime): Long = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun setAlarm(ctx: Context, atMillis: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        try {
            if (canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    private fun pi(ctx: Context, action: String, req: Int, med: Long, time: String, day: Long, kind: String? = null): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MED, med); putExtra(EXTRA_TIME, time); putExtra(EXTRA_DAY, day)
            if (kind != null) putExtra(EXTRA_KIND, kind)
        }
        return PendingIntent.getBroadcast(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun cancel(ctx: Context, p: PendingIntent) {
        ctx.getSystemService(AlarmManager::class.java).cancel(p)
    }

    // ---- medicines ------------------------------------------------------------------

    fun scheduleDose(ctx: Context, med: Medicine, time: String, at: LocalDateTime) {
        val day = at.toLocalDate().toEpochDay()
        setAlarm(ctx, millis(at), pi(ctx, ACTION_DOSE, code(med.id, time, 0), med.id, time, day))
    }

    fun scheduleMedicine(ctx: Context, med: Medicine) {
        if (!med.active) return
        val now = LocalDateTime.now()
        for (t in Schedule.timesOf(med)) {
            val next = Schedule.nextOccurrence(med, t, now) ?: continue
            scheduleDose(ctx, med, t, next)
        }
    }

    fun cancelMedicine(ctx: Context, med: Medicine) {
        for (t in Schedule.timesOf(med)) {
            cancel(ctx, pi(ctx, ACTION_DOSE, code(med.id, t, 0), med.id, t, 0))
            cancel(ctx, pi(ctx, ACTION_MISSED, code(med.id, t, 2), med.id, t, 0))
            cancel(ctx, pi(ctx, ACTION_REMIND, code(med.id, t, 3), med.id, t, 0))
            Notifications.cancel(ctx, code(med.id, t, 0))
            Notifications.cancel(ctx, code(med.id, t, 1))
        }
    }

    fun scheduleMissedCheck(ctx: Context, medId: Long, time: String, day: Long) {
        val at = System.currentTimeMillis() + MISSED_CHECK_MIN * 60_000L
        setAlarm(ctx, at, pi(ctx, ACTION_MISSED, code(medId, time, 2), medId, time, day))
    }

    fun cancelMissedCheck(ctx: Context, medId: Long, time: String) {
        cancel(ctx, pi(ctx, ACTION_MISSED, code(medId, time, 2), medId, time, 0))
    }

    fun scheduleSnooze(ctx: Context, medId: Long, time: String, day: Long) {
        val at = System.currentTimeMillis() + SNOOZE_MIN * 60_000L
        setAlarm(ctx, at, pi(ctx, ACTION_REMIND, code(medId, time, 3), medId, time, day))
    }

    // ---- general wellness reminders --------------------------------------------------

    private fun generalCode(kind: String, time: String) = ("gen|$kind|$time").hashCode()

    private fun nextAt(time: String): LocalDateTime {
        val now = LocalDateTime.now()
        val t = java.time.LocalTime.parse(time)
        var c = LocalDate.now().atTime(t)
        if (!c.isAfter(now)) c = c.plusDays(1)
        return c
    }

    fun scheduleGeneral(ctx: Context, kind: String, time: String, at: LocalDateTime = nextAt(time)) {
        setAlarm(ctx, millis(at), pi(ctx, ACTION_GENERAL, generalCode(kind, time), -1, time, 0, kind))
    }

    private fun rescheduleGeneral(ctx: Context) {
        val sp = ctx.getSharedPreferences("arovia_alarm_state", Context.MODE_PRIVATE)
        for (entry in sp.getStringSet("general", emptySet()).orEmpty()) {
            val (kind, time) = entry.split("|")
            cancel(ctx, pi(ctx, ACTION_GENERAL, generalCode(kind, time), -1, time, 0, kind))
        }
        val p = PrefsRepo.get(ctx).current
        val now = HashSet<String>()
        if (p.hydrationReminders) HYDRATION_TIMES.forEach { now += "hydration|$it" }
        if (p.activityReminder) now += "activity|$ACTIVITY_TIME"
        if (p.sleepReminder) now += "sleep|${p.bedtime}"
        for (entry in now) {
            val (kind, time) = entry.split("|")
            scheduleGeneral(ctx, kind, time)
        }
        sp.edit().putStringSet("general", now).apply()
    }

    suspend fun rescheduleAll(ctx: Context) {
        val meds = AroviaDb.get(ctx).medicines().getAll()
        meds.forEach { scheduleMedicine(ctx, it) }
        rescheduleGeneral(ctx)
    }

    fun rescheduleGeneralOnly(ctx: Context) = rescheduleGeneral(ctx)
}
