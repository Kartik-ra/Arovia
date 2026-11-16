@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.Assistant
import com.arovia.app.AppViewModel
import com.arovia.app.data.ChatMessage
import com.arovia.app.logic.DoseStatus
import com.arovia.app.logic.Tone
import com.arovia.app.ui.components.*
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import java.time.LocalDate
import kotlin.math.roundToInt

private val SUGGESTIONS = listOf(
    "How did I sleep this week?",
    "Did I take all my medicines today?",
    "Give me a simple healthy dinner idea",
    "How active was I over the last 7 days?",
    "What does a high resting heart rate mean?",
)

private val NAV_LABELS = mapOf(
    "medicines" to "Open Medicines", "medication_history" to "Open medication history", "food" to "Open Food diary",
    "food_scan" to "Scan a meal", "label_scan" to "Scan a food label", "health" to "Open My Health", "health_heart" to "Open heart data",
    "health_sleep" to "Open sleep data", "health_activity" to "Open activity data", "health_oxygen" to "Open oxygen data",
    "health_body" to "Open body data", "reports" to "Open Reports", "settings" to "Open Settings", "devices" to "Open Connected devices", "home" to "Go to Home",
)

@Composable
fun AssistantScreen(vm: AppViewModel, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val chat by vm.chat.collectAsStateWithLifecycle()
    val busy by vm.chatBusy.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var voiceNote by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val speaker = rememberSpeechOut(prefs.language)
    val listen = rememberSpeechInput(prefs.language, onText = { input = it }, onUnavailable = { voiceNote = "Voice input isn't available on this phone. You can type instead." })

    // a prompt handed over from another screen (e.g. "explain my insights")
    LaunchedEffect(vm.pendingChatPrompt) {
        vm.pendingChatPrompt?.let { vm.pendingChatPrompt = null; vm.sendChat(it) }
    }
    // keep the newest message in view
    LaunchedEffect(chat.size, busy) {
        val n = chat.size + if (busy) 1 else 0
        if (n > 0) listState.animateScrollToItem(n - 1)
    }
    // optional spoken replies
    var lastSpoken by remember { mutableStateOf(chat.lastOrNull { it.role == "model" }?.id ?: 0L) }
    LaunchedEffect(chat.lastOrNull()?.id, prefs.voiceReplies) {
        val last = chat.lastOrNull()
        if (prefs.voiceReplies && last != null && last.role == "model" && last.id != lastSpoken) {
            lastSpoken = last.id
            speaker.speak(Assistant.parse(last.text).text)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Arovia AI", style = MaterialTheme.typography.headlineSmall, color = Arovia.colors.text)
                Text("General wellness help — not a doctor", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
            }
            if (chat.isNotEmpty()) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.DeleteSweep, "Clear conversation", tint = Arovia.colors.textSecondary) }
        }

        if (prefs.effectiveKey.isBlank()) {
            InfoBanner(
                "Add a free AI key (Gemini, Groq, OpenRouter…) to chat with Arovia AI.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), Tone.ATTENTION,
                actionLabel = "Add key in Settings", onAction = { go("settings") },
            )
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (chat.isEmpty()) {
                item {
                    AroviaCard(Modifier.fillMaxWidth()) {
                        com.arovia.app.ui.components.Waveform(Modifier.fillMaxWidth().height(70.dp), active = true)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.AutoAwesome, Pal.Ai, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Hi${if (prefs.name.isNotBlank()) ", ${prefs.name.trim().split(" ").first()}" else ""}!", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text)
                                Text("Ask about your sleep, activity, medicines or meals. I use only what you've allowed in Privacy.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                            }
                        }
                    }
                }
                item { Text("Try asking", style = MaterialTheme.typography.labelLarge, color = Arovia.colors.textSecondary, modifier = Modifier.padding(top = 4.dp)) }
                items(SUGGESTIONS) { s ->
                    AroviaCard(Modifier.fillMaxWidth(), onClick = { vm.sendChat(s) }, padding = 12.dp) {
                        Text(s, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                    }
                }
            }
            items(chat, key = { it.id }) { m -> MessageBubble(m, vm, go, onListen = { speaker.speak(it) }, onStop = { speaker.stop() }, onCall = {
                val num = Assistant.emergencyNumber(prefs.country).takeWhile { c -> c.isDigit() }
                if (num.isNotEmpty()) runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) }
            if (busy) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    com.arovia.app.ui.components.Waveform(Modifier.width(56.dp).height(24.dp), active = true)
                    Spacer(Modifier.width(10.dp))
                    Text("Thinking…", style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary)
                }
            }
            item { Disclaimer("Arovia AI can make mistakes and doesn't diagnose or prescribe. For urgent symptoms call your local emergency number.") }
        }

        voiceNote?.let { Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = Pal.Warning) }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(32.dp)).background(androidx.compose.ui.graphics.Color.White).padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { voiceNote = null; listen() }) { Icon(Icons.Rounded.Mic, "Speak your question", tint = Arovia.colors.accentText) }
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("Ask Arovia AI…") },
                maxLines = 4, shape = RoundedCornerShape(24.dp),
            )
            Spacer(Modifier.width(6.dp))
            FilledIconButton(
                onClick = { val t = input; input = ""; vm.sendChat(t) }, enabled = input.isNotBlank() && !busy,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Pal.Ink, contentColor = androidx.compose.ui.graphics.Color.White),
            ) { Icon(Icons.Rounded.Send, "Send") }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false }, title = { Text("Clear conversation?") },
            text = { Text("This removes the chat history stored on this phone.") },
            confirmButton = { TextButton(onClick = { vm.clearChat(); confirmClear = false }) { Text("Clear", color = Pal.Critical) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MessageBubble(m: ChatMessage, vm: AppViewModel, go: (String) -> Unit, onListen: (String) -> Unit, onStop: () -> Unit, onCall: () -> Unit) {
    when (m.role) {
        "user" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)).background(Pal.Ink).padding(12.dp)) {
                Text(m.text, style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color.White)
            }
        }
        "emergency" -> AroviaCard(Modifier.fillMaxWidth(), container = Pal.Critical.copy(alpha = 0.14f)) {
            Text("Get help now", style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(m.text, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Open the phone dialer", onCall, Modifier.fillMaxWidth(), Icons.Rounded.Phone)
        }
        "error" -> AroviaCard(Modifier.fillMaxWidth(), container = Pal.Warning.copy(alpha = 0.12f), padding = 12.dp) {
            Text(m.text, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
            Row {
                TextButton(onClick = { vm.retryLastQuestion() }) {
                    Icon(Icons.Rounded.Refresh, null, tint = Arovia.colors.accentText, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text("Try again", color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold)
                }
                if (m.text.contains("Settings")) TextButton(onClick = { go("settings") }) { Text("Open Settings", color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold) }
            }
        }
        else -> {
            val p = remember(m.id) { Assistant.parse(m.text) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)).background(Arovia.colors.card).padding(12.dp)) {
                    Text(p.text, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
                }
                if (p.cards.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.cards.forEach { LiveCard(it, vm) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    p.nav?.let { n -> NAV_LABELS[n]?.let { label -> SecondaryButton(label, { go(n) }) } }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { onListen(p.text) }) { Icon(Icons.Rounded.VolumeUp, "Read aloud", tint = Arovia.colors.textSecondary) }
                }
            }
        }
    }
}

/** A tiny read-only card built from the user's own data (never from the model's text). */
@Composable
private fun LiveCard(key: String, vm: AppViewModel) {
    val hs by vm.health.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val doses by vm.todayDoses.collectAsStateWithLifecycle()
    val foods by vm.foods.collectAsStateWithLifecycle()
    val water by vm.waterTodayMl.collectAsStateWithLifecycle()
    val b = hs.bundle
    val today = LocalDate.now()
    val (title, value, color) = when (key) {
        "heart" -> Triple("Heart rate", b?.hrLatest?.value?.roundToInt()?.let { "$it bpm" } ?: "No data", Pal.Heart)
        "steps" -> Triple("Steps today", b?.stepsOn(today)?.let { Fmt.int(it.roundToInt()) } ?: "No data", Pal.Activity)
        "sleep" -> Triple("Last night", b?.sleepFor(today)?.let { Fmt.hm(it.asleepMin) } ?: "No data", Pal.Sleep)
        "spo2" -> Triple("SpO₂", b?.spo2?.maxByOrNull { it.time }?.value?.roundToInt()?.let { "$it%" } ?: "No data", Pal.Oxygen)
        "meds" -> Triple("Medicines today", if (doses.isEmpty()) "None due" else "${doses.count { it.status == DoseStatus.TAKEN }} of ${doses.size} taken", Pal.Meds)
        "nutrition" -> Triple("Calories today", foods.filter { it.epochDay == today.toEpochDay() }.sumOf { it.kcal.toDouble() }.roundToInt().let { "$it of ${Fmt.int(prefs.calorieGoal)} kcal" }, Pal.Nutrition)
        "water" -> Triple("Water today", "${Fmt.int(water)} of ${Fmt.int(prefs.waterGoalMl)} ml", Pal.Water)
        else -> return
    }
    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
    }
}
