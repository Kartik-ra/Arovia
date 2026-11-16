@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.AppViewModel
import com.arovia.app.BuildConfig
import com.arovia.app.ai.Provider
import com.arovia.app.health.HcStatus
import com.arovia.app.health.HealthBundle
import com.arovia.app.logic.PdfExporter
import com.arovia.app.logic.ReportBuilder
import com.arovia.app.logic.ReportPeriod
import com.arovia.app.logic.ReportSection
import com.arovia.app.logic.Tone
import com.arovia.app.reminders.Notifications
import com.arovia.app.reminders.ReminderScheduler
import com.arovia.app.ui.components.*
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

// =============================================================================== reports

@Composable
fun ReportsScreen(vm: AppViewModel, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val meds by vm.medicines.collectAsStateWithLifecycle()
    val logs by vm.doseLogs.collectAsStateWithLifecycle()
    val foods by vm.foods.collectAsStateWithLifecycle()
    val water by vm.water.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()

    var period by remember { mutableStateOf(ReportPeriod.WEEKLY) }
    var include by remember { mutableStateOf(ReportBuilder.SECTION_IDS.map { it.first }.toSet()) }
    var bundle by remember { mutableStateOf<HealthBundle?>(null) }
    var loading by remember { mutableStateOf(true) }
    var pdf by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmShare by remember { mutableStateOf(false) }

    val to = now.toLocalDate()
    val from = to.minusDays((period.days - 1).toLong())

    LaunchedEffect(period, prefs.demoMode) {
        loading = true; pdf = null
        bundle = vm.fetchHealth(from, to)
        loading = false
    }
    val sections: List<ReportSection> = remember(period, include, bundle, meds, logs, foods, water, prefs, now.hour) {
        ReportBuilder.build(from, to, prefs, bundle, meds, logs, foods, water, now, include)
    }

    AroviaScreen("Reports", back) { pad ->
        ScrollColumn(pad) {
            Column(
                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Pal.Lavender, Pal.Sky, Pal.Mint))).padding(20.dp),
            ) {
                Text("Your health summary", style = MaterialTheme.typography.titleLarge, color = Pal.Ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("A clean PDF of medicines, activity, sleep and meals that you can show your doctor. Nothing is shared until you confirm.", style = MaterialTheme.typography.bodyMedium, color = Pal.Ink.copy(alpha = 0.75f))
            }
            Text("Period", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            SegmentedChips(ReportPeriod.values().map { it.label }, period.label, { l -> period = ReportPeriod.values().first { it.label == l } })
            Text("${Fmt.date(from)} – ${Fmt.date(to)}", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)

            Text("Include", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
            ChipGroup(
                ReportBuilder.SECTION_IDS.map { it.second }, ReportBuilder.SECTION_IDS.filter { it.first in include }.map { it.second }.toSet(),
                { name ->
                    val id = ReportBuilder.SECTION_IDS.first { it.second == name }.first
                    include = if (id in include) include - id else include + id
                    pdf = null
                },
            )
            if (bundle?.isSample == true) SampleDataBanner()
            if (loading) LoadingBlock("Preparing report…")

            sections.forEach { s ->
                AroviaCard(Modifier.fillMaxWidth()) {
                    Text(s.title, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                    Spacer(Modifier.height(6.dp))
                    s.rows.forEachIndexed { i, (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
                            Text(v, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
                        }
                        if (i < s.rows.lastIndex) HorizontalDivider(color = Arovia.colors.border)
                    }
                    s.note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            if (sections.isEmpty()) Text("Choose at least one section.", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)

            error?.let { InfoBanner(it, tone = Tone.WARNING) }
            PrimaryButton(if (pdf == null) "Create PDF" else "PDF ready — create again", {
                scope.launch {
                    error = try {
                        pdf = PdfExporter.write(ctx, "Arovia health summary", "${prefs.name.ifBlank { "Report" }} · ${Fmt.date(from)} – ${Fmt.date(to)}", sections)
                        null
                    } catch (e: Exception) { "Couldn't create the PDF: ${e.message ?: "unknown error"}" }
                }
            }, Modifier.fillMaxWidth(), Icons.Rounded.Download, enabled = sections.isNotEmpty() && !loading)
            if (pdf != null) SecondaryButton("Share…", { confirmShare = true }, Modifier.fillMaxWidth(), Icons.Rounded.Share)
            Disclaimer("Reports summarise what is stored in Arovia and on connected devices. They are not medical records and aren't a diagnosis.")
        }
    }

    if (confirmShare && pdf != null) {
        AlertDialog(
            onDismissRequest = { confirmShare = false },
            title = { Text("Share this report?") },
            text = { Text("The PDF contains personal health information. Only send it to people you trust. Arovia doesn't upload it anywhere — you choose the app next.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmShare = false
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", pdf!!)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { ctx.startActivity(Intent.createChooser(send, "Share report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Choose app") }
            },
            dismissButton = { TextButton(onClick = { confirmShare = false }) { Text("Cancel") } },
        )
    }
}

// =============================================================================== devices

@Composable
fun DevicesScreen(vm: AppViewModel, back: () -> Unit) {
    val ctx = LocalContext.current
    val hs by vm.health.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val tick = rememberResumeTick()
    LaunchedEffect(tick) { vm.refreshHealth() }
    val request = rememberHealthPermissionRequest { vm.refreshHealth() }
    val b = hs.bundle

    AroviaScreen("Connected devices", back, actions = {
        IconButton(onClick = { vm.refreshHealth() }) { Icon(Icons.Rounded.Refresh, "Refresh", tint = Arovia.colors.text) }
    }) { pad ->
        ScrollColumn(pad) {
            AroviaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Watch, Pal.Heart, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Health Connect", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                        Text(
                            when {
                                prefs.demoMode -> "Showing sample data"
                                !prefs.healthReadingEnabled -> "Reading is turned off"
                                hs.status == HcStatus.UNSUPPORTED -> "Not available on this phone"
                                hs.status == HcStatus.NEEDS_INSTALL_OR_UPDATE -> "Needs to be installed or updated"
                                hs.granted.isEmpty() -> "Installed — permission needed"
                                else -> "Connected · ${hs.granted.size} data types allowed"
                            }, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                when {
                    hs.status == HcStatus.NEEDS_INSTALL_OR_UPDATE -> PrimaryButton("Install / update Health Connect", { openHealthConnectStore(ctx) }, Modifier.fillMaxWidth())
                    hs.status == HcStatus.UNSUPPORTED -> Text("Health Connect needs Android 9 or newer with the Health Connect app. Medicines, food and the assistant still work without it.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                    else -> {
                        PrimaryButton(if (hs.granted.isEmpty()) "Allow access" else "Review permissions", { if (hs.granted.isEmpty()) request() else openHealthConnectSettings(ctx) }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("Open Health Connect", { openHealthConnectSettings(ctx) }, Modifier.fillMaxWidth())
                    }
                }
                hs.error?.let { Spacer(Modifier.height(8.dp)); InfoBanner(it, tone = Tone.WARNING) }
            }

            AroviaCard(Modifier.fillMaxWidth()) {
                Text("Data sources", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                Spacer(Modifier.height(6.dp))
                val sources = b?.sources.orEmpty()
                if (sources.isEmpty()) Text("No sources yet. Install your watch's app (Fitbit, Samsung Health, Mi Fitness, Garmin Connect, Google Fit…) and turn on its Health Connect sync.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                sources.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text, modifier = Modifier.padding(vertical = 2.dp)) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Last refreshed: ${Fmt.relative(hs.lastRefresh)}" + (b?.newestReading()?.let { " · newest reading ${Fmt.shortDate(it.toLocalDate())} ${Fmt.time(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary,
                )
            }

            if (hs.granted.isNotEmpty()) AroviaCard(Modifier.fillMaxWidth()) {
                Text("Allowed data types", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hs.granted.sortedBy { it.label }.forEach { StatusPill(Tone.NEUTRAL, it.label) }
                }
                Text("Arovia only reads these. It never writes to Health Connect.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary, modifier = Modifier.padding(top = 8.dp))
            }

            ToggleRow("Read health data", "Turn off to stop Arovia reading Health Connect without removing permissions.", prefs.healthReadingEnabled, { v -> vm.updatePrefs { it.copy(healthReadingEnabled = v) }; vm.refreshHealth() })
            ToggleRow("Use sample data", "Shows demo numbers so you can preview the app. Always labelled as sample.", prefs.demoMode, { v -> vm.updatePrefs { it.copy(demoMode = v) }; vm.refreshHealth() })
            Disclaimer("Sync delays are normal: data appears once your watch has synced to its own app and that app has shared it with Health Connect.")
        }
    }
}

// =============================================================================== settings

private val MODELS = listOf("auto", "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash", "gemini-flash-latest")

@Composable
fun SettingsScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val tick = rememberResumeTick()
    var permTick by remember { mutableIntStateOf(0) }
    val notifOk = remember(tick, permTick) { Notifications.canPost(ctx) }
    val exactOk = remember(tick, permTick) { ReminderScheduler.canScheduleExact(ctx) }
    val askNotif = rememberNotificationPermissionRequest { permTick++ }

    var customUrl by remember { mutableStateOf(prefs.customBaseUrl) }
    var customModel by remember { mutableStateOf(prefs.customModel) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    fun resched(block: (com.arovia.app.data.UserPrefs) -> com.arovia.app.data.UserPrefs) { vm.updatePrefs(block); vm.rescheduleReminders() }

    AroviaScreen("Settings", back) { pad ->
        ScrollColumn(pad) {
            // appearance
            SectionTitle("Appearance")
            Text("Text size", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
            SegmentedChips(listOf("Normal", "Large", "Extra large"), prefs.textSize, { v -> vm.updatePrefs { it.copy(textSize = v) } })
            ToggleRow("Easy mode", "Bigger buttons and fewer cards on Home. Good if you want things simple.", prefs.simpleMode, { v -> vm.updatePrefs { it.copy(simpleMode = v) } })
            ToggleRow("Gentle vibration", "A small buzz when you mark a dose or add water.", prefs.haptics, { v -> vm.updatePrefs { it.copy(haptics = v) } })

            // AI
            SectionTitle("Arovia AI")
            AroviaCard(Modifier.fillMaxWidth()) {
                val prov = Provider.byId(prefs.aiProvider)
                var key by remember(prov.id) { mutableStateOf(prefs.keyFor(prov.id)) }
                Text("Provider", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                Spacer(Modifier.height(6.dp))
                SegmentedChips(Provider.values().map { it.label.substringBefore(" (") }, prov.label.substringBefore(" ("), { picked ->
                    Provider.values().firstOrNull { it.label.substringBefore(" (") == picked }?.let { np ->
                        testResult = null
                        vm.updatePrefs { it.copy(aiProvider = np.id, geminiModel = "auto") }
                    }
                })
                Spacer(Modifier.height(6.dp))
                Text(
                    "${prov.note} Get a key at ${prov.keyUrl}. Keys are stored only on this phone and sent only to ${prov.label.substringBefore(" (")} when you use AI features. Add a key for as many providers as you like and switch any time.",
                    style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                if (prov == Provider.CUSTOM) {
                    OutlinedTextField(
                        value = customUrl, onValueChange = { customUrl = it; testResult = null; vm.updatePrefs { p -> p.copy(customBaseUrl = it.trim()) } },
                        label = { Text("Base URL (e.g. https://api.example.com/v1)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customModel, onValueChange = { customModel = it; testResult = null; vm.updatePrefs { p -> p.copy(customModel = it.trim()) } },
                        label = { Text("Model name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = key, onValueChange = { v -> key = v; testResult = null; vm.updatePrefs { p -> p.copy(apiKeys = p.apiKeys + (prov.id to v.trim()), geminiKey = if (prov.id == "gemini") v.trim() else p.geminiKey) } },
                    label = { Text("${prov.label.substringBefore(" (")} API key") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") } },
                )
                if (prov != Provider.CUSTOM) {
                    Spacer(Modifier.height(10.dp))
                    Text("Model — \"auto\" picks a free model your key can use", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
                    val opts = listOf("auto") + (if (prov == Provider.GEMINI) listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash") else prov.fallbackModels.take(2))
                    SegmentedChips(opts, prefs.geminiModel, { m -> testResult = null; vm.updatePrefs { it.copy(geminiModel = m) } })
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton(if (testing) "Testing…" else "Test connection", {
                    testing = true; testResult = null
                    scope.launch { testResult = vm.testAi(); testing = false }
                }, Modifier.fillMaxWidth(), enabled = !testing)
                testResult?.let { Spacer(Modifier.height(8.dp)); InfoBanner(it, tone = if (it.startsWith("Connected")) Tone.EXCELLENT else Tone.WARNING) }
            }
            ToggleRow("Speak replies aloud", "Arovia AI reads its answers out loud.", prefs.voiceReplies, { v -> vm.updatePrefs { it.copy(voiceReplies = v) } })
            Text("Assistant language", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
            LanguagePicker(prefs.language) { l -> vm.updatePrefs { it.copy(language = l) } }

            // notifications
            SectionTitle("Notifications & reminders")
            AroviaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Notifications", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                        Text(if (notifOk) "Allowed" else "Off — medicine reminders can't alert you", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                    }
                    if (!notifOk) PrimaryButton("Allow", { askNotif() }) else SecondaryButton("Manage", { openAppNotificationSettings(ctx) })
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Arovia.colors.border)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Exact alarms", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text)
                        Text(if (exactOk) "Allowed — reminders arrive on time" else "Not allowed — reminders may be a few minutes late", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                    }
                    if (!exactOk) SecondaryButton("Allow", { openExactAlarmSettings(ctx) })
                }
            }
            ToggleRow("Show medicine names on lock screen", "Off by default so others can't see what you take. Reminders then say \"Medicine reminder\".", prefs.showMedNamesInNotifications, { v -> vm.updatePrefs { it.copy(showMedNamesInNotifications = v) } })
            ToggleRow("Quiet hours", "Pauses wellness reminders (not medicines).", prefs.quietEnabled, { v -> vm.updatePrefs { it.copy(quietEnabled = v) } })
            if (prefs.quietEnabled) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeField("From", prefs.quietStart, { t -> vm.updatePrefs { it.copy(quietStart = t) } }, Modifier.weight(1f))
                TimeField("Until", prefs.quietEnd, { t -> vm.updatePrefs { it.copy(quietEnd = t) } }, Modifier.weight(1f))
            }
            ToggleRow("Hydration reminders", "A few nudges to drink water during the day.", prefs.hydrationReminders, { v -> resched { it.copy(hydrationReminders = v) } })
            ToggleRow("Activity reminder", "An evening nudge if you haven't moved much.", prefs.activityReminder, { v -> resched { it.copy(activityReminder = v) } })
            ToggleRow("Bedtime reminder", "A reminder to wind down.", prefs.sleepReminder, { v -> resched { it.copy(sleepReminder = v) } })
            if (prefs.sleepReminder) TimeField("Bedtime", prefs.bedtime, { t -> resched { it.copy(bedtime = t) } })
            Text("Default medicine times", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeField("Morning", prefs.reminderMorning, { t -> vm.updatePrefs { it.copy(reminderMorning = t) } }, Modifier.weight(1f))
                TimeField("Afternoon", prefs.reminderAfternoon, { t -> vm.updatePrefs { it.copy(reminderAfternoon = t) } }, Modifier.weight(1f))
                TimeField("Night", prefs.reminderNight, { t -> vm.updatePrefs { it.copy(reminderNight = t) } }, Modifier.weight(1f))
            }
            Text("These are used when a prescription says \"morning / afternoon / night\". Existing medicines keep their own times.", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)

            // caregiver
            SectionTitle("Caregiver (optional)")
            AroviaField(prefs.caregiverName, { v -> vm.updatePrefs { it.copy(caregiverName = v) } }, "Caregiver name")
            AroviaField(prefs.caregiverPhone, { v -> vm.updatePrefs { it.copy(caregiverPhone = v) } }, "Caregiver phone", keyboard = KeyboardType.Phone)
            ToggleRow("I allow Arovia to offer messaging my caregiver", "Nothing is sent automatically. You always confirm each message yourself.", prefs.caregiverConsent, { v -> vm.updatePrefs { it.copy(caregiverConsent = v) } })

            // links
            SectionTitle("More")
            SecondaryButton("Profile & goals", { go("profile") }, Modifier.fillMaxWidth())
            SecondaryButton("Connected devices", { go("devices") }, Modifier.fillMaxWidth())
            SecondaryButton("Privacy & data", { go("privacy") }, Modifier.fillMaxWidth())
            Text("Arovia ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LanguagePicker(current: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) { Text(current, color = Arovia.colors.text) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            LANGUAGES.forEach { l -> DropdownMenuItem(text = { Text(l) }, onClick = { onPick(l); open = false }) }
        }
    }
}

// =============================================================================== privacy

@Composable
fun PrivacyScreen(vm: AppViewModel, back: () -> Unit) {
    val ctx = LocalContext.current
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    var confirmChat by remember { mutableStateOf(false) }

    AroviaScreen("Privacy & data", back) { pad ->
        ScrollColumn(pad) {
            AroviaCard(Modifier.fillMaxWidth()) {
                Text("Your data stays on this phone", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Arovia has no account and no server. Medicines, meals, readings, chats and prescription photos are stored only on this device. " +
                        "The only thing that leaves it is what you send to Google Gemini when you use an AI feature (chat, food photos, prescription or label reading), using your own API key.",
                    style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary,
                )
            }

            SectionTitle("What the AI assistant may see")
            ToggleRow("Profile", "Name, age, goals, diet, allergies.", prefs.aiShareProfile, { v -> vm.updatePrefs { it.copy(aiShareProfile = v) } })
            ToggleRow("Medicines", "Your medicine list and whether doses were taken.", prefs.aiShareMeds, { v -> vm.updatePrefs { it.copy(aiShareMeds = v) } })
            ToggleRow("Food & water", "Meals logged and water intake.", prefs.aiShareFood, { v -> vm.updatePrefs { it.copy(aiShareFood = v) } })
            ToggleRow("Health readings", "Heart rate, sleep, steps, SpO₂ and body data.", prefs.aiShareHealth, { v -> vm.updatePrefs { it.copy(aiShareHealth = v) } })
            ToggleRow("Earlier chat messages", "Lets the assistant remember the recent conversation.", prefs.aiUseHistory, { v -> vm.updatePrefs { it.copy(aiUseHistory = v) } })

            SectionTitle("Health Connect")
            ToggleRow("Read health data", "Turn off to stop reading from Health Connect.", prefs.healthReadingEnabled, { v -> vm.updatePrefs { it.copy(healthReadingEnabled = v) }; vm.refreshHealth() })
            SecondaryButton("Manage Health Connect permissions", { openHealthConnectSettings(ctx) }, Modifier.fillMaxWidth())
            SecondaryButton("Phone app settings", { openAppSettings(ctx) }, Modifier.fillMaxWidth())

            SectionTitle("Your data")
            SecondaryButton("Delete chat history", { confirmChat = true }, Modifier.fillMaxWidth())
            SecondaryButton("Delete all my data", { confirm = true }, Modifier.fillMaxWidth(), danger = true)
            Disclaimer("Deleting removes medicines, reminders, meals, readings entered by hand, chats, saved photos and your settings from this phone. Data held by Health Connect or Google isn't affected.")
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false }, title = { Text("Delete all data?") },
            text = { Text("Everything Arovia stores on this phone will be removed and you'll return to the welcome screen. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.deleteAllData { } }) { Text("Delete everything", color = Pal.Critical) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
    if (confirmChat) {
        AlertDialog(
            onDismissRequest = { confirmChat = false }, title = { Text("Delete chat history?") },
            text = { Text("The conversation with Arovia AI will be removed from this phone.") },
            confirmButton = { TextButton(onClick = { vm.clearChat(); confirmChat = false }) { Text("Delete", color = Pal.Critical) } },
            dismissButton = { TextButton(onClick = { confirmChat = false }) { Text("Cancel") } },
        )
    }
}
