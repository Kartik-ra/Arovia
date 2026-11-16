@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.AppViewModel
import com.arovia.app.health.HcStatus
import com.arovia.app.logic.DoseItem
import com.arovia.app.logic.DoseStatus
import com.arovia.app.logic.Insight
import com.arovia.app.logic.Insights
import com.arovia.app.logic.Tone
import com.arovia.app.reminders.Notifications
import com.arovia.app.reminders.ReminderScheduler
import com.arovia.app.ui.components.AroviaCard
import com.arovia.app.ui.components.EmptyState
import com.arovia.app.ui.components.IconBadge
import com.arovia.app.ui.components.InfoBanner
import com.arovia.app.ui.components.PrimaryButton
import com.arovia.app.ui.components.ProgressRing
import com.arovia.app.ui.components.SampleDataBanner
import com.arovia.app.ui.components.SecondaryButton
import com.arovia.app.ui.components.SectionTitle
import com.arovia.app.ui.components.Sparkline
import com.arovia.app.ui.components.StatusPill
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.LocalSimpleMode
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Call
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.arovia.app.Assistant
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.fillMaxHeight
import com.arovia.app.ui.components.DayMark
import com.arovia.app.ui.components.MacroRow
import com.arovia.app.ui.components.PastelStat
import com.arovia.app.ui.components.PillBar
import com.arovia.app.ui.components.SemiGauge
import com.arovia.app.ui.components.WeekStrip
import kotlin.math.roundToInt

@Composable
fun HomeScreen(vm: AppViewModel, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val health by vm.health.collectAsStateWithLifecycle()
    val doses by vm.todayDoses.collectAsStateWithLifecycle()
    val adh by vm.adherence7.collectAsStateWithLifecycle()
    val foods by vm.foods.collectAsStateWithLifecycle()
    val waterMl by vm.waterTodayMl.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val medicines by vm.medicines.collectAsStateWithLifecycle()
    val simple = LocalSimpleMode.current
    val haptic = LocalHapticFeedback.current
    fun buzz() { if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

    val today = now.toLocalDate()
    var selected by remember(today) { mutableStateOf(today) }
    val b = health.bundle
    val todayFoods = remember(foods, today) { foods.filter { it.epochDay == today.toEpochDay() } }
    val insights = remember(prefs, b, adh, doses, waterMl, todayFoods, now.hour) {
        Insights.generate(prefs, b, adh, doses, waterMl, todayFoods, now)
    }
    val stale = remember(b, now.hour) { b?.newestReading()?.let { java.time.Duration.between(it, now).toHours() >= 24 } == true && b.isSample.not() }
    val alerts = remember(doses, medicines, stale, now.minute) {
        Insights.alerts(doses, medicines, stale, Notifications.canPost(ctx), ReminderScheduler.canScheduleExact(ctx))
    }
    var showAlerts by remember { mutableStateOf(false) }

    val connected = b != null
    val steps = b?.stepsOn(selected)
    val night = b?.sleepFor(selected)
    val kcalIn = todayFoods.sumOf { it.kcal.toDouble() }.roundToInt()
    val weekDays = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }
    val marks = remember(b, prefs.stepGoal, today) {
        weekDays.associateWith { d ->
            val s = b?.stepsOn(d)
            when {
                s == null -> DayMark.NONE
                s >= prefs.stepGoal -> DayMark.DONE
                s > 0 -> DayMark.PENDING
                else -> DayMark.NONE
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(Color.White).clickable { go("profile") }
                    .semantics { contentDescription = "Your profile" },
                contentAlignment = Alignment.Center,
            ) { Text(prefs.name.trim().take(1).uppercase().ifBlank { "A" }, style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Fmt.date(today), style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
                Text(
                    Fmt.greeting(now.toLocalTime()) + if (prefs.name.isNotBlank()) ", ${prefs.name.trim().split(" ").first()}" else "",
                    style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text, maxLines = 1, fontWeight = FontWeight.Bold,
                )
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { showAlerts = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Notifications, "Alerts, ${alerts.size} items", tint = Arovia.colors.text)
                if (alerts.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(11.dp).size(9.dp).clip(CircleShape).background(Pal.Critical))
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { go("settings") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Settings, "Settings", tint = Arovia.colors.text)
            }
        }

        // ---- big greeting + AI pill
        Text("How are you\nfeeling today?", style = MaterialTheme.typography.headlineLarge, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color.White).clickable { go("assistant") }
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                .semantics { contentDescription = "Ask Arovia AI" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = Pal.Lavender.copy(red = 0.55f, green = 0.45f), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Ask Arovia AI about your health…", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.size(40.dp).clip(CircleShape).background(Pal.Ink), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Mic, "Voice", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        // ---- quick actions
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            QuickAction("Scan food", Icons.Rounded.DocumentScanner, Pal.Mint, Modifier.weight(1f)) { go("food_scan") }
            QuickAction("Medicines", Icons.Rounded.Medication, Pal.Peach, Modifier.weight(1f)) { go("medicines") }
            QuickAction("Breathe", Icons.Rounded.SelfImprovement, Pal.Lavender, Modifier.weight(1f)) { go("breathe") }
            QuickAction("Reports", Icons.Rounded.Description, Pal.Sky, Modifier.weight(1f)) { go("reports") }
        }

        if (prefs.demoMode) SampleDataBanner(onTurnOff = { vm.updatePrefs { it.copy(demoMode = false) }; vm.refreshHealth() })

        // ---- week strip
        Text("This week", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
        WeekStrip(weekDays, selected, marks, today, { selected = it })
        Text("Tick = step goal reached · tap a day to see its numbers", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)

        // ---- health data connection state
        if (!connected && !health.loading) {
            ConnectCard(health.status, health.checked, onConnect = { go("devices") }, onSample = { vm.updatePrefs { it.copy(demoMode = true) }; vm.refreshHealth() })
        }
        health.error?.let { InfoBanner("Couldn't read health data: $it", tone = Tone.WARNING, actionLabel = "Retry", onAction = { vm.refreshHealth() }) }

        // ---- calorie gauge
        AroviaCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Calories today", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { go("food") }) { Text("Diary", color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold) }
            }
            SemiGauge(kcalIn.toFloat() / prefs.calorieGoal, Pal.Peach.copy(red = 0.95f, green = 0.55f, blue = 0.45f), Modifier.padding(horizontal = 20.dp), description = "Calories $kcalIn of ${prefs.calorieGoal}") {
                Text("$kcalIn", style = MaterialTheme.typography.displaySmall, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text("of ${Fmt.int(prefs.calorieGoal)} kcal", style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
            }
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MacroRow(Icons.Rounded.Egg, Color(0xFFE8956B), "Protein", todayFoods.sumOf { it.protein.toDouble() }.toFloat(), prefs.proteinGoal.toFloat())
                MacroRow(Icons.Rounded.Grain, Color(0xFFD9B44A), "Carbs", todayFoods.sumOf { it.carbs.toDouble() }.toFloat(), prefs.carbGoal.toFloat())
                MacroRow(Icons.Rounded.WaterDrop, Color(0xFF7BA7E0), "Fat", todayFoods.sumOf { it.fat.toDouble() }.toFloat(), prefs.fatGoal.toFloat())
            }
        }

        // ---- stat tiles
        if (!simple) {
            val isToday = selected == today
            val whenText = if (isToday) "Today" else Fmt.date(selected)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                val hr = b?.hrLatest
                PastelStat("Heart rate", Icons.Rounded.Favorite, Pal.Heart, hr?.value?.roundToInt()?.toString() ?: "—", "BPM",
                    hr?.let { "Latest · ${Fmt.time(it.time)}" } ?: if (connected) "No reading" else "Not connected", Modifier.weight(1f).fillMaxHeight(), { go("health_heart") }) {
                    val vals = b?.hrHourly?.takeLast(24)?.map { it.value.toFloat() }.orEmpty()
                    if (vals.size >= 2) Sparkline(vals, Pal.Heart, Modifier.fillMaxWidth().height(34.dp))
                }
                PastelStat("Steps", Icons.Rounded.DirectionsWalk, Pal.Activity, steps?.let { Fmt.int(it.roundToInt()) } ?: "—", "steps",
                    "$whenText · goal ${Fmt.int(prefs.stepGoal)}", Modifier.weight(1f).fillMaxHeight(), { go("health_activity") }) {
                    PillBar(((steps ?: 0.0) / prefs.stepGoal).toFloat(), Pal.Activity)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                PastelStat("Sleep", Icons.Rounded.Bedtime, Pal.Sleep, night?.let { Fmt.hm(it.asleepMin) } ?: "—", "",
                    night?.let { if (it.hasStages) "Deep ${Fmt.hm(it.deepMin)} · REM ${Fmt.hm(it.remMin)}" else whenText } ?: if (connected) "No sleep recorded" else "Not connected",
                    Modifier.weight(1f).fillMaxHeight(), { go("health_sleep") }) {
                    PillBar(((night?.asleepMin ?: 0).toFloat() / prefs.sleepGoalMin), Pal.Sleep)
                }
                val kcal = b?.kcalOn(selected)
                PastelStat("Active energy", Icons.Rounded.LocalFireDepartment, Pal.Nutrition, kcal?.let { Fmt.int(it.roundToInt()) } ?: "—", "kcal",
                    "$whenText · goal ${Fmt.int(prefs.activeKcalGoal)}", Modifier.weight(1f).fillMaxHeight(), { go("health_activity") }) {
                    PillBar(((kcal ?: 0.0) / prefs.activeKcalGoal).toFloat(), Pal.Nutrition)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                val sp = b?.spo2?.maxByOrNull { it.time }
                PastelStat("SpO₂", Icons.Rounded.Air, Pal.Oxygen, sp?.value?.roundToInt()?.toString() ?: "—", "%",
                    sp?.let { "Latest · ${Fmt.time(it.time)}" } ?: if (connected) "No reading yet" else "Not connected", Modifier.weight(1f).fillMaxHeight(), { go("health_oxygen") })
                val hcWater = b?.hydrationMl?.firstOrNull { it.date == today }?.value?.roundToInt() ?: 0
                val totalWater = waterMl + hcWater
                PastelStat("Water", Icons.Rounded.WaterDrop, Pal.Water, Fmt.int(totalWater), "ml", "Goal ${Fmt.int(prefs.waterGoalMl)} ml", Modifier.weight(1f).fillMaxHeight(), null) {
                    PillBar(totalWater.toFloat() / prefs.waterGoalMl, Pal.Water)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { buzz(); vm.addWater(250) }) { Text("+250 ml", color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold) }
                        if (waterMl > 0) IconButton(onClick = { vm.undoLastWater() }) { Icon(Icons.Rounded.Undo, "Undo last glass", tint = Arovia.colors.textSecondary, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
                PastelStat("Steps", Icons.Rounded.DirectionsWalk, Pal.Activity, steps?.let { Fmt.int(it.roundToInt()) } ?: "—", "steps", "Goal ${Fmt.int(prefs.stepGoal)}", Modifier.weight(1f).fillMaxHeight(), { go("health_activity") })
                PastelStat("Water", Icons.Rounded.WaterDrop, Pal.Water, Fmt.int(waterMl), "ml", "Tap to add a glass (250 ml)", Modifier.weight(1f).fillMaxHeight(), { vm.addWater(250) })
            }
        }

        // ---- medication
        SectionTitle("Today's medication", action = if (doses.isNotEmpty() || medicines.isNotEmpty()) "See all" else null, onAction = { go("medicines") })
        if (doses.isEmpty()) {
            AroviaCard(Modifier.fillMaxWidth()) {
                EmptyState(Icons.Rounded.Medication, if (medicines.isEmpty()) "No medicines yet" else "Nothing due today",
                    if (medicines.isEmpty()) "Scan a prescription or add a medicine to get reminders." else "You have no scheduled doses for today.", color = Pal.Meds,
                    actionLabel = if (medicines.isEmpty()) "Add medicine" else null, onAction = { go("medicines") })
            }
        } else {
            val shown = doses.sortedBy { it.status == DoseStatus.TAKEN || it.status == DoseStatus.SKIPPED }.take(if (simple) 3 else 5)
            shown.forEach { d -> DoseCard(d, { buzz(); vm.markDose(d, "TAKEN") }, { vm.markDose(d, "SKIPPED") }, { vm.undoDose(d) }) }
        }

        // ---- insights
        if (!simple) {
            SectionTitle("Insights")
            insights.forEach { InsightCard(it) }
            if (insights.any { it.area != "Overview" }) {
                SecondaryButton("Ask Arovia AI to explain these", {
                    vm.pendingChatPrompt = "Please explain my latest health insights in simple words: " + insights.joinToString(" ") { it.text }
                    go("assistant")
                }, Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome)
            }
        }

        // ---- devices
        AroviaCard(Modifier.fillMaxWidth(), onClick = { go("devices") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Watch, Pal.Heart, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val sources = b?.sources.orEmpty()
                    Text(
                        when {
                            prefs.demoMode -> "Sample data (demo)"
                            sources.isNotEmpty() -> sources.joinToString()
                            health.status == HcStatus.UNSUPPORTED -> "Health Connect unavailable"
                            health.status == HcStatus.NEEDS_INSTALL_OR_UPDATE -> "Health Connect needed"
                            health.granted.isEmpty() -> "Not connected"
                            else -> "Connected — no readings yet"
                        }, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text,
                    )
                    Text(
                        if (health.lastRefresh != null) "Last refreshed ${Fmt.relative(health.lastRefresh)}" + (b?.newestReading()?.let { " · newest reading ${Fmt.time(it)}" } ?: "")
                        else "Connect Health Connect to see watch data",
                        style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = Arovia.colors.textSecondary)
            }
        }

        AroviaCard(Modifier.fillMaxWidth()) {
            Text("In an emergency", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                val emNum = Assistant.emergencyNumber(prefs.country).takeWhile { it.isDigit() }
                PrimaryButton("Call $emNum", {
                    if (emNum.isNotEmpty()) runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$emNum")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, Modifier.weight(1f), Icons.Rounded.Call)
                if (prefs.emergencyPhone.isNotBlank()) SecondaryButton(prefs.emergencyName.ifBlank { "Contact" }.take(14), {
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + prefs.emergencyPhone.filter { it.isDigit() || it == '+' })).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, Modifier.weight(1f), Icons.Rounded.Call)
            }
            Text("Opens your dialer — nothing is called until you press call.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary, modifier = Modifier.padding(top = 6.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton("My health", { go("health") }, Modifier.weight(1f))
            SecondaryButton("Privacy", { go("privacy") }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showAlerts) {
        ModalBottomSheet(onDismissRequest = { showAlerts = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Alerts", style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text)
                if (alerts.isEmpty()) Text("Nothing needs your attention right now.", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
                alerts.forEach { InsightCard(it) }
            }
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.55f)))).clickable(onClick = onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Pal.Ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Pal.Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}


@Composable
fun MetricTile(
    title: String, icon: ImageVector, color: Color, value: String, unit: String, subtitle: String,
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, extra: @Composable () -> Unit = {},
) {
    AroviaCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, color, 32.dp)
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold, maxLines = 1)
            if (unit.isNotBlank()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        extra()
    }
}

@Composable
fun MacroBar(label: String, value: Float, goal: Float, color: Color) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary, modifier = Modifier.weight(1f))
            Text("${value.roundToInt()} / ${goal.roundToInt()} g", style = MaterialTheme.typography.labelMedium, color = Arovia.colors.text)
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator({ (value / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
            color = color, trackColor = Arovia.colors.border, strokeCap = StrokeCap.Round)
    }
}

@Composable
fun InsightCard(i: Insight) {
    AroviaCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(i.tone, i.area)
        }
        Spacer(Modifier.height(8.dp))
        Text(i.text, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
        Spacer(Modifier.height(6.dp))
        Text("${i.period} · ${i.source}", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
    }
}

@Composable
private fun ConnectCard(status: HcStatus, checked: Boolean, onConnect: () -> Unit, onSample: () -> Unit) {
    AroviaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Watch, Pal.Heart, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Connect your health data", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                Text(
                    when (status) {
                        HcStatus.UNSUPPORTED -> "Health Connect isn't available on this phone. You can still use medicines, food and the assistant."
                        HcStatus.NEEDS_INSTALL_OR_UPDATE -> "Install or update Health Connect to read your watch data."
                        else -> "Allow Health Connect to show heart rate, sleep, steps and more from your watch."
                    }, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Connect", onConnect, Modifier.weight(1f))
            SecondaryButton("Try sample data", onSample, Modifier.weight(1f))
        }
        if (!checked) Spacer(Modifier.height(2.dp))
    }
}

// ----------------------------------------------------------------------------------------- doses

data class DoseStyle(val color: Color, val label: String, val icon: ImageVector)

fun doseStyle(s: DoseStatus): DoseStyle = when (s) {
    DoseStatus.TAKEN -> DoseStyle(Pal.Excellent, "Taken", Icons.Rounded.CheckCircle)
    DoseStatus.SKIPPED -> DoseStyle(Pal.Neutral, "Skipped", Icons.Rounded.SkipNext)
    DoseStatus.PENDING -> DoseStyle(Pal.Attention, "Due now", Icons.Rounded.Schedule)
    DoseStatus.UPCOMING -> DoseStyle(Pal.Blue, "Upcoming", Icons.Rounded.Schedule)
    DoseStatus.MISSED -> DoseStyle(Pal.Critical, "Missed", Icons.Rounded.ErrorOutline)
}

@Composable
fun DoseStatusPill(s: DoseStatus) {
    val st = doseStyle(s)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(st.color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(st.icon, null, tint = st.color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(st.label, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.text)
    }
}

@Composable
fun DoseCard(item: DoseItem, onTaken: () -> Unit, onSkip: () -> Unit, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val m = item.medicine
    AroviaCard(modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Medication, Pal.Meds, 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name + if (m.strength.isNotBlank()) "  ${m.strength}" else "", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, maxLines = 2)
                Text(
                    listOf(Fmt.time12(item.time), m.dosage, m.foodInstruction).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                )
            }
            DoseStatusPill(item.status)
        }
        when (item.status) {
            DoseStatus.TAKEN, DoseStatus.SKIPPED -> TextButton(onClick = onUndo) { Text("Undo", color = Arovia.colors.textSecondary) }
            else -> {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PrimaryButton("Mark as taken", onTaken, Modifier.weight(1.4f))
                    SecondaryButton("Skip", onSkip, Modifier.weight(1f))
                }
            }
        }
    }
}
