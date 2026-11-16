package com.arovia.app.logic

import com.arovia.app.data.DoseLog
import com.arovia.app.data.Medicine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class DoseStatus { TAKEN, SKIPPED, PENDING, UPCOMING, MISSED }

data class DoseItem(
    val medicine: Medicine,
    val epochDay: Long,
    val time: String,
    val status: DoseStatus,
    val log: DoseLog?,
)

data class Adherence(val taken: Int, val skipped: Int, val missed: Int) {
    val total: Int get() = taken + skipped + missed
    /** null when there is nothing to measure yet (we never invent a percentage). */
    val percent: Int? get() = if (total == 0) null else Math.round(taken * 100f / total)
}

object Schedule {
    /** A dose stays "pending" for this long after its scheduled time, then becomes "missed". */
    const val PENDING_WINDOW_MIN = 120L
    private val TIME_RE = Regex("\\d{2}:\\d{2}")

    fun timesOf(m: Medicine): List<String> =
        m.times.split(",").map { it.trim() }.filter { TIME_RE.matches(it) }.distinct().sorted()

    fun isActiveOn(m: Medicine, epochDay: Long): Boolean =
        m.active && epochDay >= m.startDate && (m.endDate == null || epochDay <= m.endDate)

    fun due(epochDay: Long, time: String): LocalDateTime =
        LocalDate.ofEpochDay(epochDay).atTime(LocalTime.parse(time))

    fun dosesFor(meds: List<Medicine>, logs: List<DoseLog>, epochDay: Long, now: LocalDateTime): List<DoseItem> {
        val logIndex = logs.filter { it.epochDay == epochDay }.associateBy { "${it.medicineId}|${it.time}" }
        val out = ArrayList<DoseItem>()
        for (m in meds) {
            if (!isActiveOn(m, epochDay)) continue
            for (t in timesOf(m)) {
                val log = logIndex["${m.id}|$t"]
                val status = when {
                    log?.status == "TAKEN" -> DoseStatus.TAKEN
                    log?.status == "SKIPPED" -> DoseStatus.SKIPPED
                    else -> {
                        val due = due(epochDay, t)
                        when {
                            now.isBefore(due) -> DoseStatus.UPCOMING
                            now.isBefore(due.plusMinutes(PENDING_WINDOW_MIN)) -> DoseStatus.PENDING
                            else -> DoseStatus.MISSED
                        }
                    }
                }
                out += DoseItem(m, epochDay, t, status, log)
            }
        }
        return out.sortedWith(compareBy({ it.time }, { it.medicine.name.lowercase() }))
    }

    fun adherence(meds: List<Medicine>, logs: List<DoseLog>, fromDay: Long, toDay: Long, now: LocalDateTime): Adherence {
        var taken = 0; var skipped = 0; var missed = 0
        for (d in fromDay..toDay) {
            for (item in dosesFor(meds, logs, d, now)) {
                when (item.status) {
                    DoseStatus.TAKEN -> taken++
                    DoseStatus.SKIPPED -> skipped++
                    DoseStatus.MISSED -> missed++
                    else -> {}
                }
            }
        }
        return Adherence(taken, skipped, missed)
    }

    /** Next occurrence strictly after [after] for a given medicine + time, or null when the course has ended. */
    fun nextOccurrence(m: Medicine, time: String, after: LocalDateTime): LocalDateTime? {
        val t = LocalTime.parse(time)
        var day = after.toLocalDate()
        repeat(400) {
            val candidate = day.atTime(t)
            if (isActiveOn(m, day.toEpochDay()) && candidate.isAfter(after)) return candidate
            day = day.plusDays(1)
        }
        return null
    }

    fun inQuietHours(enabled: Boolean, start: String, end: String, at: LocalTime): Boolean {
        if (!enabled) return false
        val s = LocalTime.parse(start); val e = LocalTime.parse(end)
        return if (s == e) false
        else if (s.isBefore(e)) !at.isBefore(s) && at.isBefore(e)
        else !at.isBefore(s) || at.isBefore(e)
    }
}
