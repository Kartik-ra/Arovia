package com.arovia.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.arovia.app.MainActivity
import com.arovia.app.R
import com.arovia.app.data.Medicine
import com.arovia.app.data.PrefsRepo

object Notifications {
    const val CH_MEDS = "medication_reminders"
    const val CH_GENERAL = "wellness_reminders"

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MEDS, "Medication reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Scheduled medicine reminders, missed-dose and refill alerts"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_GENERAL, "Wellness reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Hydration, activity and sleep routine reminders"
            }
        )
    }

    fun canPost(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun openApp(ctx: Context, route: String, req: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("route", route)
        }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun actionIntent(ctx: Context, action: String, med: Long, time: String, day: Long, req: Int): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderScheduler.EXTRA_MED, med)
            putExtra(ReminderScheduler.EXTRA_TIME, time)
            putExtra(ReminderScheduler.EXTRA_DAY, day)
        }
        return PendingIntent.getBroadcast(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun post(ctx: Context, id: Int, n: android.app.Notification) {
        if (!canPost(ctx)) return
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }

    fun cancel(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(id)

    /** Dose reminder. Medicine names stay off the lock screen unless the user opted in. */
    fun showDose(ctx: Context, med: Medicine, time: String, day: Long) {
        val prefs = PrefsRepo.get(ctx).current
        val code = ReminderScheduler.code(med.id, time, 0)
        val publicText = "It's time for a scheduled medicine. Open Arovia to confirm."
        val detail = buildString {
            append(med.name)
            if (med.strength.isNotBlank()) append(" ").append(med.strength)
            if (med.dosage.isNotBlank()) append(" · ").append(med.dosage)
            if (med.foodInstruction.isNotBlank()) append(" · ").append(med.foodInstruction)
        }
        val pub = NotificationCompat.Builder(ctx, Notifications.CH_MEDS)
            .setSmallIcon(R.drawable.ic_stat_pill).setContentTitle("Medicine reminder").setContentText(publicText).build()
        val b = NotificationCompat.Builder(ctx, CH_MEDS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle("Medicine reminder · ${com.arovia.app.util.Fmt.time12(time)}")
            .setContentText(if (prefs.showMedNamesInNotifications) detail else publicText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (prefs.showMedNamesInNotifications) detail else publicText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(pub)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, "medicines", code))
            .addAction(0, "Taken", actionIntent(ctx, ReminderScheduler.ACTION_TAKEN, med.id, time, day, code + 11))
            .addAction(0, "Snooze 10 min", actionIntent(ctx, ReminderScheduler.ACTION_SNOOZE, med.id, time, day, code + 12))
            .addAction(0, "Skip", actionIntent(ctx, ReminderScheduler.ACTION_SKIP, med.id, time, day, code + 13))
        post(ctx, code, b.build())
    }

    fun showMissed(ctx: Context, med: Medicine, time: String, day: Long) {
        val prefs = PrefsRepo.get(ctx).current
        val code = ReminderScheduler.code(med.id, time, 1)
        val text = if (prefs.showMedNamesInNotifications)
            "${med.name} (${com.arovia.app.util.Fmt.time12(time)}) hasn't been marked yet."
        else "A scheduled dose hasn't been marked yet."
        val b = NotificationCompat.Builder(ctx, CH_MEDS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle("Dose not marked")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text Check your prescription for what to do — never take a double dose to make up for a missed one."))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, "medicines", code))
            .addAction(0, "Mark as taken", actionIntent(ctx, ReminderScheduler.ACTION_TAKEN, med.id, time, day, code + 11))
            .addAction(0, "Skip", actionIntent(ctx, ReminderScheduler.ACTION_SKIP, med.id, time, day, code + 13))
        post(ctx, code, b.build())
    }

    fun showRefill(ctx: Context, med: Medicine) {
        val prefs = PrefsRepo.get(ctx).current
        val text = if (prefs.showMedNamesInNotifications)
            "${med.name}: about ${med.pillsRemaining ?: 0} left. Time to plan a refill."
        else "A medicine is running low. Open Arovia to review."
        val b = NotificationCompat.Builder(ctx, CH_MEDS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle("Refill reminder").setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, "medicines", med.id.toInt() + 7000))
        post(ctx, med.id.toInt() + 7000, b.build())
    }

    fun showGeneral(ctx: Context, id: Int, title: String, text: String, route: String) {
        val b = NotificationCompat.Builder(ctx, CH_GENERAL)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title).setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, route, id))
        post(ctx, id, b.build())
    }
}
