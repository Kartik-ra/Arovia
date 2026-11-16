@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.AppViewModel
import com.arovia.app.data.ManualMetric
import com.arovia.app.health.HcStatus
import com.arovia.app.health.HealthBundle
import com.arovia.app.health.SleepNight
import com.arovia.app.health.SleepStage
import com.arovia.app.logic.Tone
import com.arovia.app.ui.components.*
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private enum class Range(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month"), CUSTOM("Custom") }

private val SECTIONS = listOf(
    "heart" to "Heart", "sleep" to "Sleep", "activity" to "Activity", "oxygen" to "Oxygen", "body" to "Body", "more" to "More",
)

private val hourFmt = DateTimeFormatter.ofPattern("h a", Locale.getDefault())

private fun daysIn(from: LocalDate, to: LocalDate): List<LocalDate> =
    generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

private fun dayLabel(d: LocalDate, n: Int) = if (n <= 7) Fmt.dow(d) else Fmt.shortDate(d)
private fun inRange(d: LocalDate, from: LocalDate, to: LocalDate) = !d.isBefore(from) && !d.isAfter(to)
private fun metricTime(m: ManualMetric): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(m.timestamp), ZoneId.systemDefault())

@Composable
fun HealthScreen(vm: AppViewModel, section: String, go: (String) -> Unit) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val hs by vm.health.collectAsStateWithLifecycle()
    val manual by vm.manual.collectAsStateWithLifecycle()
    val tick = rememberResumeTick()
    val today = LocalDate.now()

    var sec by remember(section) { mutableStateOf(section.takeIf { s -> SECTIONS.any { it.first == s } } ?: "heart") }
    var range by remember { mutableStateOf(Range.WEEK) }
    var day by remember { mutableStateOf(today) }
    var cFrom by remember { mutableStateOf(today.minusDays(13)) }
    var cTo by remember { mutableStateOf(today) }
    var reload by remember { mutableIntStateOf(0) }
    var addType by remember { mutableStateOf<String?>(null) }

    var from = when (range) {
        Range.DAY -> day
        Range.WEEK -> today.minusDays(6)
        Range.MONTH -> today.minusDays(29)
        Range.CUSTOM -> cFrom
    }
    var to = when (range) {
        Range.DAY -> day
        Range.WEEK, Range.MONTH -> today
        Range.CUSTOM -> cTo
    }
    var rangeNote: String? = null
    if (range == Range.CUSTOM) {
        if (to.isBefore(from)) { val t = from; from = to; to = t }
        if (to.isAfter(today)) to = today
        if (java.time.temporal.ChronoUnit.DAYS.between(from, to) > 90) { from = to.minusDays(90); rangeNote = "Custom ranges are limited to 90 days; showing the latest 90." }
    }
    val fFrom = from
    val fTo = to

    var bundle by remember { mutableStateOf<HealthBundle?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(fFrom, fTo, reload, prefs.demoMode, prefs.healthReadingEnabled, tick) {
        loading = true
        bundle = vm.fetchHealth(fFrom, fTo)
        loading = false
    }
    val b = bundle
    val myManual = remember(manual, fFrom, fTo) { manual.filter { inRange(metricTime(it).toLocalDate(), fFrom, fTo) } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("My Health", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Arovia.colors.text, modifier = Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { reload++ ; vm.refreshHealth() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Refresh, "Refresh", tint = Arovia.colors.text)
            }
            Spacer(Modifier.width(12.dp))
        }
        // section tabs
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SECTIONS.forEach { (id, name) ->
                val on = sec == id
                Box(
                    Modifier.clip(RoundedCornerShape(22.dp)).background(if (on) Pal.Ink else Color.White)
                        .clickable { sec = id }.padding(horizontal = 18.dp, vertical = 11.dp)
                        .semantics { contentDescription = "$name${if (on) ", selected" else ""}" },
                ) { Text(name, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Arovia.colors.text, fontWeight = FontWeight.SemiBold) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // range filter
            SegmentedChips(Range.values().map { it.label }, range.label, { l -> range = Range.values().first { it.label == l } })
            when (range) {
                Range.DAY -> Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.Rounded.ChevronLeft, "Previous day", tint = Arovia.colors.text) }
                    Text(if (day == today) "Today" else Fmt.date(day), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, textAlign = TextAlign.Center)
                    IconButton(onClick = { day = day.plusDays(1) }, enabled = day.isBefore(today)) {
                        Icon(Icons.Rounded.ChevronRight, "Next day", tint = if (day.isBefore(today)) Arovia.colors.text else Arovia.colors.textTertiary)
                    }
                }
                Range.CUSTOM -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField("From", cFrom, { cFrom = it ?: cFrom }, Modifier.weight(1f))
                    DateField("To", cTo, { cTo = it ?: cTo }, Modifier.weight(1f))
                }
                else -> Text("${Fmt.shortDate(fFrom)} – ${Fmt.shortDate(fTo)}", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
            }
            rangeNote?.let { InfoBanner(it, tone = Tone.NEUTRAL) }
            if (b?.isSample == true) SampleDataBanner(onTurnOff = { vm.updatePrefs { it.copy(demoMode = false) }; reload++; vm.refreshHealth() })

            when {
                loading && b == null -> LoadingBlock("Loading your data…")
                b == null && sec != "body" -> NotConnected(hs.status, hs.granted.isEmpty(), prefs.healthReadingEnabled, go) {
                    vm.updatePrefs { it.copy(demoMode = true) }; reload++; vm.refreshHealth()
                }
                else -> {
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Pal.Teal)
                    when (sec) {
                        "heart" -> HeartSection(b, fFrom, fTo, myManual, vm, { addType = it })
                        "sleep" -> SleepSection(b, fFrom, fTo, prefs.sleepGoalMin)
                        "activity" -> ActivitySection(b, fFrom, fTo, prefs.stepGoal, prefs.activeKcalGoal)
                        "oxygen" -> OxygenSection(b, fFrom, fTo, myManual, vm, { addType = it })
                        "body" -> BodySection(b, fFrom, fTo, myManual, prefs.imperial, prefs.heightCm, prefs.weightKg, vm, { addType = it })
                        else -> MoreSection(b, fFrom, fTo)
                    }
                    b?.let { bb ->
                        Text(
                            "Source: ${bb.sources.joinToString().ifBlank { if (bb.isSample) "Sample data" else "Health Connect" }}" +
                                (bb.newestReading()?.let { " · newest reading ${Fmt.shortDate(it.toLocalDate())} ${Fmt.time(it)}" } ?: ""),
                            style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary,
                        )
                    }
                    Disclaimer("Readings from watches and phones are estimates for general wellness, not medical measurements. Talk to a clinician about any health concern.")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    addType?.let { t ->
        ManualSheet(initial = t, imperial = prefs.imperial, onDismiss = { addType = null }) { type, v, v2 -> vm.addManual(type, v, v2); addType = null }
    }
}

// ------------------------------------------------------------------------------ shared bits

@Composable
private fun NotConnected(status: HcStatus, noPerm: Boolean, enabled: Boolean, go: (String) -> Unit, onSample: () -> Unit) {
    AroviaCard(Modifier.fillMaxWidth()) {
        EmptyState(
            Icons.Rounded.Watch,
            if (!enabled) "Health data reading is off" else "No health data connected",
            when {
                !enabled -> "You turned off reading health data. You can turn it on in Settings."
                status == HcStatus.UNSUPPORTED -> "This phone doesn't support Health Connect, so watch data can't be shown. Manual entries still work in the Body tab."
                status == HcStatus.NEEDS_INSTALL_OR_UPDATE -> "Install or update Health Connect, then allow Arovia to read your data."
                noPerm -> "Allow Arovia to read your watch data through Health Connect."
                else -> "Nothing was found for this period."
            },
            color = Pal.Heart, actionLabel = if (!enabled) "Open settings" else "Connect devices", onAction = { go(if (!enabled) "settings" else "devices") },
        )
        Spacer(Modifier.height(4.dp))
        SecondaryButton("Preview with sample data", onSample, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null) {
    val tint = Pal.Sky
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tint.copy(alpha = 0.9f), tint.copy(alpha = 0.35f)))).padding(14.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text, fontWeight = FontWeight.Bold, maxLines = 1)
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary, maxLines = 1)
    }
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    AroviaCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun NoData(text: String = "No readings for this period.") {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
}

@Composable
private fun ManualList(items: List<ManualMetric>, vm: AppViewModel, types: Set<String>, imperial: Boolean) {
    val rows = items.filter { it.type in types }
    if (rows.isEmpty()) return
    Panel("Your manual entries") {
        rows.take(12).forEachIndexed { i, m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(manualText(m, imperial), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                    Text(Fmt.shortDate(metricTime(m).toLocalDate()) + " · " + Fmt.time(metricTime(m)), style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                }
                IconButton(onClick = { vm.deleteManual(m.id) }) { Icon(Icons.Rounded.Delete, "Delete entry", tint = Arovia.colors.textSecondary) }
            }
            if (i < rows.take(12).lastIndex) HorizontalDivider(color = Arovia.colors.border)
        }
    }
}

private fun manualText(m: ManualMetric, imperial: Boolean): String = when (m.type) {
    "WEIGHT" -> "Weight: " + Fmt.weight(m.value.toFloat(), imperial)
    "BP" -> "Blood pressure: ${m.value.roundToInt()}/${m.value2?.roundToInt() ?: "—"} mmHg"
    "GLUCOSE" -> "Blood glucose: ${Fmt.dec(m.value, 0)} mg/dL"
    "TEMP" -> "Temperature: ${Fmt.dec(m.value, 1)} °C"
    "SPO2" -> "SpO₂: ${Fmt.dec(m.value, 0)} %"
    "HR" -> "Heart rate: ${Fmt.dec(m.value, 0)} bpm"
    else -> "${m.type}: ${m.value}"
}

@Composable
private fun AddEntryButton(label: String, type: String, onAdd: (String) -> Unit) {
    SecondaryButton(label, { onAdd(type) }, Modifier.fillMaxWidth(), Icons.Rounded.Add)
}

// ------------------------------------------------------------------------------ heart

@Composable
private fun HeartSection(b: HealthBundle?, from: LocalDate, to: LocalDate, manual: List<ManualMetric>, vm: AppViewModel, onAdd: (String) -> Unit) {
    val days = daysIn(from, to)
    if (b != null) {
        val single = from == to
        val hrs = b.hrHourly.filter { inRange(it.time.toLocalDate(), from, to) }
        val daily = b.hrDaily.filter { inRange(it.date, from, to) }
        val latest = b.hrLatest
        val avgs = daily.mapNotNull { it.avg }
        val resting = daily.mapNotNull { it.resting }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Latest", latest?.value?.roundToInt()?.toString()?.plus(" bpm") ?: "—", Modifier.weight(1f), latest?.let { Fmt.shortDate(it.time.toLocalDate()) + " " + Fmt.time(it.time) })
            Stat("Resting", if (resting.isEmpty()) "—" else "${resting.average().roundToInt()} bpm", Modifier.weight(1f), "average")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val mins = daily.mapNotNull { it.min }; val maxs = daily.mapNotNull { it.max }
            Stat("Lowest", mins.minOrNull()?.let { "$it bpm" } ?: "—", Modifier.weight(1f))
            Stat("Average", if (avgs.isEmpty()) "—" else "${avgs.average().roundToInt()} bpm", Modifier.weight(1f))
            Stat("Highest", maxs.maxOrNull()?.let { "$it bpm" } ?: "—", Modifier.weight(1f))
        }
        Panel(if (single) "Heart rate through the day" else "Daily heart rate") {
            if (single) {
                if (hrs.isEmpty()) NoData() else LineChart(
                    hrs.map { ChartPoint(hourFmt.format(it.time), it.value.toFloat(), Fmt.time(it.time) + if (it.source.isNotBlank()) " · ${it.source}" else "") },
                    Pal.Heart, "bpm",
                )
            } else {
                if (daily.none { it.avg != null }) NoData() else LineChart(
                    days.map { d -> val h = daily.firstOrNull { it.date == d }; ChartPoint(dayLabel(d, days.size), h?.avg?.toFloat(), "${Fmt.date(d)}" + (if (h?.min != null && h.max != null) " · range ${h.min}–${h.max}" else "")) },
                    Pal.Heart, "bpm", secondary = days.map { d -> ChartPoint(dayLabel(d, days.size), daily.firstOrNull { it.date == d }?.resting?.toFloat()) },
                    secondaryColor = Pal.Sleep, secondaryName = "Resting",
                )
            }
        }
        Text("Tap or drag on a chart to read exact values.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
    }
    AddEntryButton("Add a heart-rate reading by hand", "HR", onAdd)
    ManualList(manual, vm, setOf("HR"), false)
}

// ------------------------------------------------------------------------------ sleep

@Composable
private fun SleepSection(b: HealthBundle?, from: LocalDate, to: LocalDate, goalMin: Int) {
    if (b == null) return
    val days = daysIn(from, to)
    val nights = b.sleep.filter { inRange(it.date, from, to) }
    if (nights.isEmpty()) {
        Panel("Sleep") { NoData("No sleep recorded for this period. Wear your watch to bed and sync it with Health Connect.") }
        return
    }
    val per = days.map { d -> d to nights.filter { it.date == d }.maxByOrNull { it.asleepMin } }
    val withData = per.mapNotNull { it.second }
    val avg = withData.map { it.asleepMin }.average().roundToInt()
    if (from == to) {
        val n = withData.firstOrNull()
        if (n == null) { Panel("Sleep") { NoData() }; return }
        SleepNightView(n, goalMin)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Average", Fmt.hm(avg), Modifier.weight(1f), "${withData.size} nights")
            Stat("Goal", Fmt.hm(goalMin), Modifier.weight(1f))
        }
        Panel("Hours asleep") {
            BarChart(
                per.map { (d, n) -> BarItem(dayLabel(d, days.size), (n?.asleepMin ?: 0) / 60f, if (n == null) "${Fmt.date(d)} · no data" else "${Fmt.date(d)} · ${Fmt.hm(n.asleepMin)}") },
                Pal.Sleep, "h", goal = goalMin / 60f, valueFormatter = { String.format(Locale.getDefault(), "%.1f", it) },
            )
        }
        val staged = withData.filter { it.hasStages }
        if (staged.isNotEmpty()) {
            Panel("Average stages") {
                val deep = staged.map { it.deepMin }.average().toFloat(); val rem = staged.map { it.remMin }.average().toFloat()
                val light = staged.map { it.lightMin }.average().toFloat(); val awake = staged.map { it.awakeMin }.average().toFloat()
                StackedBar(listOf(Triple("Deep", deep, stageColor(SleepStage.DEEP)), Triple("REM", rem, stageColor(SleepStage.REM)), Triple("Light", light, stageColor(SleepStage.LIGHT)), Triple("Awake", awake, stageColor(SleepStage.AWAKE))))
                Spacer(Modifier.height(10.dp))
                LegendDot(stageColor(SleepStage.DEEP), "Deep", Fmt.hm(deep.roundToInt()))
                LegendDot(stageColor(SleepStage.REM), "REM", Fmt.hm(rem.roundToInt()))
                LegendDot(stageColor(SleepStage.LIGHT), "Light", Fmt.hm(light.roundToInt()))
                LegendDot(stageColor(SleepStage.AWAKE), "Awake", Fmt.hm(awake.roundToInt()))
            }
        }
        Panel("Nights") {
            withData.sortedByDescending { it.date }.forEachIndexed { i, n ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(Fmt.date(n.date), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                    Text(Fmt.hm(n.asleepMin), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
                }
                if (i < withData.lastIndex) HorizontalDivider(color = Arovia.colors.border)
            }
        }
    }
}

@Composable
private fun SleepNightView(n: SleepNight, goalMin: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("Asleep", Fmt.hm(n.asleepMin), Modifier.weight(1f), "Goal ${Fmt.hm(goalMin)}")
        Stat("In bed", "${Fmt.time(n.start)} – ${Fmt.time(n.end)}".replace(":00", ":00"), Modifier.weight(1f))
    }
    if (n.hasStages) {
        Panel("Sleep stages") {
            SleepTimeline(n)
            Spacer(Modifier.height(10.dp))
            StackedBar(listOf(Triple("Deep", n.deepMin.toFloat(), stageColor(SleepStage.DEEP)), Triple("REM", n.remMin.toFloat(), stageColor(SleepStage.REM)), Triple("Light", n.lightMin.toFloat(), stageColor(SleepStage.LIGHT)), Triple("Awake", n.awakeMin.toFloat(), stageColor(SleepStage.AWAKE))))
            Spacer(Modifier.height(10.dp))
            LegendDot(stageColor(SleepStage.DEEP), "Deep", Fmt.hm(n.deepMin))
            LegendDot(stageColor(SleepStage.REM), "REM", Fmt.hm(n.remMin))
            LegendDot(stageColor(SleepStage.LIGHT), "Light", Fmt.hm(n.lightMin))
            LegendDot(stageColor(SleepStage.AWAKE), "Awake", Fmt.hm(n.awakeMin))
        }
    } else {
        Panel("Sleep stages") { NoData("Your device recorded total sleep only, with no stage breakdown.") }
    }
}

// ------------------------------------------------------------------------------ activity

@Composable
private fun ActivitySection(b: HealthBundle?, from: LocalDate, to: LocalDate, stepGoal: Int, kcalGoal: Int) {
    if (b == null) return
    val days = daysIn(from, to)
    val steps = b.steps.filter { inRange(it.date, from, to) }
    val totalSteps = steps.sumOf { it.value ?: 0.0 }
    val have = steps.count { (it.value ?: 0.0) > 0 }
    val dist = b.distanceKm.filter { inRange(it.date, from, to) }.sumOf { it.value ?: 0.0 }
    val kcal = b.activeKcal.filter { inRange(it.date, from, to) }.sumOf { it.value ?: 0.0 }
    val mins = b.activeMin.filter { inRange(it.date, from, to) }.sumOf { it.value ?: 0.0 }
    val single = from == to
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(if (single) "Steps" else "Total steps", Fmt.int(totalSteps.roundToInt()), Modifier.weight(1f), if (!single && have > 0) "avg ${Fmt.int((totalSteps / have).roundToInt())}/day" else "Goal ${Fmt.int(stepGoal)}")
        Stat("Distance", "${Fmt.dec(dist, 1)} km", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("Active calories", "${Fmt.int(kcal.roundToInt())} kcal", Modifier.weight(1f), if (single) "Goal ${Fmt.int(kcalGoal)}" else null)
        Stat("Active minutes", Fmt.int(mins.roundToInt()), Modifier.weight(1f))
    }
    if (!single) {
        Panel("Steps per day") {
            BarChart(
                days.map { d -> val v = steps.firstOrNull { it.date == d }?.value; BarItem(dayLabel(d, days.size), (v ?: 0.0).toFloat(), if (v == null) "${Fmt.date(d)} · no data" else "${Fmt.date(d)} · ${Fmt.int(v.roundToInt())} steps") },
                Pal.Activity, "steps", goal = stepGoal.toFloat(), valueFormatter = { Fmt.int(it.roundToInt()) },
            )
        }
        if (days.size > 7) Panel("Goal calendar") { ActivityCalendar(steps, stepGoal.toDouble(), Pal.Activity) }
    }
    val ws = b.workouts.filter { inRange(it.start.toLocalDate(), from, to) }.sortedByDescending { it.start }
    Panel("Workouts") {
        if (ws.isEmpty()) NoData("No workouts recorded.") else ws.take(15).forEachIndexed { i, w ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(w.type, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                    Text(Fmt.shortDate(w.start.toLocalDate()) + " · " + Fmt.time(w.start) + " · " + w.source, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                }
                Text(Fmt.hm(w.minutes), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
            }
            if (i < ws.take(15).lastIndex) HorizontalDivider(color = Arovia.colors.border)
        }
    }
}

// ------------------------------------------------------------------------------ oxygen

@Composable
private fun OxygenSection(b: HealthBundle?, from: LocalDate, to: LocalDate, manual: List<ManualMetric>, vm: AppViewModel, onAdd: (String) -> Unit) {
    if (b != null) {
        val days = daysIn(from, to)
        val r = b.spo2.filter { inRange(it.time.toLocalDate(), from, to) }.sortedBy { it.time }
        if (r.isEmpty()) Panel("Oxygen saturation (SpO₂)") { NoData("No SpO₂ readings for this period. Many watches measure it only on request or during sleep.") }
        else {
            val vals = r.map { it.value }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Latest", "${r.last().value.roundToInt()}%", Modifier.weight(1f), Fmt.shortDate(r.last().time.toLocalDate()) + " " + Fmt.time(r.last().time))
                Stat("Average", "${vals.average().roundToInt()}%", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Lowest", "${vals.min().roundToInt()}%", Modifier.weight(1f))
                Stat("Highest", "${vals.max().roundToInt()}%", Modifier.weight(1f))
            }
            Panel("SpO₂") {
                if (from == to) LineChart(r.map { ChartPoint(hourFmt.format(it.time), it.value.toFloat(), Fmt.time(it.time)) }, Pal.Oxygen, "%", minY = 85f, maxY = 100f)
                else LineChart(
                    days.map { d -> val v = r.filter { it.time.toLocalDate() == d }.map { it.value }; ChartPoint(dayLabel(d, days.size), if (v.isEmpty()) null else v.average().toFloat(), "${Fmt.date(d)} · average of ${v.size}") },
                    Pal.Oxygen, "%", minY = 85f, maxY = 100f,
                )
            }
            Text("If you feel short of breath, dizzy or unwell, seek medical help regardless of what a watch shows.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
        }
    }
    AddEntryButton("Add an SpO₂ reading by hand", "SPO2", onAdd)
    ManualList(manual, vm, setOf("SPO2"), false)
}

// ------------------------------------------------------------------------------ body

@Composable
private fun BodySection(
    b: HealthBundle?, from: LocalDate, to: LocalDate, manual: List<ManualMetric>, imperial: Boolean,
    profileHeight: Float?, profileWeight: Float?, vm: AppViewModel, onAdd: (String) -> Unit,
) {
    val wManual = manual.filter { it.type == "WEIGHT" }.map { metricTime(it) to it.value }
    val wDevice = b?.weight?.filter { inRange(it.time.toLocalDate(), from, to) }?.map { it.time to it.value }.orEmpty()
    val weights = (wManual + wDevice).sortedBy { it.first }
    val latestKg = weights.lastOrNull()?.second ?: b?.weight?.maxByOrNull { it.time }?.value ?: profileWeight?.toDouble()
    val heightCm = b?.heightCm ?: profileHeight?.toDouble()
    val bmi = Fmt.bmi(latestKg, heightCm)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("Weight", latestKg?.let { Fmt.weight(it.toFloat(), imperial) } ?: "—", Modifier.weight(1f))
        Stat("Height", Fmt.height(heightCm?.toFloat(), imperial), Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("BMI", bmi?.let { Fmt.dec(it, 1) } ?: "—", Modifier.weight(1f), bmi?.let { Fmt.bmiLabel(it) })
        Stat("Body fat", b?.bodyFat?.let { "${Fmt.dec(it.value, 1)}%" } ?: "—", Modifier.weight(1f))
    }
    b?.bodyTemp?.let { Stat("Body temperature", "${Fmt.dec(it.value, 1)} °C", Modifier.fillMaxWidth(), Fmt.shortDate(it.time.toLocalDate())) }
    if (weights.size >= 2) {
        Panel("Weight") {
            LineChart(
                weights.map { (t, kg) -> val v = if (imperial) Fmt.kgToLb(kg.toFloat()) else kg.toFloat(); ChartPoint(Fmt.shortDate(t.toLocalDate()), v, Fmt.date(t.toLocalDate())) },
                Pal.Body, if (imperial) "lb" else "kg", yFormatter = { Fmt.dec(it.toDouble(), 1) },
            )
        }
    }
    Text("BMI is a rough screening number and doesn't account for muscle, age or build.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)

    Panel("Add by hand") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton("Weight", { onAdd("WEIGHT") }, Modifier.weight(1f))
            SecondaryButton("Blood pressure", { onAdd("BP") }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton("Glucose", { onAdd("GLUCOSE") }, Modifier.weight(1f))
            SecondaryButton("Temperature", { onAdd("TEMP") }, Modifier.weight(1f))
        }
    }
    ManualList(manual, vm, setOf("WEIGHT", "BP", "GLUCOSE", "TEMP"), imperial)
}

// ------------------------------------------------------------------------------ more

@Composable
private fun MoreSection(b: HealthBundle?, from: LocalDate, to: LocalDate) {
    if (b == null) return
    val ex = b.extras.filter { inRange(it.time.toLocalDate(), from, to) }
    val hyd = b.hydrationMl.filter { inRange(it.date, from, to) }.sumOf { it.value ?: 0.0 }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("Hydration (device)", "${Fmt.int(hyd.roundToInt())} ml", Modifier.weight(1f))
        Stat("Sources", b.sources.size.toString(), Modifier.weight(1f), b.sources.joinToString().take(28))
    }
    Panel("Other measurements") {
        if (ex.isEmpty()) NoData("No other measurements were shared for this period. Blood pressure, glucose, respiratory rate and VO₂ max appear here when your devices record them.")
        else ex.sortedByDescending { it.time }.forEachIndexed { i, e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(e.label, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                    Text(Fmt.shortDate(e.time.toLocalDate()) + " · " + e.source, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                }
                Text("${e.value} ${e.unit}".trim(), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
            }
            if (i < ex.lastIndex) HorizontalDivider(color = Arovia.colors.border)
        }
    }
}

// ------------------------------------------------------------------------------ manual entry sheet

@Composable
private fun ManualSheet(initial: String, imperial: Boolean, onDismiss: () -> Unit, onSave: (String, Double, Double?) -> Unit) {
    var type by remember { mutableStateOf(initial) }
    var v1 by remember { mutableStateOf("") }
    var v2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val names = listOf("WEIGHT" to "Weight", "BP" to "Blood pressure", "GLUCOSE" to "Blood glucose", "TEMP" to "Temperature", "SPO2" to "SpO₂", "HR" to "Heart rate")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Arovia.colors.bgAlt) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Add a reading", style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEach { (id, n) -> FilterChip(selected = type == id, onClick = { type = id; v1 = ""; v2 = ""; error = null }, label = { Text(n) }) }
            }
            when (type) {
                "BP" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AroviaField(v1, { v1 = it }, "Systolic (upper)", Modifier.weight(1f), KeyboardType.Number, suffix = "mmHg")
                    AroviaField(v2, { v2 = it }, "Diastolic (lower)", Modifier.weight(1f), KeyboardType.Number, suffix = "mmHg")
                }
                else -> AroviaField(
                    v1, { v1 = it }, names.first { it.first == type }.second, keyboard = KeyboardType.Decimal,
                    suffix = when (type) { "WEIGHT" -> if (imperial) "lb" else "kg"; "GLUCOSE" -> "mg/dL"; "TEMP" -> "°C"; "SPO2" -> "%"; else -> "bpm" },
                )
            }
            error?.let { InfoBanner(it, tone = Tone.WARNING) }
            PrimaryButton("Save", {
                val a = Fmt.parseFloat(v1)?.toDouble()
                val c = Fmt.parseFloat(v2)?.toDouble()
                val msg: String? = when {
                    a == null -> "Enter a number."
                    type == "BP" && (c == null || a !in 50.0..260.0 || c !in 30.0..160.0) -> "Check the two blood-pressure numbers."
                    type == "WEIGHT" && a !in (if (imperial) 40.0..800.0 else 20.0..400.0) -> "That weight looks out of range."
                    type == "GLUCOSE" && a !in 20.0..800.0 -> "That glucose value looks out of range."
                    type == "TEMP" && a !in 30.0..45.0 -> "Enter the temperature in °C (30–45)."
                    type == "SPO2" && a !in 50.0..100.0 -> "SpO₂ must be between 50 and 100."
                    type == "HR" && a !in 20.0..260.0 -> "That heart rate looks out of range."
                    else -> null
                }
                if (msg != null || a == null) error = msg else {
                    val stored = if (type == "WEIGHT" && imperial) Fmt.lbToKg(a.toFloat()).toDouble() else a
                    onSave(type, stored, if (type == "BP") c else null)
                }
            }, Modifier.fillMaxWidth())
        }
    }
}
