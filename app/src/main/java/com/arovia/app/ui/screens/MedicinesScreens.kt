@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.AppViewModel
import com.arovia.app.JobState
import com.arovia.app.ai.ImageTools
import com.arovia.app.data.Medicine
import com.arovia.app.logic.DoseStatus
import com.arovia.app.logic.Schedule
import com.arovia.app.logic.Tone
import com.arovia.app.ui.components.*
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import java.time.LocalDate

private val FOOD_OPTIONS = listOf("Before food", "After food", "With food")

// =============================================================================== list

@Composable
fun MedicinesScreen(vm: AppViewModel, go: (String) -> Unit) {
    val medicines by vm.medicines.collectAsStateWithLifecycle()
    val doses by vm.todayDoses.collectAsStateWithLifecycle()
    val adh by vm.adherence7.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Medicines", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Arovia.colors.text, modifier = Modifier.padding(top = 12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryButton("Scan prescription", { go("med_scan") }, Modifier.weight(1f), Icons.Rounded.DocumentScanner)
            SecondaryButton("Add manually", { go("med_edit/-1") }, Modifier.weight(1f), Icons.Rounded.Add)
        }

        // adherence
        AroviaCard(Modifier.fillMaxWidth()) {
            Text("Last 7 days", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
            com.arovia.app.ui.components.SemiGauge(
                (adh.percent ?: 0) / 100f, androidx.compose.ui.graphics.Color(0xFF8E7CE6), Modifier.padding(horizontal = 28.dp),
                description = "Doses taken ${adh.percent ?: 0} percent",
            ) {
                Text(adh.percent?.let { "$it%" } ?: "—", style = MaterialTheme.typography.displaySmall, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text("on track", style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
            }
            Text(
                if (adh.total == 0) "No doses have come due yet, so there's nothing to measure."
                else "${adh.taken} taken · ${adh.skipped} skipped · ${adh.missed} not marked",
                style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
            )
            TextButton(onClick = { go("med_history") }) {
                Icon(Icons.Rounded.History, null, tint = Arovia.colors.accentText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("View history", color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold)
            }
        }

        SectionTitle("Today")
        if (doses.isEmpty()) {
            AroviaCard(Modifier.fillMaxWidth()) {
                Text(
                    if (medicines.isEmpty()) "Add a medicine and its reminder times will show up here." else "No doses scheduled for today.",
                    style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary,
                )
            }
        } else doses.forEach { d -> DoseCard(d, { vm.markDose(d, "TAKEN") }, { vm.markDose(d, "SKIPPED") }, { vm.undoDose(d) }) }

        SectionTitle("All medicines")
        if (medicines.isEmpty()) {
            AroviaCard(Modifier.fillMaxWidth()) {
                EmptyState(Icons.Rounded.Medication, "No medicines yet", "Scan a prescription or add one by hand.", color = Pal.Meds)
            }
        } else medicines.forEach { m -> MedicineRow(m, onClick = { go("med_edit/${m.id}") }, onToggle = { vm.setMedicineActive(m, it) }) }

        Disclaimer("Arovia helps you remember. It never changes a dose — always follow your doctor's or pharmacist's instructions.")
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MedicineRow(m: Medicine, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    AroviaCard(Modifier.fillMaxWidth(), onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Medication, if (m.active) Pal.Meds else Pal.Neutral, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name + if (m.strength.isNotBlank()) "  ${m.strength}" else "", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                val times = Schedule.timesOf(m).map { Fmt.time12(it) }
                Text(
                    listOf(m.dosage, m.frequency, if (times.isEmpty()) "As needed" else times.joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                )
                if (m.pillsRemaining != null) Text("About ${m.pillsRemaining} doses left", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
                if (!m.active) Text("Paused — no reminders", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
            }
            Switch(checked = m.active, onCheckedChange = onToggle)
        }
    }
}

// =============================================================================== add / edit

@Composable
fun MedEditScreen(vm: AppViewModel, id: Long, back: () -> Unit) {
    val medicines by vm.medicines.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val existing = remember(medicines, id) { medicines.firstOrNull { it.id == id } }
    val isNew = id <= 0L

    if (!isNew && existing == null) {
        AroviaScreen("Medicine", back) { pad -> Box(Modifier.padding(pad)) { LoadingBlock("Loading…") } }
        return
    }

    val today = LocalDate.now().toEpochDay()
    val base = existing ?: Medicine(name = "", startDate = today, times = prefs.reminderMorning)
    var name by remember(base.id) { mutableStateOf(base.name) }
    var strength by remember(base.id) { mutableStateOf(base.strength) }
    var dosage by remember(base.id) { mutableStateOf(base.dosage) }
    var frequency by remember(base.id) { mutableStateOf(base.frequency) }
    var times by remember(base.id) { mutableStateOf(Schedule.timesOf(base).ifEmpty { if (isNew) listOf(prefs.reminderMorning) else emptyList() }) }
    var start by remember(base.id) { mutableStateOf<LocalDate?>(LocalDate.ofEpochDay(base.startDate)) }
    var end by remember(base.id) { mutableStateOf(base.endDate?.let { LocalDate.ofEpochDay(it) }) }
    var food by remember(base.id) { mutableStateOf(base.foodInstruction) }
    var notes by remember(base.id) { mutableStateOf(base.notes) }
    var pills by remember(base.id) { mutableStateOf(base.pillsRemaining?.toString() ?: "") }
    var threshold by remember(base.id) { mutableStateOf(base.refillThreshold?.toString() ?: "") }
    var active by remember(base.id) { mutableStateOf(base.active) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AroviaScreen(if (isNew) "Add medicine" else "Edit medicine", back) { pad ->
        ScrollColumn(pad) {
            InfoBanner("Enter the dose exactly as your doctor prescribed. Arovia never suggests or changes doses.", tone = Tone.NEUTRAL)
            AroviaField(name, { name = it }, "Medicine name *")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AroviaField(strength, { strength = it }, "Strength", Modifier.weight(1f), supporting = "e.g. 500 mg")
                AroviaField(dosage, { dosage = it }, "Dose", Modifier.weight(1f), supporting = "e.g. 1 tablet")
            }
            AroviaField(frequency, { frequency = it }, "How often (as written)", supporting = "e.g. Twice daily")

            Text("Reminder times", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            if (times.isEmpty()) Text("No times set — treated as 'as needed', with no reminders.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
            times.forEachIndexed { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeField("Time ${i + 1}", t, { n -> times = times.toMutableList().also { it[i] = n } }, Modifier.weight(1f))
                    IconButton(onClick = { times = times.toMutableList().also { it.removeAt(i) } }) {
                        Icon(Icons.Rounded.Close, "Remove time ${i + 1}", tint = Arovia.colors.textSecondary)
                    }
                }
            }
            if (times.size < 8) SecondaryButton("Add a time", { times = times + prefs.reminderMorning }, Modifier.fillMaxWidth(), Icons.Rounded.Add)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Start date", start, { start = it ?: start }, Modifier.weight(1f))
                DateField("End date", end, { end = it }, Modifier.weight(1f), clearable = true, emptyText = "No end")
            }

            Text("With food?", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            SegmentedChips(listOf("Not specified") + FOOD_OPTIONS, food.ifBlank { "Not specified" }, { food = if (it == "Not specified") "" else it })

            AroviaField(notes, { notes = it }, "Notes", singleLine = false, minLines = 2)

            Text("Refill reminder (optional)", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AroviaField(pills, { pills = it.filter(Char::isDigit).take(4) }, "Doses left", Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AroviaField(threshold, { threshold = it.filter(Char::isDigit).take(3) }, "Remind me at", Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            }
            ToggleRow("Active", "Turn off to pause reminders without deleting.", active, { active = it })

            error?.let { InfoBanner(it, tone = Tone.WARNING) }
            PrimaryButton("Save", {
                val s = start
                when {
                    name.isBlank() -> error = "Please enter the medicine name."
                    s == null -> error = "Please choose a start date."
                    end != null && end!!.isBefore(s) -> error = "The end date is before the start date."
                    else -> {
                        error = null
                        val med = base.copy(
                            name = name.trim(), strength = strength.trim(), dosage = dosage.trim(), frequency = frequency.trim(),
                            times = times.distinct().sorted().joinToString(","), startDate = s.toEpochDay(), endDate = end?.toEpochDay(),
                            foodInstruction = food, notes = notes.trim(), active = active,
                            pillsRemaining = pills.toIntOrNull(), refillThreshold = threshold.toIntOrNull(),
                        )
                        vm.saveMedicine(med) { back() }
                    }
                }
            }, Modifier.fillMaxWidth())
            if (!isNew && existing != null) {
                SecondaryButton("Delete medicine", { confirmDelete = true }, Modifier.fillMaxWidth(), danger = true)
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${existing.name}?") },
            text = { Text("Its reminders and dose history will be removed from this phone. This can't be undone.") },
            confirmButton = { TextButton(onClick = { vm.deleteMedicine(existing); confirmDelete = false; back() }) { Text("Delete", color = Pal.Critical) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

// =============================================================================== scan

@Composable
fun MedScanScreen(vm: AppViewModel, back: () -> Unit, onDone: () -> Unit) {
    val state by vm.rxScan.collectAsStateWithLifecycle()
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.resetRx() }
    val source = rememberImageSource { uri -> started = true; vm.scanPrescription(uri) }
    LaunchedEffect(state, started) { if (started && state is JobState.Done) onDone() }

    AroviaScreen("Scan prescription", back) { pad ->
        ScrollColumn(pad) {
            when (val s = state) {
                is JobState.Working -> LoadingBlock(s.message)
                else -> {
                    if (s is JobState.Failed) {
                        ErrorBlock(s.message, actionLabel = null)
                    }
                    AroviaCard(Modifier.fillMaxWidth()) {
                        Text("Take a clear, well-lit photo", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Lay the prescription flat, fill the frame and avoid shadows. You'll review everything before anything is saved or any reminder is set.",
                            style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton("Take photo", source.takePhoto, Modifier.fillMaxWidth(), Icons.Rounded.AddAPhoto)
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton("Choose from gallery", source.pickPhoto, Modifier.fillMaxWidth(), Icons.Rounded.Image)
                    }
                    InfoBanner("Text recognition runs on your phone. If an AI key is set, the photo is also sent to your chosen AI provider to read handwriting. Handwriting can be misread, so check each field.", tone = Tone.NEUTRAL)
                    SecondaryButton("Enter manually instead", { back() }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

// =============================================================================== review

private class EditableMed(
    name: String, strength: String, dosage: String, frequency: String, times: List<String>, duration: String,
    food: String, notes: String, val uncertain: Boolean, val reasons: List<String>, val asNeeded: Boolean,
) {
    var name by mutableStateOf(name)
    var strength by mutableStateOf(strength)
    var dosage by mutableStateOf(dosage)
    var frequency by mutableStateOf(frequency)
    var times by mutableStateOf(times)
    var duration by mutableStateOf(duration)
    var food by mutableStateOf(food)
    var notes by mutableStateOf(notes)
    var include by mutableStateOf(true)
}

@Composable
fun MedReviewScreen(vm: AppViewModel, back: () -> Unit, onDone: () -> Unit) {
    val state by vm.rxScan.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val res = (state as? JobState.Done)?.value

    if (res == null) {
        AroviaScreen("Review medicines", back) { pad ->
            Box(Modifier.padding(pad)) {
                EmptyState(Icons.Rounded.DocumentScanner, "Nothing to review", "Scan a prescription first.", color = Pal.Meds, actionLabel = "Go back", onAction = back)
            }
        }
        return
    }

    val items = remember(res) {
        mutableStateListOf<EditableMed>().also { l ->
            res.rx.medicines.forEach {
                l += EditableMed(it.name, it.strength, it.dosage, it.frequency, it.times, it.durationDays?.toString() ?: "", it.food, it.notes, it.uncertain, it.reasons, it.asNeeded)
            }
        }
    }
    val preview = remember(res) { ImageTools.loadFile(res.imagePath) }
    var error by remember { mutableStateOf<String?>(null) }

    AroviaScreen("Review medicines", back) { pad ->
        ScrollColumn(pad) {
            InfoBanner("Check every field against the paper prescription. Nothing is saved and no reminder is set until you confirm.", tone = Tone.ATTENTION, icon = Icons.Rounded.Warning)
            res.rx.notice?.let { InfoBanner(it, tone = Tone.NEUTRAL) }
            if (res.rx.doctor != null || res.rx.date != null) {
                Text(listOfNotNull(res.rx.doctor, res.rx.date?.let { Fmt.date(it) }).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
            }
            preview?.let {
                Image(it.asImageBitmap(), "Prescription photo", Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            }
            if (items.isEmpty()) {
                EmptyState(Icons.Rounded.Medication, "No medicines found", "Try a clearer photo, or add the medicines by hand.", color = Pal.Meds)
                SecondaryButton("Add manually", { vm.resetRx(); back() }, Modifier.fillMaxWidth())
            }
            items.forEachIndexed { idx, m ->
                AroviaCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Medicine ${idx + 1}", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, modifier = Modifier.weight(1f))
                        if (m.uncertain) StatusPill(Tone.ATTENTION, "Please verify")
                        Spacer(Modifier.width(8.dp))
                        Switch(m.include, { m.include = it })
                    }
                    if (m.reasons.isNotEmpty()) Text(m.reasons.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                    if (m.include) {
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AroviaField(m.name, { m.name = it }, "Name *")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AroviaField(m.strength, { m.strength = it }, "Strength", Modifier.weight(1f))
                                AroviaField(m.dosage, { m.dosage = it }, "Dose", Modifier.weight(1f), supporting = if (m.dosage.isBlank()) "Not read — fill in from your prescription" else null)
                            }
                            AroviaField(m.frequency, { m.frequency = it }, "How often")
                            Text(if (m.asNeeded) "As needed (no reminders)" else "Reminder times", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
                            m.times.forEachIndexed { i, t ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TimeField("Time ${i + 1}", t, { n -> m.times = m.times.toMutableList().also { it[i] = n } }, Modifier.weight(1f))
                                    IconButton(onClick = { m.times = m.times.toMutableList().also { it.removeAt(i) } }) { Icon(Icons.Rounded.Close, "Remove time", tint = Arovia.colors.textSecondary) }
                                }
                            }
                            SecondaryButton("Add a time", { m.times = m.times + prefs.reminderMorning }, Modifier.fillMaxWidth(), Icons.Rounded.Add)
                            AroviaField(m.duration, { m.duration = it.filter(Char::isDigit).take(3) }, "Duration (days)", keyboard = androidx.compose.ui.text.input.KeyboardType.Number, supporting = "Leave empty for no end date")
                            SegmentedChips(listOf("Not specified") + FOOD_OPTIONS, m.food.ifBlank { "Not specified" }, { m.food = if (it == "Not specified") "" else it })
                            AroviaField(m.notes, { m.notes = it }, "Notes", singleLine = false)
                        }
                    }
                }
            }
            error?.let { InfoBanner(it, tone = Tone.WARNING) }
            if (items.isNotEmpty()) {
                PrimaryButton("Confirm and set reminders", {
                    val chosen = items.filter { it.include }
                    when {
                        chosen.isEmpty() -> error = "Switch on at least one medicine, or go back."
                        chosen.any { it.name.isBlank() } -> error = "Every medicine needs a name."
                        else -> {
                            error = null
                            val today = LocalDate.now().toEpochDay()
                            val meds = chosen.map {
                                val days = it.duration.toIntOrNull()
                                Medicine(
                                    name = it.name.trim(), strength = it.strength.trim(), dosage = it.dosage.trim(), frequency = it.frequency.trim(),
                                    times = it.times.distinct().sorted().joinToString(","), startDate = today,
                                    endDate = days?.takeIf { d -> d > 0 }?.let { d -> today + d - 1 },
                                    foodInstruction = it.food, notes = it.notes.trim(), imagePath = res.imagePath,
                                )
                            }
                            vm.saveMedicines(meds) { vm.resetRx(); onDone() }
                        }
                    }
                }, Modifier.fillMaxWidth())
            }
            Disclaimer("Arovia reads text from a photo and may make mistakes. It does not check doses or interactions — ask your doctor or pharmacist.")
            Spacer(Modifier.height(16.dp))
        }
    }
}

// =============================================================================== history

@Composable
fun MedHistoryScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val medicines by vm.medicines.collectAsStateWithLifecycle()
    val logs by vm.doseLogs.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf("7 days") }
    val days = if (range == "7 days") 7 else 30
    val today = now.toLocalDate()
    val adh = remember(medicines, logs, now.hour, days) { Schedule.adherence(medicines, logs, today.toEpochDay() - (days - 1), today.toEpochDay(), now) }

    AroviaScreen("Medication history", back) { pad ->
        ScrollColumn(pad) {
            SegmentedChips(listOf("7 days", "30 days"), range, { range = it })
            AroviaCard(Modifier.fillMaxWidth()) {
                Text("Adherence", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                Spacer(Modifier.height(4.dp))
                Text(adh.percent?.let { "$it%" } ?: "No data yet", style = MaterialTheme.typography.headlineMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text("${adh.taken} taken · ${adh.skipped} skipped · ${adh.missed} not marked", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                Text("Adherence = taken ÷ (taken + skipped + not marked). Upcoming doses aren't counted.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
            }
            if (medicines.isEmpty()) {
                EmptyState(Icons.Rounded.History, "No history yet", "Add a medicine and your doses will be recorded here.", color = Pal.Meds)
            }
            for (i in 0 until days) {
                val d = today.minusDays(i.toLong())
                val items = Schedule.dosesFor(medicines, logs, d.toEpochDay(), now)
                if (items.isEmpty()) continue
                Text(if (i == 0) "Today" else Fmt.date(d), style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, modifier = Modifier.padding(top = 6.dp))
                AroviaCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                    items.forEachIndexed { k, it ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(it.medicine.name, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                                Text(Fmt.time12(it.time) + if (it.medicine.dosage.isNotBlank()) " · ${it.medicine.dosage}" else "", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                            }
                            DoseStatusPill(it.status)
                        }
                        if (k < items.lastIndex) HorizontalDivider(color = Arovia.colors.border)
                    }
                }
            }
            SecondaryButton("Create a report", { go("reports") }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
    }
}
