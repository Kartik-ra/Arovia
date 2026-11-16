@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.AppViewModel
import com.arovia.app.R
import com.arovia.app.data.UserPrefs
import com.arovia.app.health.HcStatus
import com.arovia.app.reminders.Notifications
import com.arovia.app.reminders.ReminderScheduler
import com.arovia.app.ui.components.AroviaCard
import com.arovia.app.ui.components.AroviaField
import com.arovia.app.ui.components.AroviaScreen
import com.arovia.app.ui.components.ChipGroup
import com.arovia.app.ui.components.DateField
import com.arovia.app.ui.components.Disclaimer
import com.arovia.app.ui.components.IconBadge
import com.arovia.app.ui.components.PrimaryButton
import com.arovia.app.ui.components.ScrollColumn
import com.arovia.app.ui.components.SecondaryButton
import com.arovia.app.ui.components.SegmentedChips
import com.arovia.app.ui.components.StatusPill
import com.arovia.app.ui.components.TimeField
import com.arovia.app.ui.components.openExactAlarmSettings
import com.arovia.app.ui.components.openHealthConnectStore
import com.arovia.app.ui.components.rememberHealthPermissionRequest
import com.arovia.app.ui.components.rememberNotificationPermissionRequest
import com.arovia.app.ui.components.rememberResumeTick
import com.arovia.app.logic.Tone
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import java.time.LocalDate
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.Male
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.arovia.app.ui.components.RulerPicker
import kotlin.math.roundToInt

val GOALS = listOf("Stay active", "Sleep better", "Take medicines on time", "Eat healthier", "Lose weight", "Build strength", "Heart health", "Reduce stress")
val DIETS = listOf("No preference", "Vegetarian", "Vegan", "Eggetarian", "Non-vegetarian", "Jain", "Low-carb", "Diabetic-friendly")
val ALLERGENS = listOf("Peanuts", "Tree nuts", "Milk", "Eggs", "Wheat / gluten", "Soy", "Fish", "Shellfish", "Sesame")
val LANGUAGES = listOf("English", "Hindi", "Tamil", "Telugu", "Kannada", "Malayalam", "Marathi", "Bengali", "Gujarati", "Punjabi", "Spanish", "French", "German", "Arabic")

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var step by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(vm.prefs.value) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (step > 0) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 1..3) {
                        Box(
                            Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp))
                                .background(if (i <= step) Pal.Teal else Arovia.colors.border)
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when (step) {
                    0 -> WelcomeStep()
                    1 -> StepFrame("About you", "Everything here is optional and stays on this phone. You can change it any time.") {
                        ProfileFields(draft) { draft = it }
                    }
                    2 -> StepFrame("Health preferences", "These help Arovia suggest sensible goals, check food labels for your allergies, and set default reminder times.") {
                        HealthPrefFields(draft) { draft = it }
                    }
                    else -> StepFrame("Permissions", "Arovia only asks for what each feature needs. You can skip any of these and turn them on later in Settings.") {
                        PermissionsStep(vm)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) SecondaryButton("Back", { step-- }, Modifier.weight(0.5f))
                PrimaryButton(
                    text = when (step) { 0 -> "Get started"; 3 -> "Finish setup"; else -> "Continue" },
                    onClick = {
                        if (step < 3) step++ else {
                            vm.finishOnboarding(draft)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            if (step in 1..2) {
                TextButton(onClick = { step++ }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Skip this step", color = Arovia.colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(8.dp))
        Image(painterResource(R.drawable.logo_mark), contentDescription = "Arovia logo", modifier = Modifier.size(168.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(8.dp))
        Text("Arovia", style = MaterialTheme.typography.displaySmall, color = Arovia.colors.text)
        Text("Your Personal Health Companion", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.accentText)
        Spacer(Modifier.height(18.dp))
        Text(
            "Medicine reminders, food and label scanning, smartwatch data and a friendly AI assistant — together in one calm place.",
            style = MaterialTheme.typography.bodyLarge, color = Arovia.colors.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        FeatureRow(Icons.Rounded.Medication, Pal.Meds, "Never miss a dose", "Scan a prescription, confirm it, get reliable reminders.")
        FeatureRow(Icons.Rounded.Restaurant, Pal.Nutrition, "Understand what you eat", "Photograph a meal or a food label for a clear, honest breakdown.")
        FeatureRow(Icons.Rounded.MonitorHeart, Pal.Heart, "See your health trends", "Heart rate, sleep, steps and more from Health Connect.")
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = Arovia.colors.textTertiary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("No account needed. Your data stays on this phone.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textTertiary)
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, color: Color, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, color, 44.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
        }
    }
}

@Composable
private fun StepFrame(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Arovia.colors.text)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
        content()
        Spacer(Modifier.height(12.dp))
    }
}

// ----------------------------------------------------------------------------------------- forms

@Composable
fun ProfileFields(p: UserPrefs, onChange: (UserPrefs) -> Unit) {
    val imperial = p.imperial

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AroviaField(p.name, { onChange(p.copy(name = it)) }, "Full name")
        DateField("Date of birth", p.dobEpochDay?.let { LocalDate.ofEpochDay(it) }, { onChange(p.copy(dobEpochDay = it?.toEpochDay())) },
            Modifier.fillMaxWidth(), clearable = true)
        Fmt.age(p.dobEpochDay)?.let { Text("Age: $it years", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary) }

        Text("Gender (optional)", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            GenderCard("Female", Icons.Rounded.Female, Pal.Peach, p.gender == "Female", Modifier.weight(1f)) { onChange(p.copy(gender = if (p.gender == "Female") "" else "Female")) }
            GenderCard("Male", Icons.Rounded.Male, Pal.Sky, p.gender == "Male", Modifier.weight(1f)) { onChange(p.copy(gender = if (p.gender == "Male") "" else "Male")) }
        }
        ChipGroup(listOf("Non-binary", "Prefer not to say"), setOf(p.gender), { onChange(p.copy(gender = if (p.gender == it) "" else it)) })

        Text("Measurement units", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        SegmentedChips(listOf("Metric (kg, cm)", "Imperial (lb, ft)"), if (imperial) "Imperial (lb, ft)" else "Metric (kg, cm)",
            { onChange(p.copy(imperial = it.startsWith("Imperial"))) })

        Text("Height — drag the ruler", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        if (!imperial) {
            RulerPicker(p.heightCm ?: 165f, 100f, 220f, 1f, "cm", { onChange(p.copy(heightCm = it)) }, tint = Pal.Lavender)
        } else {
            val inches = Fmt.cmToIn(p.heightCm ?: 165f)
            RulerPicker(inches, 40f, 87f, 1f, "in  (${(inches / 12).toInt()}′ ${(inches.roundToInt() % 12)}″)", { onChange(p.copy(heightCm = Fmt.inToCm(it))) }, majorEvery = 12, tint = Pal.Lavender)
        }
        Text("Weight — drag the ruler", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        if (!imperial) {
            RulerPicker(p.weightKg ?: 65f, 25f, 200f, 0.5f, "kg", { onChange(p.copy(weightKg = it)) }, majorEvery = 10, decimals = 1, tint = Pal.Mint)
        } else {
            RulerPicker(Fmt.kgToLb(p.weightKg ?: 65f), 55f, 440f, 1f, "lb", { onChange(p.copy(weightKg = Fmt.lbToKg(it))) }, majorEvery = 10, tint = Pal.Mint)
        }
        Text("Not set until you move a ruler. You can change this later in Profile.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)

        AroviaField(p.country, { onChange(p.copy(country = it)) }, "Country")
        Text("Preferred language for Arovia AI replies", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        ChipGroup(LANGUAGES, setOf(p.language), { onChange(p.copy(language = it)) })

        Text("Emergency contact (optional)", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        AroviaField(p.emergencyName, { onChange(p.copy(emergencyName = it)) }, "Contact name")
        AroviaField(p.emergencyPhone, { onChange(p.copy(emergencyPhone = it)) }, "Contact phone", keyboard = KeyboardType.Phone)
    }
}

@Composable
private fun GenderCard(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
    Column(
        modifier.clip(shape).background(if (selected) color else Color.White)
            .border(androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Pal.Ink else Arovia.colors.border), shape)
            .clickable(onClick = onClick).padding(vertical = 18.dp)
            .semantics { contentDescription = "$label${if (selected) ", selected" else ""}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color.copy(alpha = if (selected) 1f else 0.6f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Pal.Ink, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun HealthPrefFields(p: UserPrefs, onChange: (UserPrefs) -> Unit) {
    var otherAllergies by remember { mutableStateOf(p.allergies.filter { it !in ALLERGENS }.joinToString(", ")) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your goals", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        ChipGroup(GOALS, p.goals.toSet(), { g -> onChange(p.copy(goals = if (g in p.goals) p.goals - g else p.goals + g)) })

        Text("Dietary preference", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        ChipGroup(DIETS, setOf(p.diet), { onChange(p.copy(diet = if (p.diet == it) "" else it)) })

        Text("Food allergies", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        ChipGroup(ALLERGENS, p.allergies.toSet(), { a -> onChange(p.copy(allergies = if (a in p.allergies) p.allergies - a else p.allergies + a)) })
        AroviaField(otherAllergies, {
            otherAllergies = it
            val custom = it.split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() }
            onChange(p.copy(allergies = p.allergies.filter { a -> a in ALLERGENS } + custom))
        }, "Other allergies (comma separated)")

        AroviaField(p.conditions, { onChange(p.copy(conditions = it)) }, "Existing health conditions (optional)", singleLine = false, minLines = 2,
            supporting = "Shared with Arovia AI only if you allow it in Privacy settings.")
        AroviaField(p.currentMeds, { onChange(p.copy(currentMeds = it)) }, "Current medicines — notes (optional)", singleLine = false, minLines = 2,
            supporting = "Just a note. Reminders are created from the Medicines tab.")

        Text("Usual reminder times", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Morning", p.reminderMorning, { onChange(p.copy(reminderMorning = it)) }, Modifier.weight(1f))
            TimeField("Afternoon", p.reminderAfternoon, { onChange(p.copy(reminderAfternoon = it)) }, Modifier.weight(1f))
            TimeField("Night", p.reminderNight, { onChange(p.copy(reminderNight = it)) }, Modifier.weight(1f))
        }

        GoalSlider("Daily step goal", "${Fmt.int(p.stepGoal)} steps", p.stepGoal.toFloat(), 2000f..20000f, 35, Pal.Activity) { onChange(p.copy(stepGoal = it.roundToInt())) }
        GoalSlider("Sleep goal", Fmt.hm(p.sleepGoalMin), p.sleepGoalMin / 60f, 5f..10f, 9, Pal.Sleep) { onChange(p.copy(sleepGoalMin = (it * 60).roundToInt())) }
        GoalSlider("Daily water goal", "${Fmt.int(p.waterGoalMl)} ml", p.waterGoalMl.toFloat(), 1000f..4500f, 13, Pal.Water) { onChange(p.copy(waterGoalMl = (it / 50).roundToInt() * 50)) }
        GoalSlider("Daily calorie goal", "${Fmt.int(p.calorieGoal)} kcal", p.calorieGoal.toFloat(), 1200f..3500f, 22, Pal.Nutrition) { onChange(p.copy(calorieGoal = (it / 50).roundToInt() * 50)) }
        Disclaimer("Goals are your own targets, not medical advice. Ask a doctor or dietitian for personal targets.")
    }
}

@Composable
fun GoalSlider(title: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, color: Color, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Arovia.colors.text, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = Arovia.colors.border, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

// ----------------------------------------------------------------------------------------- permissions

@Composable
fun PermissionCard(
    icon: ImageVector, color: Color, title: String, why: String, granted: Boolean?, statusText: String,
    actionLabel: String?, onAction: (() -> Unit)?,
) {
    AroviaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            IconBadge(icon, color, 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                Spacer(Modifier.height(2.dp))
                Text(why, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill(if (granted == true) Tone.EXCELLENT else if (granted == false) Tone.ATTENTION else Tone.NEUTRAL, statusText)
                    if (actionLabel != null && onAction != null && granted != true) {
                        TextButton(onClick = onAction) { Text(actionLabel, color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsStep(vm: AppViewModel) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val notifOk = remember(tick, refresh) { Notifications.canPost(ctx) }
    val exactOk = remember(tick, refresh) { ReminderScheduler.canScheduleExact(ctx) }
    val health by vm.health.collectAsStateWithLifecycle()
    val askNotif = rememberNotificationPermissionRequest { refresh++ }
    val askHealth = rememberHealthPermissionRequest { refresh++; vm.refreshHealth() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PermissionCard(Icons.Rounded.Notifications, Pal.Meds, "Notifications",
            "So medicine reminders can alert you. Lock-screen text hides medicine names unless you choose otherwise.",
            notifOk, if (notifOk) "Allowed" else "Not allowed yet", "Allow") { askNotif() }
        PermissionCard(Icons.Rounded.Schedule, Pal.Attention, "Exact alarms",
            "Lets reminders ring at the exact minute instead of a few minutes late.",
            exactOk, if (exactOk) "Allowed" else "Not allowed yet", "Open setting") { openExactAlarmSettings(ctx) }
        val hcOk = if (health.status == HcStatus.AVAILABLE) health.granted.isNotEmpty() else null
        PermissionCard(Icons.Rounded.Watch, Pal.Heart, "Health Connect (optional)",
            "Reads heart rate, sleep, steps and other data your watch already shares with Health Connect. Arovia only reads, never writes, and you pick each data type.",
            hcOk,
            when (health.status) {
                HcStatus.AVAILABLE -> if (health.granted.isNotEmpty()) "${health.granted.size} data types allowed" else "Not connected"
                HcStatus.NEEDS_INSTALL_OR_UPDATE -> "Health Connect app needed"
                HcStatus.UNSUPPORTED -> "Not supported on this phone"
            },
            when (health.status) { HcStatus.AVAILABLE -> "Choose data"; HcStatus.NEEDS_INSTALL_OR_UPDATE -> "Get Health Connect"; else -> null },
        ) { if (health.status == HcStatus.AVAILABLE) askHealth() else openHealthConnectStore(ctx) }
        PermissionCard(Icons.Rounded.CameraAlt, Pal.Scanner, "Camera and photos",
            "Scanning uses your phone's own camera and photo picker, so Arovia needs no standing camera or gallery access. Only the picture you choose is shared with the app.",
            true, "No permission needed", null, null)
        PermissionCard(Icons.Rounded.Mic, Pal.Ai, "Microphone (voice assistant)",
            "Voice input uses your phone's speech service, which asks for the microphone itself when you tap the mic button. Arovia never records in the background.",
            true, "Asked only when you use it", null, null)
        Disclaimer("You can review or change all of this later in Settings → Privacy and permissions.")
    }
}

// ----------------------------------------------------------------------------------------- profile screen

@Composable
fun ProfileScreen(vm: AppViewModel, onBack: () -> Unit) {
    var draft by remember { mutableStateOf(vm.prefs.value) }
    var tab by remember { mutableStateOf("Profile") }
    AroviaScreen("Your profile", onBack) { pad ->
        ScrollColumn(pad) {
            SegmentedChips(listOf("Profile", "Health preferences"), tab, { tab = it })
            if (tab == "Profile") ProfileFields(draft) { draft = it } else HealthPrefFields(draft) { draft = it }
            PrimaryButton("Save changes", {
                vm.updatePrefs { draft.copy(onboarded = true) }
                onBack()
            }, Modifier.fillMaxWidth())
        }
    }
}
