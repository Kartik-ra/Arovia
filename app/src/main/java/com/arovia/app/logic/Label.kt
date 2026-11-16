package com.arovia.app.logic

import com.arovia.app.ai.Gemini
import org.json.JSONObject

data class Nutrients(
    val energyKcal: Float? = null,
    val fat: Float? = null,
    val satFat: Float? = null,
    val transFat: Float? = null,
    val carbs: Float? = null,
    val sugar: Float? = null,
    val addedSugar: Float? = null,
    val protein: Float? = null,
    val fiber: Float? = null,
    val sodiumMg: Float? = null,
) {
    fun scaled(f: Float) = Nutrients(
        energyKcal?.times(f), fat?.times(f), satFat?.times(f), transFat?.times(f), carbs?.times(f),
        sugar?.times(f), addedSugar?.times(f), protein?.times(f), fiber?.times(f), sodiumMg?.times(f),
    )
    val filledCount: Int get() = listOfNotNull(energyKcal, fat, satFat, transFat, carbs, sugar, addedSugar, protein, fiber, sodiumMg).size
}

enum class Basis(val label: String) { PER_100G("per 100 g"), PER_100ML("per 100 ml"), PER_SERVING("per serving") }

data class LabelData(
    val productName: String = "",
    val ingredients: String = "",
    val basis: Basis = Basis.PER_100G,
    val servingSize: Float? = null,
    val servingText: String = "",
    val nutrients: Nutrients = Nutrients(),
    val declaredAllergens: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val source: String = "On-device OCR",
) {
    /** Standardised per-100 values, or null when it can't be done honestly. */
    fun per100(): Nutrients? = when (basis) {
        Basis.PER_100G, Basis.PER_100ML -> nutrients
        Basis.PER_SERVING -> servingSize?.takeIf { it > 0f }?.let { nutrients.scaled(100f / it) }
    }
    val isDrink: Boolean get() = basis == Basis.PER_100ML
}

object LabelParser {
    private val NUM = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kcal|kj|mg|mcg|µg|g)?(?!\\s*%)", RegexOption.IGNORE_CASE)

    private fun numbers(line: String): List<Float> =
        NUM.findAll(line).mapNotNull { m ->
            val after = line.substring(m.range.last + 1).trimStart()
            if (after.startsWith("%")) null else m.groupValues[1].replace(',', '.').toFloatOrNull()
        }.toList()

    fun parse(text: String): LabelData {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val low = text.lowercase()
        val warnings = ArrayList<String>()

        val idx100 = Regex("per\\s*100").find(low)?.range?.first ?: -1
        val idxServ = Regex("per\\s*(serving|portion|serve)").find(low)?.range?.first ?: -1
        val firstIsServing = idxServ >= 0 && (idx100 < 0 || idxServ < idx100)
        val has100 = idx100 >= 0 || Regex("100\\s?(g|gm|ml)\\b").containsMatchIn(low)
        val drink = Regex("100\\s?ml").containsMatchIn(low)

        fun valuesFor(pred: (String) -> Boolean): Pair<Float?, Float?> {
            for ((i, l) in lines.withIndex()) {
                if (!pred(l.lowercase())) continue
                var nums = numbers(l.replace(Regex("(?i)\\bper\\s*100\\s*(g|ml)"), ""))
                if (nums.isEmpty() && i + 1 < lines.size && lines[i + 1].firstOrNull()?.isDigit() == true) nums = numbers(lines[i + 1])
                if (nums.isEmpty()) continue
                val a = nums.getOrNull(0); val b = nums.getOrNull(1)
                return if (firstIsServing) Pair(b, a) else Pair(a, b)
            }
            return Pair(null, null)
        }

        data class Pair2(val per100: Float?, val perServing: Float?)
        fun get(pred: (String) -> Boolean): Pair2 {
            val (p100, pS) = valuesFor(pred)
            return Pair2(p100, pS)
        }

        val energyLine = lines.firstOrNull { Regex("(?i)energy|calori").containsMatchIn(it) }
        var energyKcal: Float? = null
        if (energyLine != null) {
            Regex("(?i)(\\d+(?:[.,]\\d+)?)\\s*kcal").find(energyLine)?.let { energyKcal = it.groupValues[1].replace(',', '.').toFloatOrNull() }
            if (energyKcal == null) Regex("(?i)(\\d+(?:[.,]\\d+)?)\\s*kj").find(energyLine)?.let { energyKcal = it.groupValues[1].replace(',', '.').toFloatOrNull()?.div(4.184f) }
            if (energyKcal == null) energyKcal = numbers(energyLine).firstOrNull()
        }

        val fat = get { it.contains("fat") && !Regex("saturat|trans|mono|poly").containsMatchIn(it) }
        val sat = get { it.contains("saturat") }
        val trans = get { it.contains("trans") }
        val carb = get { it.contains("carbohydrate") || it.startsWith("carbs") }
        val sugar = get { it.contains("sugar") && !it.contains("added") }
        val added = get { it.contains("added sugar") || it.contains("added sugars") }
        val protein = get { it.contains("protein") }
        val fiber = get { it.contains("fibre") || it.contains("fiber") }
        val sodium = get { it.contains("sodium") }
        val salt = get { Regex("\\bsalt\\b").containsMatchIn(it) && !it.contains("sodium") }

        fun pick(p: Pair2) = if (has100) p.per100 else (p.per100 ?: p.perServing)
        val sodiumMg = pick(sodium) ?: pick(salt)?.let { it * 400f }

        val serving = Regex("(?i)serv(?:ing|e)\\s*size[^\\d]{0,20}(\\d+(?:[.,]\\d+)?)\\s*(g|gm|ml)").find(text)
        val servingSize = serving?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()

        val basis = when {
            has100 && drink -> Basis.PER_100ML
            has100 -> Basis.PER_100G
            servingSize != null -> Basis.PER_SERVING
            else -> { warnings += "Couldn't tell if the values are per 100 g or per serving — please confirm below."; Basis.PER_100G }
        }

        // ingredients block
        var ingredients = ""
        val ii = lines.indexOfFirst { it.lowercase().startsWith("ingredient") }
        if (ii >= 0) {
            val sb = StringBuilder(lines[ii].substringAfter(":", lines[ii].substring("ingredients".length.coerceAtMost(lines[ii].length))))
            var j = ii + 1
            while (j < lines.size && !Regex("(?i)nutrition|nutritional|allergen|contains|manufactur|storage|best before|mrp|fssai|net (wt|weight)|marketed").containsMatchIn(lines[j])) {
                sb.append(' ').append(lines[j]); j++
            }
            ingredients = sb.toString().replace(Regex("\\s+"), " ").trim(' ', ':', '.')
        } else warnings += "Ingredient list not found — photograph the ingredient panel too for allergen checks."

        val declared = lines.filter { Regex("(?i)^(allergen\\s*(information|advice)?|contains|may contain)\\b").containsMatchIn(it) }
            .map { it.replace(Regex("(?i)^(allergen\\s*(information|advice)?\\s*[:\\-]?)"), "").trim() }
            .filter { it.isNotBlank() }

        val n = Nutrients(
            energyKcal = energyKcal, fat = pick(fat), satFat = pick(sat), transFat = pick(trans), carbs = pick(carb),
            sugar = pick(sugar), addedSugar = pick(added), protein = pick(protein), fiber = pick(fiber), sodiumMg = sodiumMg,
        )
        if (n.filledCount < 4) warnings += "Only ${n.filledCount} nutrition values were read. Edit or add the missing ones below."
        return LabelData(
            productName = "", ingredients = ingredients, basis = basis, servingSize = servingSize,
            servingText = serving?.value.orEmpty(), nutrients = n, declaredAllergens = declared, warnings = warnings,
            source = "On-device OCR",
        )
    }

    // ---------------------------------------------------------------- Gemini structured extraction

    const val SYSTEM_PROMPT = """You read the nutrition label and ingredient list on a food package photo.
Return ONLY JSON with this exact shape (numbers only, no units):
{"product_name": string|null, "serving_size_text": string|null, "serving_amount": number|null, "serving_is_ml": boolean,
 "per_100": {"energy_kcal":n|null,"fat_g":n|null,"saturated_fat_g":n|null,"trans_fat_g":n|null,"carbs_g":n|null,"sugar_g":n|null,"added_sugar_g":n|null,"protein_g":n|null,"fiber_g":n|null,"sodium_mg":n|null,"salt_g":n|null} | null,
 "per_serving": { same keys } | null,
 "ingredients": string|null, "allergen_statements": [string], "unreadable": [string]}
Rules: copy numbers exactly as printed. Use null for anything not printed or unreadable — never estimate or calculate.
If only kJ is printed for energy, give energy_kcal = kJ / 4.184. If a column is per 100 g / 100 ml it goes in per_100; per serving/portion goes in per_serving.
"ingredients" is the full ingredient text exactly as printed. "allergen_statements" are lines such as "Contains: milk, soy" or "May contain nuts"."""

    fun fromGeminiJson(raw: String, notice: String?): LabelData? {
        val root = runCatching { JSONObject(Gemini.cleanJson(raw)) }.getOrNull() ?: return null
        fun nutrients(o: JSONObject?): Nutrients? {
            if (o == null) return null
            fun f(k: String): Float? = if (o.isNull(k) || !o.has(k)) null else o.optDouble(k, Double.NaN).takeIf { !it.isNaN() }?.toFloat()
            val sodium = f("sodium_mg") ?: f("salt_g")?.let { it * 400f }
            return Nutrients(f("energy_kcal"), f("fat_g"), f("saturated_fat_g"), f("trans_fat_g"), f("carbs_g"), f("sugar_g"), f("added_sugar_g"), f("protein_g"), f("fiber_g"), sodium)
        }
        val p100 = nutrients(root.optJSONObject("per_100"))
        val pServ = nutrients(root.optJSONObject("per_serving"))
        val isMl = root.optBoolean("serving_is_ml", false)
        val serving = if (root.isNull("serving_amount")) null else root.optDouble("serving_amount", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
        val warnings = ArrayList<String>()
        val (basis, n) = when {
            p100 != null && p100.filledCount >= 3 -> Pair(if (isMl) Basis.PER_100ML else Basis.PER_100G, p100)
            pServ != null && pServ.filledCount >= 3 -> Pair(Basis.PER_SERVING, pServ)
            else -> { warnings += "Few nutrition values were readable. Retake the photo closer, or fill them in below."; Pair(Basis.PER_100G, p100 ?: pServ ?: Nutrients()) }
        }
        val unreadable = root.optJSONArray("unreadable")
        if (unreadable != null && unreadable.length() > 0) warnings += "Unreadable on the photo: " + (0 until unreadable.length()).joinToString { unreadable.optString(it) }
        val allergens = root.optJSONArray("allergen_statements")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } } ?: emptyList()
        fun s(k: String) = root.optString(k, "").trim().let { if (it == "null") "" else it }
        return LabelData(
            productName = s("product_name"), ingredients = s("ingredients"), basis = basis, servingSize = serving,
            servingText = s("serving_size_text"), nutrients = n, declaredAllergens = allergens, warnings = warnings,
            source = "Gemini vision + on-device OCR",
        )
    }
}

// ------------------------------------------------------------------------ allergens & notes

data class AllergenHit(val allergen: String, val matchedTerms: List<String>)

object Allergens {
    private val MAP: Map<String, List<String>> = linkedMapOf(
        "Milk" to listOf("milk", "whey", "casein", "caseinate", "lactose", "butter", "ghee", "cream", "curd", "yogurt", "yoghurt", "paneer", "cheese", "milk solids", "skimmed milk"),
        "Egg" to listOf("egg", "albumin", "mayonnaise", "lysozyme"),
        "Peanut" to listOf("peanut", "groundnut", "arachis"),
        "Tree nuts" to listOf("almond", "cashew", "walnut", "hazelnut", "pistachio", "pecan", "macadamia", "brazil nut", "tree nut"),
        "Soy" to listOf("soy", "soya", "soybean", "tofu", "edamame"),
        "Wheat / gluten" to listOf("wheat", "maida", "gluten", "atta", "barley", "rye", "semolina", "rava", "suji", "malt", "refined flour"),
        "Fish" to listOf("fish", "anchovy", "tuna", "salmon", "cod"),
        "Shellfish" to listOf("shrimp", "prawn", "crab", "lobster", "shellfish", "crustacean", "mollusc", "oyster", "squid"),
        "Sesame" to listOf("sesame", "til ", "tahini"),
        "Mustard" to listOf("mustard"),
        "Celery" to listOf("celery"),
        "Sulphites" to listOf("sulphite", "sulfite", "sulphur dioxide", "sulfur dioxide", "ins 220", "e220", "ins 223", "e223"),
    )

    fun detect(ingredients: String, declared: List<String>): List<AllergenHit> {
        val hay = (" " + ingredients + " " + declared.joinToString(" ") + " ").lowercase()
        return MAP.mapNotNull { (name, terms) ->
            val found = terms.filter { t -> Regex("(?<![a-z])${Regex.escape(t.trim())}(?![a-z])").containsMatchIn(hay) }
            if (found.isEmpty()) null else AllergenHit(name, found.map { it.trim() }.distinct())
        }
    }

    /** Does a detected allergen match something the user said they are allergic to? */
    fun matchesUser(hit: AllergenHit, userAllergies: List<String>): Boolean {
        val keys = (listOf(hit.allergen.lowercase()) + hit.matchedTerms.map { it.lowercase() })
        return userAllergies.any { a ->
            val al = a.trim().lowercase()
            al.isNotEmpty() && keys.any { k -> k.contains(al) || al.contains(k) }
        }
    }
}

object IngredientNotes {
    private val ADDED_SUGARS = listOf("sugar", "glucose", "fructose", "dextrose", "maltodextrin", "invert sugar", "syrup", "jaggery", "honey", "molasses", "corn syrup")

    /** Neutral, factual notes only — never a "good/bad ingredient" verdict. */
    fun notes(ingredients: String): List<String> {
        if (ingredients.isBlank()) return emptyList()
        val parts = ingredients.lowercase().split(Regex("[,;]")).map { it.trim() }.filter { it.isNotEmpty() }
        val low = ingredients.lowercase()
        val out = ArrayList<String>()
        out += "Ingredients are listed from largest to smallest amount by weight."
        val top3 = parts.take(3)
        if (top3.any { p -> ADDED_SUGARS.any { p.contains(it) } }) out += "A sugar or syrup appears among the first three ingredients."
        val sugarNames = ADDED_SUGARS.filter { low.contains(it) }
        if (sugarNames.size >= 2) out += "Sugar appears under several names (${sugarNames.take(4).joinToString()}), so it may add up."
        if (Regex("palm oil|palmolein|hydrogenated|shortening|vanaspati").containsMatchIn(low)) out += "Contains palm or hydrogenated fats, which usually add saturated fat."
        if (Regex("aspartame|sucralose|acesulfame|saccharin|stevia|sorbitol|xylitol|ins 95\\d|e95\\d|ins 96\\d|e96\\d").containsMatchIn(low)) out += "Contains sweeteners other than sugar. Approved sweeteners are regulated; check your own dietary advice."
        val additiveCount = Regex("\\b(ins|e)\\s?\\d{3}[a-z]?").findAll(low).count()
        if (additiveCount > 0) out += "$additiveCount additive code(s) listed (INS/E numbers). Codes are just standard labels, not a warning by themselves."
        if (Regex("flavou?r|flavou?ring").containsMatchIn(low)) out += "Contains added flavourings."
        return out
    }
}
