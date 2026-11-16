package com.arovia.app.logic

import com.arovia.app.ai.Gemini
import org.json.JSONObject

/** Approximate typical values per 100 g/ml for common foods. Estimates, not laboratory data. */
data class FoodItem(
    val name: String, val kcal: Float, val protein: Float, val carbs: Float, val fat: Float,
    val fiber: Float, val sugar: Float, val sodiumMg: Float, val servingG: Float, val servingLabel: String,
    val liquid: Boolean = false,
)

object FoodDb {
    val items: List<FoodItem> = listOf(
        FoodItem("Roti / chapati (plain)", 297f, 9.8f, 51f, 7.5f, 4.5f, 1f, 120f, 40f, "1 roti"),
        FoodItem("Paratha (plain)", 326f, 7.5f, 48f, 12f, 3f, 1.5f, 250f, 80f, "1 paratha"),
        FoodItem("Rice, white (cooked)", 130f, 2.7f, 28f, 0.3f, 0.4f, 0.1f, 1f, 150f, "1 cup"),
        FoodItem("Rice, brown (cooked)", 123f, 2.7f, 25.6f, 1f, 1.6f, 0.4f, 4f, 150f, "1 cup"),
        FoodItem("Dal (cooked, home-style)", 110f, 6.5f, 16f, 2.5f, 4f, 1f, 250f, 150f, "1 katori"),
        FoodItem("Chole / chickpea curry", 140f, 6f, 18f, 5f, 5f, 2f, 300f, 150f, "1 katori"),
        FoodItem("Rajma (cooked)", 127f, 8.7f, 22.8f, 0.5f, 6.4f, 0.3f, 250f, 150f, "1 katori"),
        FoodItem("Idli", 130f, 4f, 26f, 0.4f, 1f, 0.5f, 200f, 40f, "1 idli"),
        FoodItem("Dosa (plain)", 168f, 3.9f, 29f, 3.7f, 1.5f, 0.5f, 250f, 90f, "1 dosa"),
        FoodItem("Sambar", 50f, 2.5f, 7f, 1.5f, 2f, 1.5f, 300f, 150f, "1 katori"),
        FoodItem("Upma", 150f, 3.5f, 22f, 5.5f, 2f, 1.5f, 350f, 150f, "1 bowl"),
        FoodItem("Poha", 130f, 2.5f, 25f, 2.5f, 1.5f, 1.5f, 300f, 150f, "1 plate"),
        FoodItem("Vegetable curry (mixed)", 90f, 2f, 10f, 4.5f, 3f, 3f, 300f, 150f, "1 katori"),
        FoodItem("Paneer", 265f, 18f, 1.2f, 20f, 0f, 1.2f, 22f, 50f, "50 g"),
        FoodItem("Palak paneer", 150f, 7f, 6f, 11f, 2f, 2f, 350f, 150f, "1 katori"),
        FoodItem("Egg, boiled", 155f, 13f, 1.1f, 11f, 0f, 1.1f, 124f, 50f, "1 egg"),
        FoodItem("Omelette (1 egg, oil)", 190f, 12f, 1f, 15f, 0f, 1f, 180f, 60f, "1 omelette"),
        FoodItem("Chicken breast (cooked)", 165f, 31f, 0f, 3.6f, 0f, 0f, 74f, 100f, "100 g"),
        FoodItem("Chicken curry", 140f, 12f, 4f, 8f, 1f, 1f, 350f, 150f, "1 katori"),
        FoodItem("Fish curry", 130f, 13f, 3f, 7f, 0.5f, 1f, 350f, 150f, "1 katori"),
        FoodItem("Biryani (chicken)", 170f, 8f, 22f, 6f, 1f, 1f, 400f, 250f, "1 plate"),
        FoodItem("Milk, whole", 61f, 3.2f, 4.8f, 3.3f, 0f, 5f, 43f, 200f, "1 glass", true),
        FoodItem("Curd / yogurt", 61f, 3.5f, 4.7f, 3.3f, 0f, 4.7f, 46f, 100f, "1 small bowl"),
        FoodItem("Tea with milk and sugar", 40f, 1f, 6.5f, 1.2f, 0f, 6f, 20f, 150f, "1 cup", true),
        FoodItem("Coffee with milk and sugar", 45f, 1.3f, 6.5f, 1.5f, 0f, 6f, 25f, 150f, "1 cup", true),
        FoodItem("Cola / soft drink", 42f, 0f, 10.6f, 0f, 0f, 10.6f, 4f, 250f, "1 glass", true),
        FoodItem("Orange juice", 45f, 0.7f, 10.4f, 0.2f, 0.2f, 8.4f, 1f, 200f, "1 glass", true),
        FoodItem("Banana", 89f, 1.1f, 23f, 0.3f, 2.6f, 12f, 1f, 120f, "1 medium"),
        FoodItem("Apple", 52f, 0.3f, 14f, 0.2f, 2.4f, 10f, 1f, 150f, "1 medium"),
        FoodItem("Mango", 60f, 0.8f, 15f, 0.4f, 1.6f, 14f, 1f, 150f, "1 cup"),
        FoodItem("Orange", 47f, 0.9f, 12f, 0.1f, 2.4f, 9f, 0f, 130f, "1 medium"),
        FoodItem("Bread, white", 265f, 9f, 49f, 3.2f, 2.7f, 5f, 490f, 30f, "1 slice"),
        FoodItem("Bread, whole wheat", 252f, 12.5f, 43f, 3.5f, 6f, 6f, 450f, 30f, "1 slice"),
        FoodItem("Oats (dry)", 389f, 17f, 66f, 7f, 11f, 1f, 2f, 40f, "½ cup"),
        FoodItem("Peanut butter", 588f, 25f, 20f, 50f, 6f, 9f, 430f, 16f, "1 tbsp"),
        FoodItem("Almonds", 579f, 21f, 22f, 50f, 12.5f, 4f, 1f, 28f, "handful"),
        FoodItem("Potato (boiled)", 87f, 1.9f, 20f, 0.1f, 1.8f, 0.9f, 5f, 150f, "1 medium"),
        FoodItem("French fries", 312f, 3.4f, 41f, 15f, 3.8f, 0.3f, 210f, 100f, "1 small serving"),
        FoodItem("Samosa", 262f, 3.5f, 24f, 17f, 2f, 1.5f, 400f, 60f, "1 samosa"),
        FoodItem("Pizza (cheese)", 266f, 11f, 33f, 10f, 2.3f, 3.6f, 598f, 107f, "1 slice"),
        FoodItem("Pasta (cooked)", 158f, 5.8f, 31f, 0.9f, 1.8f, 0.6f, 1f, 180f, "1 plate"),
        FoodItem("Ice cream", 207f, 3.5f, 24f, 11f, 0.7f, 21f, 80f, 100f, "1 scoop"),
        FoodItem("Biscuit (cream/sweet)", 480f, 6f, 70f, 19f, 1.5f, 30f, 350f, 30f, "3 biscuits"),
        FoodItem("Sugar", 387f, 0f, 100f, 0f, 0f, 100f, 1f, 5f, "1 tsp"),
    )

    fun search(q: String): List<FoodItem> {
        val t = q.trim().lowercase()
        return if (t.isEmpty()) items else items.filter { it.name.lowercase().contains(t) }
    }

    fun entryNutrition(i: FoodItem, grams: Float): Nutrients4 {
        val f = grams / 100f
        return Nutrients4(i.kcal * f, i.protein * f, i.carbs * f, i.fat * f, i.fiber * f, i.sugar * f, i.sodiumMg * f)
    }
}

data class Nutrients4(val kcal: Float, val protein: Float, val carbs: Float, val fat: Float, val fiber: Float, val sugar: Float, val sodiumMg: Float)

// ---------------------------------------------------------------------------- AI food estimation

data class EstimatedItem(
    val name: String,
    val portionText: String,
    val grams: Float?,
    val kcal: Float, val protein: Float, val carbs: Float, val fat: Float,
    val fiber: Float, val sugar: Float, val sodiumMg: Float,
    val confidence: String,
)

data class FoodEstimate(val items: List<EstimatedItem>, val mealGuess: String?, val notes: String)

object FoodAi {
    const val SYSTEM_PROMPT = """You estimate the nutrition of food for a personal diary app.
Return ONLY JSON of this exact shape (numbers only, no units):
{"items":[{"name":string,"portion_text":string,"portion_g":number|null,"kcal":number,"protein_g":number,"carbs_g":number,"fat_g":number,"fiber_g":number,"sugar_g":number,"sodium_mg":number,"confidence":"high"|"medium"|"low"}],
 "meal_guess":"Breakfast"|"Lunch"|"Dinner"|"Snacks"|null, "notes":string}
Rules: list each distinct food or drink separately. Nutrition values are for the estimated portion shown (not per 100 g).
Judge portion size from visible cues (plate, bowl, spoon, hand, packaging). Assume typical home or restaurant preparation.
Use "low" confidence for mixed dishes, sauces, or anything partly hidden. If there is no food, return {"items":[],"notes":"No food detected"}.
These are estimates; never claim precision."""

    fun parse(raw: String): FoodEstimate? {
        val root = runCatching { JSONObject(Gemini.cleanJson(raw)) }.getOrNull() ?: return null
        val arr = root.optJSONArray("items") ?: return null
        val out = ArrayList<EstimatedItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            fun d(k: String): Float = o.optDouble(k, 0.0).let { if (it.isNaN()) 0f else it.toFloat() }
            val name = o.optString("name", "").trim()
            if (name.isBlank()) continue
            out += EstimatedItem(
                name = name,
                portionText = o.optString("portion_text", "").trim(),
                grams = if (o.isNull("portion_g")) null else d("portion_g").takeIf { it > 0f },
                kcal = d("kcal"), protein = d("protein_g"), carbs = d("carbs_g"), fat = d("fat_g"),
                fiber = d("fiber_g"), sugar = d("sugar_g"), sodiumMg = d("sodium_mg"),
                confidence = o.optString("confidence", "low").lowercase(),
            )
        }
        val meal = root.optString("meal_guess", "").takeIf { it in listOf("Breakfast", "Lunch", "Dinner", "Snacks") }
        return FoodEstimate(out, meal, root.optString("notes", ""))
    }
}
