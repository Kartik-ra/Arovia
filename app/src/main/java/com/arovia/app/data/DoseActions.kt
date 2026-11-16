package com.arovia.app.data

import android.content.Context
import com.arovia.app.reminders.Notifications
import com.arovia.app.reminders.ReminderScheduler

/** Shared by the UI and the notification buttons so both behave identically. */
object DoseActions {
    suspend fun record(ctx: Context, medId: Long, day: Long, time: String, status: String) {
        val db = AroviaDb.get(ctx)
        val med = db.medicines().get(medId) ?: return
        val prev = db.doses().find(medId, day, time)
        db.doses().upsert(
            DoseLog(id = prev?.id ?: 0, medicineId = medId, epochDay = day, time = time, status = status, loggedAt = System.currentTimeMillis())
        )
        // "Doses left" is counted one per taken dose; it only drives refill reminders.
        val left = med.pillsRemaining
        if (status == "TAKEN" && prev?.status != "TAKEN" && left != null) {
            val updated = med.copy(pillsRemaining = (left - 1).coerceAtLeast(0))
            db.medicines().upsert(updated)
            val threshold = updated.refillThreshold
            if (threshold != null && updated.pillsRemaining != null && updated.pillsRemaining <= threshold) {
                Notifications.showRefill(ctx, updated)
            }
        }
        Notifications.cancel(ctx, ReminderScheduler.code(medId, time, 0))
        Notifications.cancel(ctx, ReminderScheduler.code(medId, time, 1))
        ReminderScheduler.cancelMissedCheck(ctx, medId, time)
    }

    /** Undo: put a dose back to its computed state (pending / upcoming / missed). */
    suspend fun clear(ctx: Context, medId: Long, day: Long, time: String) {
        val db = AroviaDb.get(ctx)
        val prev = db.doses().find(medId, day, time) ?: return
        db.doses().remove(medId, day, time)
        val med = db.medicines().get(medId) ?: return
        val left = med.pillsRemaining
        if (prev.status == "TAKEN" && left != null) db.medicines().upsert(med.copy(pillsRemaining = left + 1))
    }
}
