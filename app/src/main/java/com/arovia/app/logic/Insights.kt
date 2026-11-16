package com.arovia.app.logic

import com.arovia.app.data.FoodEntry
import com.arovia.app.data.Medicine
import com.arovia.app.data.UserPrefs
import com.arovia.app.health.DayValue
import com.arovia.app.health.HealthBundle
import com.arovia.app.util.Fmt
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Insight(
    val area: String,      // Activity | Sleep | Medication | Hydration | Nutrition | Device
    val text: String,
    val tone: Tone,
    val period: String,
    val source: String,
)

/**
 * Deterministic analytics. Every number comes from recorded data; no language model is involved here.
 * (The assistant can later *explain* these results, but it never produces them.)
 */
object Insights {
    private fun avg(series: List<DayValue>, from: LocalDate, to: LocalDate, min: Double = 1.0): Pair<Double?, Int> {
        val v = series.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.mapNotNull { it.value }.filter { it >= min }
        return if (v.isEmpty()) null to 0 else v.average() to v.size
    }

    fun generate(
        p: UserPrefs,
        bundle: HealthBundle?,
        adherence7: Adherence?,
        todayDoses: List<DoseItem>,
        waterTodayMl: Int,
        foodsToday: List<FoodEntry>,
        now: LocalDateTime,
    ): List<Insight> {
        val out = ArrayList<Insight>()
        val today = now.toLocalDate()
        val srcHealth = if (bundle?.isSample == true) "Sample data" else "Health Connect"

        if (bundle != null && bundle.hasAnyData) {
            // Steps: last 7 full days vs the 7 days before
            val (thisAvg, thisN) = avg(bundle.steps, today.minusDays(7), today.minusDays(1))
            val (prevAvg, prevN) = avg(bundle.steps, today.minusDays(14), today.minusDays(8))
            if (thisAvg != null && thisN >= 4) {
                val period = "Last 7 days"
                if (prevAvg != null && prevN >= 4) {
                    val pct = ((thisAvg - prevAvg) / prevAvg * 100).roundToInt()
                    val text = when {
                        pct >= 5 -> "Your average daily steps rose $pct% compared with the previous week (${Fmt.int(thisAvg.roundToInt())} vs ${Fmt.int(prevAvg.roundToInt())})."
                        pct <= -5 -> "Your average daily steps fell ${abs(pct)}% compared with the previous week (${Fmt.int(thisAvg.roundToInt())} vs ${Fmt.int(prevAvg.roundToInt())})."
                        else -> "Your daily steps were steady at about ${Fmt.int(thisAvg.roundToInt())} a day, similar to the previous week."
                    }
                    out += Insight("Activity", text, if (pct >= 5) Tone.GOOD else if (pct <= -10) Tone.ATTENTION else Tone.NEUTRAL, "$period vs prior 7 days", srcHealth)
                } else {
                    out += Insight("Activity", "You averaged ${Fmt.int(thisAvg.roundToInt())} steps a day (goal ${Fmt.int(p.stepGoal)}).",
                        if (thisAvg >= p.stepGoal) Tone.EXCELLENT else Tone.NEUTRAL, period, srcHealth)
                }
            }

            // Sleep
            val nights = bundle.sleep.filter { !it.date.isBefore(today.minusDays(7)) && !it.date.isAfter(today) }
            if (nights.size >= 4) {
                val avgMin = nights.map { it.asleepMin }.average()
                val bedMins = nights.map { n -> val m = n.start.hour * 60 + n.start.minute; if (m < 12 * 60) m + 24 * 60 else m }
                val mean = bedMins.average()
                val sd = sqrt(bedMins.map { (it - mean) * (it - mean) }.average())
                val consistency = if (sd <= 45) "Your bedtimes were consistent (within about ${sd.roundToInt()} min)." else "Your bedtimes varied by about ${sd.roundToInt()} min."
                val goalNote = if (avgMin >= p.sleepGoalMin) "That meets your ${Fmt.hm(p.sleepGoalMin)} goal." else "Your goal is ${Fmt.hm(p.sleepGoalMin)}."
                out += Insight("Sleep", "You slept ${Fmt.hm(avgMin.roundToInt())} on average over ${nights.size} nights. $goalNote $consistency",
                    if (avgMin >= p.sleepGoalMin && sd <= 60) Tone.EXCELLENT else if (avgMin >= p.sleepGoalMin - 45) Tone.GOOD else Tone.ATTENTION, "Last 7 days", srcHealth)
            }

            // Stale device data
            if (!bundle.isSample) {
                val newest = bundle.newestReading()
                if (newest != null && Duration.between(newest, now).toHours() >= 24) {
                    out += Insight("Device", "The newest reading from your devices is ${Duration.between(newest, now).toHours()} hours old. Open your watch's app to sync it.", Tone.ATTENTION, "Now", "Health Connect")
                }
            }
        }

        // Medication
        if (adherence7 != null && adherence7.total >= 3) {
            val pct = adherence7.percent ?: 0
            out += Insight("Medication",
                "You marked $pct% of scheduled doses as taken over the last 7 days (${adherence7.taken} of ${adherence7.total}).",
                if (pct >= 90) Tone.EXCELLENT else if (pct >= 75) Tone.GOOD else if (pct >= 50) Tone.ATTENTION else Tone.WARNING, "Last 7 days", "Your dose log")
        }
        val left = todayDoses.count { it.status == DoseStatus.UPCOMING || it.status == DoseStatus.PENDING }
        if (todayDoses.isNotEmpty()) {
            out += Insight("Medication",
                if (left == 0) "All of today's medication reminders are done." else "You have $left medication reminder${if (left == 1) "" else "s"} left today.",
                if (left == 0) Tone.EXCELLENT else Tone.NEUTRAL, "Today", "Your schedule")
        }

        // Hydration
        if (waterTodayMl >= p.waterGoalMl) {
            out += Insight("Hydration", "You reached your water target today (${Fmt.int(waterTodayMl)} ml).", Tone.EXCELLENT, "Today", "Your water log")
        } else if (now.hour >= 12 && waterTodayMl < p.waterGoalMl * 0.5) {
            out += Insight("Hydration", "Your recorded water intake so far (${Fmt.int(waterTodayMl)} ml) is below your target of ${Fmt.int(p.waterGoalMl)} ml.", Tone.ATTENTION, "Today so far", "Your water log")
        }

        // Nutrition
        if (foodsToday.isNotEmpty()) {
            val kcal = foodsToday.sumOf { it.kcal.toDouble() }.roundToInt()
            val prot = foodsToday.sumOf { it.protein.toDouble() }.roundToInt()
            out += Insight("Nutrition",
                "Logged so far today: $kcal kcal of ${Fmt.int(p.calorieGoal)} and $prot g protein of ${p.proteinGoal} g. Photo-based values are estimates.",
                Tone.NEUTRAL, "Today so far", "Your food diary")
        }

        if (out.isEmpty()) {
            out += Insight("Overview", "Not enough data yet for insights. They appear after a few days of readings, doses or meals.", Tone.NEUTRAL, "—", "—")
        }
        return out
    }

    fun alerts(
        todayDoses: List<DoseItem>, medicines: List<Medicine>, healthStale: Boolean, notificationsOk: Boolean, exactOk: Boolean,
    ): List<Insight> {
        val out = ArrayList<Insight>()
        if (!notificationsOk) out += Insight("Notifications", "Notifications are off, so medicine reminders can't alert you. Turn them on in Settings.", Tone.WARNING, "Now", "Phone settings")
        if (!exactOk && medicines.any { it.active }) out += Insight("Alarms", "Exact alarms are not allowed, so reminders may arrive a few minutes late. Allow them in Settings.", Tone.ATTENTION, "Now", "Phone settings")
        todayDoses.filter { it.status == DoseStatus.MISSED }.forEach {
            out += Insight("Medication", "Not marked: ${it.medicine.name} at ${Fmt.time12(it.time)}. If you did take it, mark it as taken.", Tone.WARNING, "Today", "Your schedule")
        }
        todayDoses.filter { it.status == DoseStatus.PENDING }.forEach {
            out += Insight("Medication", "Due now: ${it.medicine.name} (${Fmt.time12(it.time)}).", Tone.ATTENTION, "Today", "Your schedule")
        }
        medicines.filter { it.active && it.pillsRemaining != null && it.refillThreshold != null && it.pillsRemaining <= it.refillThreshold }.forEach {
            out += Insight("Refill", "${it.name}: about ${it.pillsRemaining} doses left. Consider arranging a refill.", Tone.ATTENTION, "Now", "Your medicine list")
        }
        if (healthStale) out += Insight("Device", "No new readings from your devices for over 24 hours.", Tone.ATTENTION, "Now", "Health Connect")
        return out
    }
}
