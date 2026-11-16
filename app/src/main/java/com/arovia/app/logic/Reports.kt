package com.arovia.app.logic

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.arovia.app.data.DoseLog
import com.arovia.app.data.FoodEntry
import com.arovia.app.data.Medicine
import com.arovia.app.data.UserPrefs
import com.arovia.app.data.WaterLog
import com.arovia.app.health.HealthBundle
import com.arovia.app.util.Fmt
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

enum class ReportPeriod(val label: String, val days: Int) { DAILY("Daily", 1), WEEKLY("Weekly", 7), MONTHLY("Monthly", 30) }

data class ReportSection(val id: String, val title: String, val rows: List<Pair<String, String>>, val note: String? = null)

object ReportBuilder {
    val SECTION_IDS = listOf("meds" to "Medication", "nutrition" to "Nutrition", "activity" to "Activity", "sleep" to "Sleep", "heart" to "Heart & oxygen", "body" to "Body")

    fun build(
        from: LocalDate, to: LocalDate, p: UserPrefs, bundle: HealthBundle?,
        meds: List<Medicine>, logs: List<DoseLog>, foods: List<FoodEntry>, water: List<WaterLog>, now: LocalDateTime,
        include: Set<String>,
    ): List<ReportSection> {
        val out = ArrayList<ReportSection>()
        val src = if (bundle?.isSample == true) "SAMPLE DATA – not real readings" else null

        if ("meds" in include) {
            val last = if (to.isAfter(now.toLocalDate())) now.toLocalDate() else to
            val total = Schedule.adherence(meds, logs, from.toEpochDay(), last.toEpochDay(), now)
            val rows = ArrayList<Pair<String, String>>()
            if (total.total == 0) rows += "Doses recorded" to "None in this period"
            else {
                rows += "Adherence" to "${total.percent}% taken"
                rows += "Taken / skipped / missed" to "${total.taken} / ${total.skipped} / ${total.missed}"
                meds.filter { it.active || logs.any { l -> l.medicineId == it.id } }.forEach { m ->
                    val a = Schedule.adherence(listOf(m), logs, from.toEpochDay(), last.toEpochDay(), now)
                    if (a.total > 0) rows += m.name + (if (m.strength.isNotBlank()) " ${m.strength}" else "") to "${a.taken} of ${a.total} taken"
                }
            }
            out += ReportSection("meds", "Medication", rows, "From your own dose log. Reminders support you but don't replace advice from your doctor.")
        }
        if ("nutrition" in include) {
            val f = foods.filter { it.epochDay in from.toEpochDay()..to.toEpochDay() }
            val daysLogged = f.map { it.epochDay }.distinct().size
            val rows = ArrayList<Pair<String, String>>()
            if (daysLogged == 0) rows += "Meals logged" to "None in this period"
            else {
                rows += "Days with meals logged" to "$daysLogged"
                rows += "Average per logged day" to "${(f.sumOf { it.kcal.toDouble() } / daysLogged).roundToInt()} kcal"
                rows += "Protein / carbs / fat" to "${(f.sumOf { it.protein.toDouble() } / daysLogged).roundToInt()} g / ${(f.sumOf { it.carbs.toDouble() } / daysLogged).roundToInt()} g / ${(f.sumOf { it.fat.toDouble() } / daysLogged).roundToInt()} g"
            }
            val w = water.filter { it.epochDay in from.toEpochDay()..to.toEpochDay() }
            val wd = w.map { it.epochDay }.distinct().size
            if (wd > 0) rows += "Water logged (avg per logged day)" to "${Fmt.int(w.sumOf { it.ml } / wd)} ml"
            out += ReportSection("nutrition", "Nutrition", rows, "Photo-based and label-based values are estimates, not laboratory measurements.")
        }
        if ("activity" in include) {
            val rows = ArrayList<Pair<String, String>>()
            val steps = bundle?.steps?.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }?.mapNotNull { it.value }?.filter { it > 0 }.orEmpty()
            if (steps.isEmpty()) rows += "Steps" to "No data"
            else {
                rows += "Average steps per day" to Fmt.int(steps.average().roundToInt())
                rows += "Best day" to Fmt.int(steps.max().roundToInt())
                rows += "Goal" to "${Fmt.int(p.stepGoal)} steps"
            }
            bundle?.activeKcal?.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }?.mapNotNull { it.value }?.filter { it > 0 }?.takeIf { it.isNotEmpty() }
                ?.let { rows += "Average active calories" to "${it.average().roundToInt()} kcal" }
            val wk = bundle?.workouts?.filter { !it.start.toLocalDate().isBefore(from) && !it.start.toLocalDate().isAfter(to) }.orEmpty()
            if (wk.isNotEmpty()) rows += "Workouts" to "${wk.size} (${Fmt.hm(wk.sumOf { it.minutes })} total)"
            out += ReportSection("activity", "Activity", rows, src)
        }
        if ("sleep" in include) {
            val rows = ArrayList<Pair<String, String>>()
            val nights = bundle?.sleep?.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.orEmpty()
            if (nights.isEmpty()) rows += "Sleep" to "No data"
            else {
                rows += "Nights recorded" to "${nights.size}"
                rows += "Average sleep" to Fmt.hm(nights.map { it.asleepMin }.average().roundToInt())
                rows += "Goal" to Fmt.hm(p.sleepGoalMin)
                if (nights.any { it.hasStages }) {
                    val staged = nights.filter { it.hasStages }
                    rows += "Average deep / REM" to "${Fmt.hm(staged.map { it.deepMin }.average().roundToInt())} / ${Fmt.hm(staged.map { it.remMin }.average().roundToInt())}"
                }
            }
            out += ReportSection("sleep", "Sleep", rows, src)
        }
        if ("heart" in include) {
            val rows = ArrayList<Pair<String, String>>()
            val days = bundle?.hrDaily?.filter { !it.date.isBefore(from) && !it.date.isAfter(to) && it.avg != null }.orEmpty()
            if (days.isEmpty()) rows += "Heart rate" to "No data"
            else {
                rows += "Average heart rate" to "${days.mapNotNull { it.avg }.average().roundToInt()} bpm"
                rows += "Lowest / highest" to "${days.mapNotNull { it.min }.min()} / ${days.mapNotNull { it.max }.max()} bpm"
                days.mapNotNull { it.resting }.takeIf { it.isNotEmpty() }?.let { rows += "Average resting heart rate" to "${it.average().roundToInt()} bpm" }
            }
            val sp = bundle?.spo2?.filter { !it.time.toLocalDate().isBefore(from) && !it.time.toLocalDate().isAfter(to) }.orEmpty()
            if (sp.isNotEmpty()) rows += "SpO₂ average (${sp.size} readings)" to "${Fmt.dec(sp.map { it.value }.average(), 1)}%"
            out += ReportSection("heart", "Heart & oxygen", rows, src)
        }
        if ("body" in include) {
            val rows = ArrayList<Pair<String, String>>()
            val w = bundle?.weight.orEmpty().sortedBy { it.time }
            if (w.isEmpty()) rows += "Weight" to (if (p.weightKg != null) "${Fmt.weight(p.weightKg, p.imperial)} (from profile)" else "No data")
            else {
                rows += "Latest weight" to Fmt.weight(w.last().value.toFloat(), p.imperial)
                if (w.size > 1) rows += "Change over recorded readings" to String.format("%+.1f kg", w.last().value - w.first().value)
            }
            val bmi = Fmt.bmi(w.lastOrNull()?.value ?: p.weightKg?.toDouble(), bundle?.heightCm ?: p.heightCm?.toDouble())
            if (bmi != null) rows += "BMI" to "${Fmt.dec(bmi, 1)} · ${Fmt.bmiLabel(bmi)}"
            out += ReportSection("body", "Body", rows, src)
        }
        return out
    }
}

object PdfExporter {
    private const val W = 595
    private const val H = 842
    private const val M = 42f

    fun write(ctx: Context, title: String, subtitle: String, sections: List<ReportSection>): File {
        val doc = PdfDocument()
        val title1 = Paint().apply { textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = 0xFF0F1B2D.toInt(); isAntiAlias = true }
        val sub = Paint().apply { textSize = 10.5f; color = 0xFF4A5B73.toInt(); isAntiAlias = true }
        val head = Paint().apply { textSize = 13.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = 0xFF0B8578.toInt(); isAntiAlias = true }
        val label = Paint().apply { textSize = 11f; color = 0xFF0F1B2D.toInt(); isAntiAlias = true }
        val value = Paint().apply { textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = 0xFF0F1B2D.toInt(); isAntiAlias = true }
        val note = Paint().apply { textSize = 9.5f; color = 0xFF6B7C93.toInt(); isAntiAlias = true }
        val line = Paint().apply { color = 0xFFE3EAF3.toInt(); strokeWidth = 1f }

        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var c = page.canvas
        var y = M + 8f

        fun footer() {
            c.drawText("Generated by Arovia on ${Fmt.date(LocalDate.now())}. Informational only — not a medical record or diagnosis.", M, H - 24f, note)
        }
        fun newPage() {
            footer(); doc.finishPage(page); pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); c = page.canvas; y = M + 8f
        }

        c.drawText(title, M, y + 14f, title1); y += 34f
        c.drawText(subtitle, M, y, sub); y += 26f
        for (s in sections) {
            if (y > H - 120) newPage()
            c.drawText(s.title, M, y, head); y += 8f
            c.drawLine(M, y, W - M, y, line); y += 16f
            for ((k, v) in s.rows) {
                if (y > H - 60) newPage()
                c.drawText(k.take(52), M, y, label)
                c.drawText(v.take(46), 290f, y, value)
                y += 17f
            }
            s.note?.let { if (y > H - 60) newPage(); c.drawText(it.take(110), M, y + 2f, note); y += 14f }
            y += 14f
        }
        footer(); doc.finishPage(page)
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, "Arovia_${title.replace(Regex("[^A-Za-z0-9]+"), "_")}_${System.currentTimeMillis()}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }
}
