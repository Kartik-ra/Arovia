package com.arovia.app

import com.arovia.app.data.FoodEntry
import com.arovia.app.data.Medicine
import com.arovia.app.data.UserPrefs
import com.arovia.app.health.HealthBundle
import com.arovia.app.logic.Adherence
import com.arovia.app.logic.DoseItem
import com.arovia.app.logic.DoseStatus
import com.arovia.app.logic.Schedule
import com.arovia.app.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** Prompt + context construction for Arovia AI. Only data the user allowed in Settings is ever included. */
object Assistant {
    private val URGENT = listOf(
        "chest pain", "pain in my chest", "can't breathe", "cannot breathe", "difficulty breathing", "trouble breathing",
        "heart attack", "having a stroke", "face drooping", "slurred speech", "unconscious", "not responding", "seizure",
        "severe bleeding", "won't stop bleeding", "vomiting blood", "coughing blood", "overdose", "took too many",
        "swallowed poison", "anaphyla", "throat is swelling", "suicid", "kill myself", "want to die", "end my life", "hurt myself",
    )
    private val SELF = Regex("\\b(i|i'm|im|i am|i've|my|me|myself|he|she|mom|dad|mother|father|someone|patient|baby|child)\\b")

    fun looksUrgent(q: String): Boolean {
        val t = q.lowercase()
        return URGENT.any { t.contains(it) } && SELF.containsMatchIn(t)
    }

    fun emergencyNumber(country: String): String = when (country.trim().lowercase()) {
        "india" -> "112 (or 108 for an ambulance)"
        "united states", "usa", "us", "canada" -> "911"
        "united kingdom", "uk" -> "999 (or 112)"
        "australia" -> "000"
        else -> "your local emergency number (112 works in many countries)"
    }

    fun emergencyText(country: String): String = buildString {
        append("This could be an emergency. Please call ${emergencyNumber(country)} now or go to the nearest emergency department. ")
        append("If someone is with you, ask them to help. Don't wait for an app to answer.\n\n")
        append("If you are thinking about harming yourself, please contact a crisis line or emergency services right away")
        if (country.trim().equals("India", true)) append(" — in India you can call Tele-MANAS on 14416 (free, 24×7)")
        append(", or tell someone you trust now. You are not alone.")
    }

    fun systemPrompt(p: UserPrefs, context: String, now: LocalDateTime): String = """
You are Arovia AI, the wellness assistant inside the Arovia app. Reply in ${p.language.ifBlank { "English" }}. Be warm and brief (under about 150 words unless asked for more) and use plain language that works for all ages, including older adults.

HARD RULES
- You are not a doctor. Never diagnose a condition. Never prescribe, start, stop, change or time any medicine, never calculate or suggest a medicine dose, and never advise doubling a missed dose. For any medicine question, say what the user's own prescription/pharmacist/doctor should decide.
- For anything personal, use ONLY the RECORDED DATA below. Never invent readings, medicines, meals or trends. If something is missing, say so and tell the user where in the app to connect or add it.
- Keep "what was recorded" and "general explanation" clearly separate, e.g. "Your recorded average was … (from Health Connect)." then "In general, …".
- If data is marked SAMPLE, say plainly that it is demo data and not the user's real readings.
- For symptoms give general information only, mention uncertainty, and suggest seeing a clinician when appropriate. If anything sounds urgent (chest pain, trouble breathing, stroke signs, severe bleeding, overdose, thoughts of self-harm) tell them to contact emergency services immediately.
- Food values from photos or labels are estimates, not laboratory measurements.

APP ACTIONS (optional, add at the END of the reply, only when the user asks to see/open/go to something)
One of: [[NAV:medicines]] [[NAV:medication_history]] [[NAV:food]] [[NAV:food_scan]] [[NAV:label_scan]] [[NAV:health]] [[NAV:health_heart]] [[NAV:health_sleep]] [[NAV:health_activity]] [[NAV:health_oxygen]] [[NAV:health_body]] [[NAV:reports]] [[NAV:settings]] [[NAV:devices]] [[NAV:home]]
To show live metric cards from the user's own data add any of: [[CARD:heart]] [[CARD:steps]] [[CARD:sleep]] [[CARD:meds]] [[CARD:nutrition]] [[CARD:water]] [[CARD:spo2]]
The app renders these tags; never mention or explain them.

RECORDED DATA (current time ${Fmt.date(now.toLocalDate())} ${Fmt.time(now)}; only what the user allowed)
$context
""".trimIndent()

    private fun n(v: Double?) = v?.let { Fmt.int(it.roundToInt()) } ?: "no data"

    fun buildContext(
        p: UserPrefs, bundle: HealthBundle?, meds: List<Medicine>, today: List<DoseItem>, adh: Adherence,
        foods: List<FoodEntry>, waterTodayMl: Int, now: LocalDateTime,
    ): String {
        val sb = StringBuilder()
        val d0 = now.toLocalDate()

        if (p.aiShareProfile) {
            sb.append("[PROFILE]\n")
            if (p.name.isNotBlank()) sb.append("First name: ${p.name.trim().split(" ").first()}. ")
            Fmt.age(p.dobEpochDay)?.let { sb.append("Age: $it. ") }
            if (p.gender.isNotBlank()) sb.append("Gender: ${p.gender}. ")
            p.heightCm?.let { sb.append("Height: ${it.roundToInt()} cm. ") }
            p.weightKg?.let { sb.append("Weight: ${Fmt.dec(it.toDouble(), 1)} kg. ") }
            sb.append("Goals: ${p.goals.joinToString().ifBlank { "not set" }}. Diet: ${p.diet.ifBlank { "not set" }}. Allergies: ${p.allergies.joinToString().ifBlank { "none listed" }}. ")
            if (p.conditions.isNotBlank()) sb.append("Conditions (user-entered): ${p.conditions}. ")
            sb.append("Daily goals: ${p.stepGoal} steps, sleep ${Fmt.hm(p.sleepGoalMin)}, ${p.calorieGoal} kcal, ${p.proteinGoal} g protein, water ${p.waterGoalMl} ml.\n\n")
        } else sb.append("[PROFILE] Not shared by the user.\n\n")

        if (p.aiShareMeds) {
            sb.append("[MEDICINES] (entered by the user; not verified)\n")
            val active = meds.filter { it.active }
            if (active.isEmpty()) sb.append("No medicines have been added.\n")
            for (m in active) {
                sb.append("- ${m.name} ${m.strength} | dose as written: ${m.dosage.ifBlank { "not recorded" }} | ${m.frequency.ifBlank { "frequency not recorded" }} | times: ${Schedule.timesOf(m).joinToString { Fmt.time12(it) }.ifBlank { "as needed" }}")
                if (m.foodInstruction.isNotBlank()) sb.append(" | ${m.foodInstruction}")
                sb.append("\n")
            }
            if (today.isNotEmpty()) {
                sb.append("Today's doses: ")
                sb.append(today.joinToString("; ") { "${Fmt.time12(it.time)} ${it.medicine.name} — ${statusWord(it.status)}" })
                sb.append("\n")
            }
            sb.append("Last 7 days: ${adh.percent?.let { "$it% taken" } ?: "no doses due yet"} (taken ${adh.taken}, skipped ${adh.skipped}, missed ${adh.missed}).\n\n")
        } else sb.append("[MEDICINES] Not shared by the user.\n\n")

        if (p.aiShareFood) {
            val t = d0.toEpochDay()
            val todayFood = foods.filter { it.epochDay == t }
            sb.append("[FOOD DIARY] (photo/label values are estimates)\n")
            if (todayFood.isEmpty()) sb.append("Nothing logged today.\n")
            else {
                sb.append("Today: ${todayFood.sumOf { it.kcal.toDouble() }.roundToInt()} kcal, protein ${todayFood.sumOf { it.protein.toDouble() }.roundToInt()} g, carbs ${todayFood.sumOf { it.carbs.toDouble() }.roundToInt()} g, fat ${todayFood.sumOf { it.fat.toDouble() }.roundToInt()} g. Items: ${todayFood.joinToString { "${it.name} (${it.mealType}, ${it.kcal.roundToInt()} kcal)" }}\n")
            }
            val week = foods.filter { it.epochDay in (t - 6)..t }
            val days = week.map { it.epochDay }.distinct().size
            if (days > 0) sb.append("Last 7 days: logged on $days day(s), average ${(week.sumOf { it.kcal.toDouble() } / days).roundToInt()} kcal and ${(week.sumOf { it.protein.toDouble() } / days).roundToInt()} g protein per logged day.\n")
            sb.append("Water logged today in Arovia: $waterTodayMl ml.\n\n")
        } else sb.append("[FOOD DIARY] Not shared by the user.\n\n")

        if (p.aiShareHealth) {
            if (bundle == null || !bundle.hasAnyData) {
                sb.append("[HEALTH DATA] No health data is connected or readable right now.\n")
            } else {
                sb.append(if (bundle.isSample) "[HEALTH DATA — SAMPLE DEMO DATA, NOT REAL READINGS]\n" else "[HEALTH DATA — source: ${bundle.sources.joinToString().ifBlank { "Health Connect" }}]\n")
                for (i in 6 downTo 0) {
                    val d = d0.minusDays(i.toLong())
                    val hr = bundle.hrDaily.firstOrNull { it.date == d }
                    val sl = bundle.sleepFor(d)
                    sb.append("${Fmt.shortDate(d)}: steps ${n(bundle.stepsOn(d))}")
                    bundle.kcalOn(d)?.let { sb.append(", active kcal ${it.roundToInt()}") }
                    if (hr?.avg != null) sb.append(", HR avg ${hr.avg} (min ${hr.min}, max ${hr.max}${hr.resting?.let { ", resting $it" } ?: ""})") else sb.append(", HR no data")
                    if (sl != null) sb.append(", sleep ${Fmt.hm(sl.asleepMin)}${if (sl.hasStages) " (deep ${Fmt.hm(sl.deepMin)}, REM ${Fmt.hm(sl.remMin)})" else ""}") else sb.append(", sleep no data")
                    sb.append("\n")
                }
                bundle.hrLatest?.let { sb.append("Latest heart rate: ${it.value.roundToInt()} bpm at ${Fmt.time(it.time)}.\n") }
                bundle.spo2.maxByOrNull { it.time }?.let { sb.append("Latest SpO2: ${Fmt.dec(it.value, 0)}% at ${Fmt.time(it.time)}.\n") }
                bundle.weight.maxByOrNull { it.time }?.let { sb.append("Latest weight: ${Fmt.dec(it.value, 1)} kg.\n") }
                val wk = bundle.workouts.filter { !it.start.toLocalDate().isBefore(d0.minusDays(6)) }
                if (wk.isNotEmpty()) sb.append("Workouts in last 7 days: ${wk.joinToString { "${it.type} ${it.minutes} min" }}.\n")
                bundle.extras.forEach { sb.append("${it.label}: ${it.value} ${it.unit} (${Fmt.shortDate(it.time.toLocalDate())}).\n") }
            }
        } else sb.append("[HEALTH DATA] Not shared by the user.\n")
        return sb.toString()
    }

    private fun statusWord(s: DoseStatus) = when (s) {
        DoseStatus.TAKEN -> "taken"; DoseStatus.SKIPPED -> "skipped"; DoseStatus.PENDING -> "due now"
        DoseStatus.UPCOMING -> "upcoming"; DoseStatus.MISSED -> "not marked"
    }

    // ---- tags the UI renders ----------------------------------------------------------
    private val TAG = Regex("\\[\\[(NAV|CARD):([a-z_]+)]]")
    data class Parsed(val text: String, val nav: String?, val cards: List<String>)

    fun parse(raw: String): Parsed {
        var nav: String? = null
        val cards = ArrayList<String>()
        TAG.findAll(raw).forEach { m ->
            if (m.groupValues[1] == "NAV" && nav == null) nav = m.groupValues[2]
            if (m.groupValues[1] == "CARD" && m.groupValues[2] !in cards) cards += m.groupValues[2]
        }
        return Parsed(TAG.replace(raw, "").trim(), nav, cards)
    }

    @Suppress("unused") private val keep: LocalDate? = null
}
