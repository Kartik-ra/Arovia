package com.arovia.app.logic

import com.arovia.app.ai.Gemini
import com.arovia.app.data.UserPrefs
import org.json.JSONObject
import java.time.LocalDate

data class ExtractedMedicine(
    val name: String,
    val strength: String = "",
    /** Dose exactly as written (e.g. "1 tablet"). Left blank rather than guessed. */
    val dosage: String = "",
    val frequency: String = "",
    val times: List<String> = emptyList(),
    val durationDays: Int? = null,
    val food: String = "",
    val notes: String = "",
    val asNeeded: Boolean = false,
    val uncertain: Boolean = true,
    val reasons: List<String> = emptyList(),
)

data class ExtractedPrescription(
    val medicines: List<ExtractedMedicine>,
    val doctor: String? = null,
    val date: LocalDate? = null,
    val rawText: String = "",
    val source: String = "On-device OCR",
    val notice: String? = null,
)

object Prescriptions {

    fun slotTimes(p: UserPrefs, perDay: Int): List<String> = when (perDay) {
        1 -> listOf(p.reminderMorning)
        2 -> listOf(p.reminderMorning, p.reminderNight)
        3 -> listOf(p.reminderMorning, p.reminderAfternoon, p.reminderNight)
        4 -> listOf(p.reminderMorning, p.reminderAfternoon, "18:00", p.reminderNight)
        else -> emptyList()
    }.distinct().sorted()

    private fun wordToTime(p: UserPrefs, w: String): String? = when (w.trim().lowercase()) {
        "morning" -> p.reminderMorning
        "afternoon", "noon", "lunch" -> p.reminderAfternoon
        "evening" -> "18:00"
        "night", "bedtime" -> p.reminderNight
        else -> if (Regex("\\d{1,2}:\\d{2}").matches(w.trim())) w.trim().padStart(5, '0') else null
    }

    // ---------------------------------------------------------------- heuristic (OCR text only)

    private val FORM = Regex("(?i)\\b(tab(?:let)?s?|cap(?:sule)?s?|syp|syrup|inj(?:ection)?|drops?|oint(?:ment)?|cream|gel|susp(?:ension)?|lotion|inhaler|sachet)\\b\\.?")
    private val STRENGTH = Regex("(?i)(\\d+(?:\\.\\d+)?)\\s?(mg|mcg|µg|ug|g|ml|iu|%)(?![a-z])")
    private val PATTERN = Regex("(\\d(?:\\.\\d)?)\\s*[-–—]\\s*(\\d(?:\\.\\d)?)\\s*[-–—]\\s*(\\d(?:\\.\\d)?)(?:\\s*[-–—]\\s*(\\d(?:\\.\\d)?))?")
    private val DURATION = Regex("(?i)(\\d+)\\s*(days?|weeks?|wks?|months?)\\b")
    private val DOSAGE = Regex("(?i)\\b(\\d+(?:\\.\\d+)?)\\s*(tab(?:let)?s?|cap(?:sule)?s?|ml|drops?|puffs?|tsp)\\b")

    fun heuristic(text: String, p: UserPrefs, notice: String? = null): ExtractedPrescription {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        fun isMedLine(l: String) = FORM.containsMatchIn(l) || (STRENGTH.containsMatchIn(l) && l.count { it.isLetter() } >= 4)
        val meds = ArrayList<ExtractedMedicine>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (isMedLine(line)) {
                var block = line
                var j = i + 1
                while (j < lines.size && j <= i + 2 && !isMedLine(lines[j])) { block += " " + lines[j]; j++ }
                meds += parseBlock(line, block, p)
                i = j
            } else i++
        }
        val doctor = lines.firstOrNull { Regex("(?i)^\\s*dr\\.?\\s+[A-Za-z]").containsMatchIn(it) }
        val date = Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})").find(text)?.let {
            runCatching {
                val d = it.groupValues[1].toInt(); val m = it.groupValues[2].toInt(); var y = it.groupValues[3].toInt()
                if (y < 100) y += 2000
                LocalDate.of(y, m, d)
            }.getOrNull()
        }
        return ExtractedPrescription(meds, doctor, date, text, "On-device OCR", notice)
    }

    private fun parseBlock(first: String, block: String, p: UserPrefs): ExtractedMedicine {
        val reasons = ArrayList<String>()
        val strength = STRENGTH.find(first)?.value?.replace(" ", "") ?: ""
        var name = first.replace(Regex("^\\s*\\d+[.)]\\s*"), "")
        name = FORM.replace(name, " ")
        val cut = listOfNotNull(
            STRENGTH.find(name)?.range?.first, PATTERN.find(name)?.range?.first,
            Regex("(?i)\\b(od|bd|bid|tds|tid|qid|hs|sos|prn|once|twice|thrice|daily)\\b").find(name)?.range?.first,
        ).minOrNull()
        if (cut != null) name = name.substring(0, cut)
        name = name.replace(Regex("[^A-Za-z0-9 \\-]"), " ").replace(Regex("\\s+"), " ").trim().take(40)
        if (name.length < 3) reasons += "Medicine name unclear"

        val times = ArrayList<String>()
        var frequency = ""
        var asNeeded = false
        val pat = PATTERN.find(block)
        val low = block.lowercase()
        when {
            pat != null -> {
                val parts = pat.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toFloatOrNull() ?: 0f }
                frequency = pat.value
                val slots = if (parts.size == 3) listOf(p.reminderMorning, p.reminderAfternoon, p.reminderNight)
                            else listOf(p.reminderMorning, p.reminderAfternoon, "18:00", p.reminderNight)
                parts.forEachIndexed { idx, v -> if (v > 0f && idx < slots.size) times += slots[idx] }
                reasons += "Pattern \"${pat.value}\" assumed to mean morning-afternoon-night; please confirm the times"
            }
            Regex("\\b(sos|prn)\\b|as needed|if required|when required").containsMatchIn(low) -> {
                asNeeded = true; frequency = "As needed"
            }
            Regex("\\bqid\\b|four times|4 times").containsMatchIn(low) -> { frequency = "Four times daily"; times += slotTimes(p, 4) }
            Regex("\\btds\\b|\\btid\\b|thrice|three times|3 times").containsMatchIn(low) -> { frequency = "Three times daily"; times += slotTimes(p, 3) }
            Regex("\\bbd\\b|\\bbid\\b|twice|two times|2 times").containsMatchIn(low) -> { frequency = "Twice daily"; times += slotTimes(p, 2) }
            Regex("\\bhs\\b|at night|bedtime").containsMatchIn(low) -> { frequency = "At bedtime"; times += p.reminderNight }
            Regex("\\bod\\b|once daily|once a day|1 time|one time|daily").containsMatchIn(low) -> { frequency = "Once daily"; times += slotTimes(p, 1) }
        }
        if (times.isEmpty() && !asNeeded) reasons += "Frequency not found"
        val duration = DURATION.find(block)?.let {
            val n = it.groupValues[1].toInt()
            when {
                it.groupValues[2].startsWith("w", true) -> n * 7
                it.groupValues[2].startsWith("m", true) -> n * 30
                else -> n
            }
        }
        val food = when {
            Regex("(?i)before (food|meals?)|empty stomach").containsMatchIn(block) || Regex("\\b(AC|BF)\\b").containsMatchIn(block) -> "Before food"
            Regex("(?i)after (food|meals?)").containsMatchIn(block) || Regex("\\b(PC|AF)\\b").containsMatchIn(block) -> "After food"
            Regex("(?i)with (food|meals?)").containsMatchIn(block) -> "With food"
            else -> ""
        }
        val dosage = DOSAGE.find(block)?.value ?: ""
        if (dosage.isBlank()) reasons += "Dose per time not stated — please confirm"
        return ExtractedMedicine(
            name = name, strength = strength, dosage = dosage, frequency = frequency,
            times = times.distinct().sorted(), durationDays = duration, food = food, asNeeded = asNeeded,
            uncertain = true, reasons = reasons,
        )
    }

    // ---------------------------------------------------------------- Gemini vision extraction

    const val SYSTEM_PROMPT = """You extract data from a photo of a medical prescription for a reminder app.
Return ONLY a JSON object with this exact shape:
{"doctor": string|null, "date": "YYYY-MM-DD"|null,
 "medicines": [{"name": string, "strength": string|null, "dosage": string|null, "frequency_text": string|null,
   "times_per_day": number|null, "timing": [string]|null, "as_needed": boolean, "duration_days": number|null,
   "food": "before"|"after"|"with"|null, "instructions": string|null, "confidence": "high"|"medium"|"low"}]}
Strict rules:
- Copy text exactly as written. "dosage" is the amount per time exactly as written (for example "1 tablet", "5 ml").
- If something is not clearly readable or not stated, use null. NEVER guess, infer or normalise a dose, frequency or duration.
- Do not add medicines that are not written. Do not suggest, change or comment on treatment.
- "timing" may contain only "morning","afternoon","evening","night" or "HH:mm", and only if the prescription says so.
- If the handwriting is ambiguous give your closest reading and set confidence to "low".
- An OCR text hint is provided; it may contain errors, the image is the source of truth."""

    fun fromGeminiJson(raw: String, p: UserPrefs, ocrText: String, notice: String?): ExtractedPrescription? {
        val root = runCatching { JSONObject(Gemini.cleanJson(raw)) }.getOrNull() ?: return null
        val arr = root.optJSONArray("medicines") ?: return null
        val out = ArrayList<ExtractedMedicine>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isBlank() || name == "null") continue
            fun s(k: String): String = o.optString(k, "").trim().let { if (it == "null") "" else it }
            val timing = o.optJSONArray("timing")
            val times = ArrayList<String>()
            if (timing != null) for (t in 0 until timing.length()) wordToTime(p, timing.optString(t))?.let { times += it }
            val perDay = if (o.isNull("times_per_day")) 0 else o.optInt("times_per_day", 0)
            if (times.isEmpty() && perDay in 1..4) times += slotTimes(p, perDay)
            val asNeeded = o.optBoolean("as_needed", false)
            val conf = s("confidence").lowercase()
            val reasons = ArrayList<String>()
            if (conf != "high") reasons += "Reader confidence: ${conf.ifBlank { "unknown" }}"
            if (times.isEmpty() && !asNeeded) reasons += "No timing found — choose reminder times"
            if (s("dosage").isBlank()) reasons += "Dose per time not stated — please confirm"
            val duration = if (o.isNull("duration_days")) null else o.optInt("duration_days", 0).takeIf { it > 0 }
            out += ExtractedMedicine(
                name = name, strength = s("strength"), dosage = s("dosage"), frequency = s("frequency_text"),
                times = times.distinct().sorted(), durationDays = duration,
                food = when (s("food").lowercase()) { "before" -> "Before food"; "after" -> "After food"; "with" -> "With food"; else -> "" },
                notes = s("instructions"), asNeeded = asNeeded,
                uncertain = conf != "high" || reasons.isNotEmpty(), reasons = reasons,
            )
        }
        val date = runCatching { LocalDate.parse(root.optString("date", "")) }.getOrNull()
        val doc = root.optString("doctor", "").trim().takeIf { it.isNotBlank() && it != "null" }
        return ExtractedPrescription(out, doc, date, ocrText, "Gemini vision + on-device OCR", notice)
    }
}
