package com.arovia.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

object Fmt {
    private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
    private val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    private val dowFmt = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun greeting(t: LocalTime = LocalTime.now()): String = when (t.hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }

    fun date(d: LocalDate): String = d.format(dayFmt)
    fun shortDate(d: LocalDate): String = d.format(shortFmt)
    fun dow(d: LocalDate): String = d.format(dowFmt)
    fun time(dt: LocalDateTime): String = dt.format(timeFmt)

    fun time12(hhmm: String): String = runCatching { LocalTime.parse(hhmm).format(timeFmt) }.getOrDefault(hhmm)

    fun hm(min: Int): String = if (min < 60) "${min}m" else "${min / 60}h ${min % 60}m"

    fun int(v: Number?): String = v?.let { String.format(Locale.getDefault(), "%,d", it.toLong()) } ?: "—"

    fun dec(v: Double?, d: Int = 1): String = v?.let { String.format(Locale.getDefault(), "%.${d}f", it) } ?: "—"

    fun kgToLb(kg: Float): Float = kg * 2.2046226f
    fun lbToKg(lb: Float): Float = lb / 2.2046226f
    fun cmToIn(cm: Float): Float = cm / 2.54f
    fun inToCm(inch: Float): Float = inch * 2.54f

    fun weight(kg: Float?, imperial: Boolean): String = when {
        kg == null -> "—"
        imperial -> "${dec(kgToLb(kg).toDouble(), 1)} lb"
        else -> "${dec(kg.toDouble(), 1)} kg"
    }

    fun height(cm: Float?, imperial: Boolean): String {
        if (cm == null) return "—"
        if (!imperial) return "${cm.roundToInt()} cm"
        val totalIn = cmToIn(cm).roundToInt()
        return "${totalIn / 12}′ ${totalIn % 12}″"
    }

    fun bmi(kg: Double?, cm: Double?): Double? {
        if (kg == null || cm == null || cm < 50 || kg < 10) return null
        val m = cm / 100.0
        return kg / (m * m)
    }

    fun bmiLabel(bmi: Double): String = when {
        bmi < 18.5 -> "Below typical range"
        bmi < 25.0 -> "Typical range"
        bmi < 30.0 -> "Above typical range"
        else -> "Well above typical range"
    }

    fun age(dobEpochDay: Long?): Int? {
        if (dobEpochDay == null) return null
        val d = LocalDate.ofEpochDay(dobEpochDay)
        val a = ChronoUnit.YEARS.between(d, LocalDate.now()).toInt()
        return if (a in 0..130) a else null
    }

    fun relative(instant: Instant?): String {
        if (instant == null) return "never"
        val mins = ChronoUnit.MINUTES.between(instant, Instant.now())
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 60 * 24 -> "${mins / 60} h ago"
            else -> "${mins / (60 * 24)} d ago"
        }
    }

    fun toLocal(i: Instant): LocalDateTime = LocalDateTime.ofInstant(i, ZoneId.systemDefault())

    fun parseFloat(s: String): Float? = s.trim().replace(',', '.').toFloatOrNull()
}
