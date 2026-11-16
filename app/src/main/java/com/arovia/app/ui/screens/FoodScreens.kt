@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.AppViewModel
import com.arovia.app.JobState
import com.arovia.app.ai.ImageTools
import com.arovia.app.data.FoodEntry
import com.arovia.app.logic.AllergenHit
import com.arovia.app.logic.Allergens
import com.arovia.app.logic.Basis
import com.arovia.app.logic.EstimatedItem
import com.arovia.app.logic.FoodDb
import com.arovia.app.logic.FoodItem
import com.arovia.app.logic.FoodScore
import com.arovia.app.logic.IngredientNotes
import com.arovia.app.logic.LabelData
import com.arovia.app.logic.Nutrients
import com.arovia.app.logic.Tone
import com.arovia.app.ui.components.*
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.WaterDrop
import kotlin.math.roundToInt

private val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

private fun defaultMeal(hour: Int) = when (hour) {
    in 4..10 -> "Breakfast"
    in 11..15 -> "Lunch"
    in 16..18 -> "Snacks"
    else -> "Dinner"
}

private fun millisOn(day: LocalDate): Long {
    // Entries logged for a past day are stamped at midday of that day; today's use the real clock.
    return if (day == LocalDate.now()) System.currentTimeMillis()
    else day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

private fun f1(v: Float): String = if (v == v.roundToInt().toFloat()) v.roundToInt().toString() else String.format("%.1f", v)

// =============================================================================== diary

@Composable
fun FoodScreen(vm: AppViewModel, go: (String) -> Unit) {
    val foods by vm.foods.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var day by remember { mutableStateOf(LocalDate.now()) }
    val list = remember(foods, day) { foods.filter { it.epochDay == day.toEpochDay() } }
    val kcal = list.sumOf { it.kcal.toDouble() }.roundToInt()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Food diary", style = MaterialTheme.typography.headlineSmall, color = Arovia.colors.text, modifier = Modifier.padding(top = 12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryButton("Scan meal", { go("food_scan") }, Modifier.weight(1f), Icons.Rounded.AddAPhoto)
            SecondaryButton("Add food", { go("food_search") }, Modifier.weight(1f), Icons.Rounded.Search)
        }
        SecondaryButton("Scan a packaged-food label", { go("label_scan") }, Modifier.fillMaxWidth(), Icons.Rounded.QrCodeScanner)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.Rounded.ChevronLeft, "Previous day", tint = Arovia.colors.text) }
            Text(
                if (day == LocalDate.now()) "Today" else Fmt.date(day), style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            IconButton(onClick = { day = day.plusDays(1) }, enabled = day.isBefore(LocalDate.now())) {
                Icon(Icons.Rounded.ChevronRight, "Next day", tint = if (day.isBefore(LocalDate.now())) Arovia.colors.text else Arovia.colors.textTertiary)
            }
        }

        AroviaCard(Modifier.fillMaxWidth()) {
            com.arovia.app.ui.components.SemiGauge(
                kcal.toFloat() / prefs.calorieGoal, androidx.compose.ui.graphics.Color(0xFFF0997A), Modifier.padding(horizontal = 20.dp),
                description = "Calories $kcal of ${prefs.calorieGoal}",
            ) {
                Text("$kcal", style = MaterialTheme.typography.displaySmall, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text("of ${Fmt.int(prefs.calorieGoal)} kcal", style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
            }
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                com.arovia.app.ui.components.MacroRow(Icons.Rounded.Egg, androidx.compose.ui.graphics.Color(0xFFE8956B), "Protein", list.sumOf { it.protein.toDouble() }.toFloat(), prefs.proteinGoal.toFloat())
                com.arovia.app.ui.components.MacroRow(Icons.Rounded.Grain, androidx.compose.ui.graphics.Color(0xFFD9B44A), "Carbs", list.sumOf { it.carbs.toDouble() }.toFloat(), prefs.carbGoal.toFloat())
                com.arovia.app.ui.components.MacroRow(Icons.Rounded.WaterDrop, androidx.compose.ui.graphics.Color(0xFF7BA7E0), "Fat", list.sumOf { it.fat.toDouble() }.toFloat(), prefs.fatGoal.toFloat())
            }
        }

        if (list.isEmpty()) {
            AroviaCard(Modifier.fillMaxWidth()) {
                EmptyState(Icons.Rounded.Restaurant, "Nothing logged", "Scan a meal, search a food or add one by hand.", color = Pal.Nutrition)
            }
        }
        MEALS.forEach { meal ->
            val items = list.filter { it.mealType == meal }
            if (items.isNotEmpty()) {
                SectionTitle("$meal · ${items.sumOf { it.kcal.toDouble() }.roundToInt()} kcal")
                AroviaCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                    items.forEachIndexed { i, e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                                Text(
                                    listOf(e.portion, "${e.kcal.roundToInt()} kcal", "P ${f1(e.protein)} · C ${f1(e.carbs)} · F ${f1(e.fat)} g").filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                                )
                                if (e.estimated) Text("AI estimate — approximate", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
                            }
                            IconButton(onClick = { vm.deleteFood(e.id) }) { Icon(Icons.Rounded.Delete, "Delete ${e.name}", tint = Arovia.colors.textSecondary) }
                        }
                        if (i < items.lastIndex) HorizontalDivider(color = Arovia.colors.border)
                    }
                }
            }
        }
        Disclaimer("Calories and nutrients from photos or the built-in list are approximate. Arovia is for general wellness and is not a diet prescription.")
        Spacer(Modifier.height(16.dp))
    }
}

// =============================================================================== AI food scan

private class EditableFood(i: EstimatedItem) {
    var include by mutableStateOf(true)
    var name by mutableStateOf(i.name)
    var portion by mutableStateOf(i.portionText)
    var kcal by mutableStateOf(f1(i.kcal))
    var protein by mutableStateOf(f1(i.protein))
    var carbs by mutableStateOf(f1(i.carbs))
    var fat by mutableStateOf(f1(i.fat))
    val fiber = i.fiber
    val sugar = i.sugar
    val sodium = i.sodiumMg
    val confidence = i.confidence
}

@Composable
fun FoodScanScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val state by vm.foodScan.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.resetFoodScan() }
    val source = rememberImageSource { uri -> vm.scanFoodPhoto(uri) }
    var meal by remember { mutableStateOf(defaultMeal(now.hour)) }

    AroviaScreen("Scan a meal", back) { pad ->
        ScrollColumn(pad) {
            when (val s = state) {
                is JobState.Working -> LoadingBlock(s.message)
                is JobState.Done -> {
                    val res = s.value
                    val items = remember(res) { mutableStateListOf<EditableFood>().also { l -> res.estimate.items.forEach { l += EditableFood(it) } } }
                    val preview = remember(res) { ImageTools.loadFile(res.imagePath) }
                    InfoBanner("These numbers are an AI estimate from ${if (res.fromText) "your description" else "the photo"}. Portions are hard to judge, so please adjust anything that looks off.", tone = Tone.ATTENTION, icon = Icons.Rounded.Warning)
                    preview?.let { Image(it.asImageBitmap(), "Meal photo", Modifier.fillMaxWidth().heightIn(max = 200.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
                    if (res.estimate.notes.isNotBlank()) Text(res.estimate.notes, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                    Text("Meal", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                    SegmentedChips(MEALS, meal, { meal = it })
                    items.forEach { m ->
                        AroviaCard(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Confidence: ${m.confidence}", style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary, modifier = Modifier.weight(1f))
                                Switch(m.include, { m.include = it })
                            }
                            if (m.include) {
                                Spacer(Modifier.height(6.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AroviaField(m.name, { m.name = it }, "Food")
                                    AroviaField(m.portion, { m.portion = it }, "Portion")
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AroviaField(m.kcal, { m.kcal = it }, "Calories", Modifier.weight(1f), KeyboardType.Decimal, suffix = "kcal")
                                        AroviaField(m.protein, { m.protein = it }, "Protein", Modifier.weight(1f), KeyboardType.Decimal, suffix = "g")
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AroviaField(m.carbs, { m.carbs = it }, "Carbs", Modifier.weight(1f), KeyboardType.Decimal, suffix = "g")
                                        AroviaField(m.fat, { m.fat = it }, "Fat", Modifier.weight(1f), KeyboardType.Decimal, suffix = "g")
                                    }
                                }
                            }
                        }
                    }
                    PrimaryButton("Save to diary", {
                        val ts = System.currentTimeMillis()
                        val entries = items.filter { it.include && it.name.isNotBlank() }.map {
                            FoodEntry(
                                name = it.name.trim(), mealType = meal, epochDay = LocalDate.now().toEpochDay(), timestamp = ts,
                                kcal = Fmt.parseFloat(it.kcal) ?: 0f, protein = Fmt.parseFloat(it.protein) ?: 0f,
                                carbs = Fmt.parseFloat(it.carbs) ?: 0f, fat = Fmt.parseFloat(it.fat) ?: 0f,
                                fiber = it.fiber, sugar = it.sugar, sodiumMg = it.sodium, portion = it.portion.trim(),
                                source = if (res.fromText) "ai-text" else "photo", estimated = true, imagePath = res.imagePath,
                            )
                        }
                        if (entries.isNotEmpty()) vm.addFoods(entries)
                        vm.resetFoodScan()
                        back()
                    }, Modifier.fillMaxWidth(), enabled = items.any { it.include })
                    SecondaryButton("Start over", { vm.resetFoodScan() }, Modifier.fillMaxWidth())
                }
                else -> {
                    if (s is JobState.Failed) {
                        InfoBanner(s.message, tone = Tone.WARNING, actionLabel = if (s.needsKey) "Open settings" else null, onAction = if (s.needsKey) ({ go("settings") }) else null)
                    }
                    AroviaCard(Modifier.fillMaxWidth()) {
                        Text("Photograph your meal", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                        Spacer(Modifier.height(6.dp))
                        Text("Shoot from above in good light so every item is visible. Arovia AI estimates what's on the plate; you review before anything is saved.", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton("Take photo", source.takePhoto, Modifier.fillMaxWidth(), Icons.Rounded.AddAPhoto)
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton("Choose from gallery", source.pickPhoto, Modifier.fillMaxWidth(), Icons.Rounded.Image)
                    }
                    AroviaCard(Modifier.fillMaxWidth()) {
                        Text("Or describe it", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                        Spacer(Modifier.height(8.dp))
                        AroviaField(text, { text = it }, "e.g. 2 rotis, dal and a bowl of curd", singleLine = false, minLines = 2)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("Estimate", { vm.estimateFoodText(text.trim()) }, Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome, enabled = text.isNotBlank())
                    }
                    SecondaryButton("Search the food list instead", { go("food_search") }, Modifier.fillMaxWidth(), Icons.Rounded.Search)
                    Disclaimer("The photo is sent to your chosen AI provider (Settings → Arovia AI) using your API key to estimate the meal. It isn't used for anything else by Arovia.")
                }
            }
        }
    }
}

// =============================================================================== search / manual add

@Composable
fun FoodSearchScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val now by vm.now.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<FoodItem?>(null) }
    var manual by remember { mutableStateOf(false) }
    val results = remember(q) { FoodDb.search(q) }

    AroviaScreen("Add food", back) { pad ->
        ScrollColumn(pad, spacing = 10.dp) {
            AroviaField(q, { q = it }, "Search foods")
            SecondaryButton("Enter calories manually", { manual = true }, Modifier.fillMaxWidth(), Icons.Rounded.Add)
            Text("Built-in values are typical averages, not exact for your recipe or brand.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
            if (results.isEmpty()) {
                EmptyState(Icons.Rounded.Fastfood, "No match", "Try another word, or enter the values manually.", color = Pal.Nutrition)
            }
            results.forEach { it ->
                AroviaCard(Modifier.fillMaxWidth(), onClick = { picked = it }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.name, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                            Text("${it.servingLabel} · ${f1(it.kcal * it.servingG / 100f)} kcal", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                        }
                        Icon(Icons.Rounded.Add, "Add ${it.name}", tint = Arovia.colors.accentText)
                    }
                }
            }
        }
    }

    picked?.let { item ->
        var grams by remember(item) { mutableStateOf(f1(item.servingG)) }
        var meal by remember(item) { mutableStateOf(defaultMeal(now.hour)) }
        val g = Fmt.parseFloat(grams) ?: 0f
        val n = FoodDb.entryNutrition(item, g)
        ModalBottomSheet(onDismissRequest = { picked = null }, containerColor = Arovia.colors.bgAlt) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text)
                AroviaField(grams, { grams = it }, if (item.liquid) "Amount" else "Weight", keyboard = KeyboardType.Decimal, suffix = if (item.liquid) "ml" else "g", supporting = "1 serving = ${item.servingLabel} (${f1(item.servingG)} ${if (item.liquid) "ml" else "g"})")
                SegmentedChips(MEALS, meal, { meal = it })
                Text("${n.kcal.roundToInt()} kcal · P ${f1(n.protein)} g · C ${f1(n.carbs)} g · F ${f1(n.fat)} g", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                PrimaryButton("Add to diary", {
                    vm.addFood(
                        FoodEntry(
                            name = item.name, mealType = meal, epochDay = LocalDate.now().toEpochDay(), timestamp = System.currentTimeMillis(),
                            kcal = n.kcal, protein = n.protein, carbs = n.carbs, fat = n.fat, fiber = n.fiber, sugar = n.sugar, sodiumMg = n.sodiumMg,
                            portion = "${f1(g)} ${if (item.liquid) "ml" else "g"}", source = "search", estimated = true,
                        )
                    )
                    picked = null
                    back()
                }, Modifier.fillMaxWidth(), enabled = g > 0f)
            }
        }
    }

    if (manual) {
        var name by remember { mutableStateOf("") }
        var kcal by remember { mutableStateOf("") }
        var p by remember { mutableStateOf("") }
        var c by remember { mutableStateOf("") }
        var f by remember { mutableStateOf("") }
        var meal by remember { mutableStateOf(defaultMeal(now.hour)) }
        ModalBottomSheet(onDismissRequest = { manual = false }, containerColor = Arovia.colors.bgAlt) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add manually", style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text)
                AroviaField(name, { name = it }, "Food name")
                AroviaField(kcal, { kcal = it }, "Calories", keyboard = KeyboardType.Decimal, suffix = "kcal")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AroviaField(p, { p = it }, "Protein", Modifier.weight(1f), KeyboardType.Decimal, suffix = "g")
                    AroviaField(c, { c = it }, "Carbs", Modifier.weight(1f), KeyboardType.Decimal, suffix = "g")
                    AroviaField(f, { f = it }, "Fat", Modifier.weight(1f), KeyboardType.Decimal, suffix = "g")
                }
                SegmentedChips(MEALS, meal, { meal = it })
                PrimaryButton("Add to diary", {
                    vm.addFood(
                        FoodEntry(
                            name = name.trim(), mealType = meal, epochDay = LocalDate.now().toEpochDay(), timestamp = System.currentTimeMillis(),
                            kcal = Fmt.parseFloat(kcal) ?: 0f, protein = Fmt.parseFloat(p) ?: 0f, carbs = Fmt.parseFloat(c) ?: 0f, fat = Fmt.parseFloat(f) ?: 0f,
                            source = "manual", estimated = false,
                        )
                    )
                    manual = false
                    back()
                }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && Fmt.parseFloat(kcal) != null)
            }
        }
    }
}

// =============================================================================== label scanner

@Composable
fun LabelScanScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val state by vm.labelScan.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.resetLabel() }
    val source = rememberImageSource { uri -> vm.scanLabel(uri) }

    AroviaScreen("Scan food label", back) { pad ->
        ScrollColumn(pad) {
            when (val s = state) {
                is JobState.Working -> LoadingBlock(s.message)
                is JobState.Done -> LabelResultView(vm, s.value.label, back) { vm.resetLabel() }
                else -> {
                    if (s is JobState.Failed) InfoBanner(s.message, tone = Tone.WARNING)
                    AroviaCard(Modifier.fillMaxWidth()) {
                        Text("Photograph the nutrition table", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                        Spacer(Modifier.height(6.dp))
                        Text("Include the ingredients list if you can. Arovia reads the numbers, shows them for you to check, then explains the Arovia Food Score step by step.", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton("Take photo", source.takePhoto, Modifier.fillMaxWidth(), Icons.Rounded.AddAPhoto)
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton("Choose from gallery", source.pickPhoto, Modifier.fillMaxWidth(), Icons.Rounded.Image)
                    }
                    Disclaimer("The score is an educational, rule-based rating of the nutrition table. It is not a medical judgement or a safety certification.")
                }
            }
        }
    }
}

@Composable
private fun NutrientField(label: String, value: String, onChange: (String) -> Unit, suffix: String, modifier: Modifier = Modifier) {
    AroviaField(value, onChange, label, modifier, KeyboardType.Decimal, suffix = suffix)
}

@Composable
private fun ColumnScope.LabelResultView(vm: AppViewModel, label: LabelData, back: () -> Unit, onRescan: () -> Unit) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val n0 = label.nutrients
    var name by remember(label) { mutableStateOf(label.productName) }
    var basis by remember(label) { mutableStateOf(label.basis) }
    var serving by remember(label) { mutableStateOf(label.servingSize?.let { f1(it) } ?: "") }
    var ingredients by remember(label) { mutableStateOf(label.ingredients) }
    var kcal by remember(label) { mutableStateOf(n0.energyKcal?.let { f1(it) } ?: "") }
    var fat by remember(label) { mutableStateOf(n0.fat?.let { f1(it) } ?: "") }
    var sat by remember(label) { mutableStateOf(n0.satFat?.let { f1(it) } ?: "") }
    var trans by remember(label) { mutableStateOf(n0.transFat?.let { f1(it) } ?: "") }
    var carbs by remember(label) { mutableStateOf(n0.carbs?.let { f1(it) } ?: "") }
    var sugar by remember(label) { mutableStateOf(n0.sugar?.let { f1(it) } ?: "") }
    var added by remember(label) { mutableStateOf(n0.addedSugar?.let { f1(it) } ?: "") }
    var protein by remember(label) { mutableStateOf(n0.protein?.let { f1(it) } ?: "") }
    var fiber by remember(label) { mutableStateOf(n0.fiber?.let { f1(it) } ?: "") }
    var sodium by remember(label) { mutableStateOf(n0.sodiumMg?.let { f1(it) } ?: "") }
    var showMethod by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    val edited = LabelData(
        productName = name, ingredients = ingredients, basis = basis, servingSize = Fmt.parseFloat(serving),
        servingText = label.servingText, declaredAllergens = label.declaredAllergens, warnings = label.warnings, source = label.source,
        nutrients = Nutrients(
            Fmt.parseFloat(kcal), Fmt.parseFloat(fat), Fmt.parseFloat(sat), Fmt.parseFloat(trans), Fmt.parseFloat(carbs),
            Fmt.parseFloat(sugar), Fmt.parseFloat(added), Fmt.parseFloat(protein), Fmt.parseFloat(fiber), Fmt.parseFloat(sodium),
        ),
    )
    val per100 = edited.per100()
    val result = FoodScore.compute(per100, edited.isDrink)
    val hits: List<AllergenHit> = remember(ingredients, label) { Allergens.detect(ingredients, label.declaredAllergens) }

    InfoBanner("Read via ${label.source}. Check these numbers against the pack — fix any that are wrong and the score updates.", tone = Tone.ATTENTION, icon = Icons.Rounded.Warning)
    label.warnings.forEach { InfoBanner(it, tone = Tone.NEUTRAL) }

    // score
    AroviaCard(Modifier.fillMaxWidth()) {
        Text(FoodScore.NAME, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(result.score?.let { it / 10f }, Pal.tone(result.tone), size = 96.dp) {
                Text(result.score?.let { f1(it) } ?: "—", style = MaterialTheme.typography.headlineSmall, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                StatusPill(result.tone, result.label)
                Spacer(Modifier.height(6.dp))
                Text(result.reason ?: "Out of 10. Compared per ${if (edited.isDrink) "100 ml" else "100 g"}.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
            }
        }
        if (result.missing.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Missing: ${result.missing.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
        }
        if (result.factors.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            result.factors.forEach { fc ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(fc.name, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                        Text("${fc.valueText} · ${fc.note}", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                    }
                    Text((if (fc.points > 0f) "+" else "") + f1(fc.points), style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                }
            }
        }
        TextButton(onClick = { showMethod = !showMethod }) { Text(if (showMethod) "Hide how the score works" else "How is this calculated?", color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold) }
        if (showMethod) FoodScore.METHOD.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary, modifier = Modifier.padding(bottom = 4.dp)) }
    }

    // allergens
    if (hits.isNotEmpty() || prefs.allergies.isNotEmpty()) {
        AroviaCard(Modifier.fillMaxWidth()) {
            Text("Allergens", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            Spacer(Modifier.height(6.dp))
            if (hits.isEmpty()) Text("None found in the text that was read. This is not a guarantee — always read the pack.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
            hits.forEach { h ->
                val mine = Allergens.matchesUser(h, prefs.allergies)
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(if (mine) Tone.CRITICAL else Tone.ATTENTION, if (mine) "Matches your allergy" else "Contains")
                    Spacer(Modifier.width(8.dp))
                    Text("${h.allergen} (${h.matchedTerms.joinToString()})", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.text)
                }
            }
        }
    }

    val notes = remember(ingredients) { IngredientNotes.notes(ingredients) }
    if (notes.isNotEmpty()) {
        AroviaCard(Modifier.fillMaxWidth()) {
            Text("About the ingredients", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            Spacer(Modifier.height(6.dp))
            notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary, modifier = Modifier.padding(bottom = 4.dp)) }
        }
    }
    val targets = FoodScore.betterTargets(per100, edited.isDrink)
    if (targets.isNotEmpty()) {
        AroviaCard(Modifier.fillMaxWidth()) {
            Text("What to look for in a similar product", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            Spacer(Modifier.height(6.dp))
            targets.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary, modifier = Modifier.padding(bottom = 4.dp)) }
        }
    }

    // editable data
    AroviaCard(Modifier.fillMaxWidth()) {
        Text("Label values (edit if wrong)", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AroviaField(name, { name = it }, "Product name")
            Text("Values on the pack are", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
            SegmentedChips(Basis.values().map { it.label }, basis.label, { l -> basis = Basis.values().first { it.label == l } })
            AroviaField(serving, { serving = it }, "Serving size", keyboard = KeyboardType.Decimal, suffix = if (basis == Basis.PER_100ML) "ml" else "g",
                supporting = if (basis == Basis.PER_SERVING && Fmt.parseFloat(serving) == null) "Needed to compare per 100 g" else null)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NutrientField("Energy", kcal, { kcal = it }, "kcal", Modifier.weight(1f))
                NutrientField("Fat", fat, { fat = it }, "g", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NutrientField("Saturated fat", sat, { sat = it }, "g", Modifier.weight(1f))
                NutrientField("Trans fat", trans, { trans = it }, "g", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NutrientField("Carbs", carbs, { carbs = it }, "g", Modifier.weight(1f))
                NutrientField("Total sugar", sugar, { sugar = it }, "g", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NutrientField("Added sugar", added, { added = it }, "g", Modifier.weight(1f))
                NutrientField("Protein", protein, { protein = it }, "g", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NutrientField("Fibre", fiber, { fiber = it }, "g", Modifier.weight(1f))
                NutrientField("Sodium", sodium, { sodium = it }, "mg", Modifier.weight(1f))
            }
            AroviaField(ingredients, { ingredients = it }, "Ingredients", singleLine = false, minLines = 3)
        }
    }

    // log one serving
    val perServing: Nutrients? = when {
        basis == Basis.PER_SERVING -> edited.nutrients
        edited.servingSize != null && per100 != null -> per100.scaled(edited.servingSize!! / 100f)
        else -> null
    }
    if (perServing?.energyKcal != null) {
        PrimaryButton(if (saved) "Added to diary" else "Add one serving to diary", {
            vm.addFood(
                FoodEntry(
                    name = name.ifBlank { "Packaged food" }, mealType = defaultMeal(now.hour), epochDay = LocalDate.now().toEpochDay(),
                    timestamp = System.currentTimeMillis(), kcal = perServing.energyKcal ?: 0f, protein = perServing.protein ?: 0f,
                    carbs = perServing.carbs ?: 0f, fat = perServing.fat ?: 0f, fiber = perServing.fiber ?: 0f,
                    sugar = perServing.sugar ?: 0f, sodiumMg = perServing.sodiumMg ?: 0f,
                    portion = if (basis == Basis.PER_SERVING) (label.servingText.ifBlank { "1 serving" }) else "${serving} ${if (edited.isDrink) "ml" else "g"}",
                    source = "label", estimated = false,
                )
            )
            saved = true
        }, Modifier.fillMaxWidth(), enabled = !saved)
    }
    SecondaryButton("Scan another label", onRescan, Modifier.fillMaxWidth())
    Disclaimer("The Arovia Food Score is an educational rating based only on the nutrition table. It isn't medical advice or a safety certification.")
    Spacer(Modifier.height(16.dp))
}
