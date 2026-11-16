package com.arovia.app.logic

import kotlin.math.roundToInt

enum class Tone { EXCELLENT, GOOD, ATTENTION, WARNING, CRITICAL, NEUTRAL }

data class Factor(val name: String, val valueText: String, val points: Float, val note: String)

data class ScoreResult(
    val score: Float?,
    val label: String,
    val tone: Tone,
    val factors: List<Factor>,
    val missing: List<String>,
    val reason: String?,
)

/**
 * Arovia Food Score v1 — a transparent, rule-based educational rating (not a safety certification).
 * Every input is standardised to per-100 g (or per-100 ml for drinks) before scoring.
 * Start at 7.0, subtract for sugar / saturated fat / trans fat / sodium / energy density,
 * add for fibre and protein, clamp to 0–10. Allergens are reported separately and never change the score.
 */
object FoodScore {
    const val NAME = "Arovia Food Score v1"

    val METHOD: List<String> = listOf(
        "Start from 7.0. All values are compared per 100 g (food) or per 100 ml (drinks), not per serving.",
        "Sugar: food ≤5 g 0, ≤12.5 g −1, ≤22.5 g −2, above −3 (drinks: ≤2.5 g −1, ≤5 g −2, above −3 beyond 0.5 g).",
        "Saturated fat: ≤1.5 g 0, ≤5 g −1, ≤10 g −2, above −3 (drink limits are halved).",
        "Trans fat: up to 0.5 g −0.5, above −2 (only when declared).",
        "Sodium: ≤120 mg 0, ≤400 mg −1, ≤800 mg −2, above −3 (drink limits are halved).",
        "Energy density (food only): ≤250 kcal 0, ≤400 −0.5, ≤550 −1, above −1.5.",
        "Fibre: ≥6 g +1.5, ≥3 g +1, ≥1.5 g +0.5. Protein: ≥10 g +1, ≥5 g +0.5.",
        "If energy, sugar, saturated fat or sodium is missing, no score is shown.",
    )

    fun labelFor(score: Float): Pair<String, Tone> = when {
        score >= 8.0f -> "Better nutritional profile" to Tone.EXCELLENT
        score >= 6.0f -> "Generally balanced" to Tone.GOOD
        score >= 4.0f -> "Review ingredients" to Tone.ATTENTION
        score >= 2.0f -> "Less favorable profile" to Tone.WARNING
        else -> "Poor nutritional profile" to Tone.CRITICAL
    }

    private fun band(v: Float, limits: List<Float>, pts: List<Float>): Float {
        for (i in limits.indices) if (v <= limits[i]) return pts[i]
        return pts.last()
    }

    fun compute(n: Nutrients?, drink: Boolean): ScoreResult {
        if (n == null) return ScoreResult(null, "Score unavailable", Tone.NEUTRAL, emptyList(),
            listOf("Serving size"), "Enter the serving size in g or ml so values can be compared per 100 g.")
        val missing = ArrayList<String>()
        if (n.energyKcal == null) missing += "Energy"
        if (n.sugar == null) missing += "Total sugar"
        if (n.satFat == null) missing += "Saturated fat"
        if (n.sodiumMg == null) missing += "Sodium"
        if (missing.isNotEmpty()) {
            return ScoreResult(null, "Score unavailable", Tone.NEUTRAL, emptyList(), missing,
                "The label is incomplete. Fill in the missing values to see a score — Arovia won't guess them.")
        }
        val f = ArrayList<Factor>()
        val unit = if (drink) "100 ml" else "100 g"
        var score = 7.0f

        val sugar = n.sugar!!
        val sp = if (drink) { if (sugar <= 0.5f) 0f else band(sugar, listOf(2.5f, 5f), listOf(-1f, -2f, -3f)) } else band(sugar, listOf(5f, 12.5f, 22.5f), listOf(0f, -1f, -2f, -3f))
        f += Factor("Sugar", "${fmt(sugar)} g / $unit", sp, if (sp == 0f) "Low" else if (sp > -2f) "Moderate" else "High")
        score += sp

        val sat = n.satFat!!
        val satLimits = if (drink) listOf(0.75f, 2.5f, 5f) else listOf(1.5f, 5f, 10f)
        val satp = band(sat, satLimits, listOf(0f, -1f, -2f, -3f))
        f += Factor("Saturated fat", "${fmt(sat)} g / $unit", satp, if (satp == 0f) "Low" else if (satp > -2f) "Moderate" else "High")
        score += satp

        n.transFat?.let { t ->
            val tp = when { t <= 0f -> 0f; t <= 0.5f -> -0.5f; else -> -2f }
            f += Factor("Trans fat", "${fmt(t)} g / $unit", tp, if (tp == 0f) "None declared" else "Present")
            score += tp
        } ?: run { missing += "Trans fat (not declared — not scored)" }

        val na = n.sodiumMg!!
        val naLimits = if (drink) listOf(60f, 200f, 400f) else listOf(120f, 400f, 800f)
        val nap = band(na, naLimits, listOf(0f, -1f, -2f, -3f))
        f += Factor("Sodium", "${na.roundToInt()} mg / $unit", nap, if (nap == 0f) "Low" else if (nap > -2f) "Moderate" else "High")
        score += nap

        if (!drink) {
            val e = n.energyKcal!!
            val ep = band(e, listOf(250f, 400f, 550f), listOf(0f, -0.5f, -1f, -1.5f))
            f += Factor("Energy", "${e.roundToInt()} kcal / $unit", ep, if (ep == 0f) "Moderate density" else "Energy-dense")
            score += ep
        } else {
            f += Factor("Energy", "${n.energyKcal!!.roundToInt()} kcal / $unit", 0f, "Not scored for drinks")
        }

        n.fiber?.let { fb ->
            val fp = when { fb >= 6f -> 1.5f; fb >= 3f -> 1f; fb >= 1.5f -> 0.5f; else -> 0f }
            f += Factor("Fibre", "${fmt(fb)} g / $unit", fp, if (fp > 0f) "Adds to score" else "Low")
            score += fp
        } ?: run { missing += "Fibre (not declared — not scored)" }

        n.protein?.let { pr ->
            val pp = when { pr >= 10f -> 1f; pr >= 5f -> 0.5f; else -> 0f }
            f += Factor("Protein", "${fmt(pr)} g / $unit", pp, if (pp > 0f) "Adds to score" else "Low")
            score += pp
        } ?: run { missing += "Protein (not declared — not scored)" }

        val clamped = ((score.coerceIn(0f, 10f)) * 10f).roundToInt() / 10f
        val (label, tone) = labelFor(clamped)
        return ScoreResult(clamped, label, tone, f, missing, null)
    }

    private fun fmt(v: Float): String = if (v == v.toInt().toFloat()) v.toInt().toString() else String.format("%.1f", v)

    /** "What to look for" targets: the next-better band for each factor that lost points. Not product names. */
    fun betterTargets(n: Nutrients?, drink: Boolean): List<String> {
        if (n == null) return emptyList()
        val out = ArrayList<String>()
        val unit = if (drink) "100 ml" else "100 g"
        n.sugar?.let { if (it > (if (drink) 2.5f else 5f)) out += "Sugar at or below ${if (drink) "2.5" else if (it > 12.5f) "12.5" else "5"} g per $unit (this one: ${fmt(it)} g)" }
        n.satFat?.let { if (it > (if (drink) 0.75f else 1.5f)) out += "Saturated fat at or below ${if (drink) "0.75" else if (it > 5f) "5" else "1.5"} g per $unit (this one: ${fmt(it)} g)" }
        n.sodiumMg?.let { if (it > (if (drink) 60f else 120f)) out += "Sodium at or below ${if (drink) "60" else if (it > 400f) "400" else "120"} mg per $unit (this one: ${it.roundToInt()} mg)" }
        if (!drink) n.fiber?.let { if (it < 3f) out += "Fibre of 3 g or more per 100 g (this one: ${fmt(it)} g)" }
        if (!drink) n.protein?.let { if (it < 5f) out += "Protein of 5 g or more per 100 g (this one: ${fmt(it)} g)" }
        return out
    }
}
