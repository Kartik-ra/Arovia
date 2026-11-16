@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.arovia.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arovia.app.logic.Tone
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

// ------------------------------------------------------------------------------ surfaces

@Composable
fun AroviaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    container: Color = Arovia.colors.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val border = BorderStroke(1.dp, Arovia.colors.border)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = container, border = border, shadowElevation = 2.dp) {
            Column(Modifier.padding(padding), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = container, border = border, shadowElevation = 2.dp) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 40.dp, contentDescription: String? = null) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = color, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, color = Arovia.colors.accentText) }
    }
}

@Composable
fun StatusPill(tone: Tone, text: String? = null, modifier: Modifier = Modifier) {
    val c = Pal.tone(tone)
    val icon = when (tone) {
        Tone.EXCELLENT, Tone.GOOD -> Icons.Rounded.CheckCircle
        Tone.ATTENTION -> Icons.Rounded.Info
        Tone.WARNING -> Icons.Rounded.Warning
        Tone.CRITICAL -> Icons.Rounded.ErrorOutline
        Tone.NEUTRAL -> Icons.Rounded.Remove
    }
    Row(
        modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(text ?: Pal.toneWord(tone), style = MaterialTheme.typography.labelMedium, color = Arovia.colors.text)
    }
}

@Composable
fun InfoBanner(
    text: String, modifier: Modifier = Modifier, tone: Tone = Tone.ATTENTION, icon: ImageVector = Icons.Rounded.Info,
    actionLabel: String? = null, onAction: (() -> Unit)? = null,
) {
    val c = Pal.tone(tone)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.13f)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = c, modifier = Modifier.size(20.dp).padding(top = 1.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 36.dp)) {
                    Text(actionLabel, color = Arovia.colors.accentText, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SampleDataBanner(modifier: Modifier = Modifier, onTurnOff: (() -> Unit)? = null) {
    InfoBanner(
        "Sample data — these are demo numbers, not your real readings.",
        modifier, Tone.ATTENTION, Icons.Rounded.Info, if (onTurnOff != null) "Turn off sample data" else null, onTurnOff,
    )
}

// ------------------------------------------------------------------------------ states

@Composable
fun EmptyState(
    icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, color: Color = Pal.Teal,
    actionLabel: String? = null, onAction: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBadge(icon, color, 56.dp)
        Spacer(Modifier.size(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, textAlign = TextAlign.Center)
        Spacer(Modifier.size(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.size(14.dp))
            PrimaryButton(actionLabel, onAction, modifier = Modifier)
        }
    }
}

@Composable
fun LoadingBlock(message: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Pal.Teal, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        Spacer(Modifier.size(14.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun ErrorBlock(message: String, modifier: Modifier = Modifier, actionLabel: String? = "Try again", onAction: (() -> Unit)? = null) {
    EmptyState(Icons.Rounded.ErrorOutline, "Something went wrong", message, modifier, Pal.Critical, actionLabel, onAction)
}

// ------------------------------------------------------------------------------ buttons & inputs

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 54.dp), shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Pal.Ink, contentColor = Color.White,
            disabledContainerColor = Arovia.colors.elevated, disabledContentColor = Arovia.colors.textTertiary,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, danger: Boolean = false) {
    val c = if (danger) Pal.Critical else Arovia.colors.text
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 54.dp), shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, if (danger) Pal.Critical.copy(alpha = 0.6f) else Color(0xFFDDE2F0)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c, containerColor = Color.White),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun AroviaField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, suffix: String? = null,
    supporting: String? = null, enabled: Boolean = true, minLines: Int = 1,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, modifier = modifier.fillMaxWidth(),
        singleLine = singleLine, minLines = minLines, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        suffix = suffix?.let { { Text(it, color = Arovia.colors.textSecondary) } },
        supportingText = supporting?.let { { Text(it) } },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pal.Teal, unfocusedBorderColor = Color(0xFFDDE2F0),
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, disabledContainerColor = Arovia.colors.elevated,
        ),
    )
}

@Composable
fun ChipGroup(options: List<String>, selected: Set<String>, onToggle: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { o ->
            FilterChip(
                selected = o in selected, onClick = { onToggle(o) }, label = { Text(o) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.White, selectedContainerColor = Pal.Lavender, selectedLabelColor = Arovia.colors.text,
                ),
            )
        }
    }
}

@Composable
fun SegmentedChips(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Arovia.colors.elevated).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { o ->
            val sel = o == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .background(if (sel) Color.White else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(o) }
                    .heightIn(min = 40.dp)
                    .semantics { contentDescription = if (sel) "$o, selected" else o },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    o, style = MaterialTheme.typography.labelLarge, color = if (sel) Arovia.colors.text else Arovia.colors.textSecondary,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Arovia.colors.text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Pal.Teal, checkedThumbColor = Color.White, uncheckedTrackColor = Color(0xFFE3E7F2), uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White),
        )
    }
}

@Composable
fun TimeField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true }, modifier = modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Arovia.colors.border), colors = ButtonDefaults.outlinedButtonColors(contentColor = Arovia.colors.text),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textSecondary)
            Text(com.arovia.app.util.Fmt.time12(value), style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (open) TimePickerDialog(value, { open = false }) { onChange(it); open = false }
}

@Composable
fun TimePickerDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val t = runCatching { LocalTime.parse(initial) }.getOrDefault(LocalTime.of(8, 0))
    val state = rememberTimePickerState(t.hour, t.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(String.format("%02d:%02d", state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state = state) } },
    )
}

@Composable
fun DateField(
    label: String, value: LocalDate?, onChange: (LocalDate?) -> Unit, modifier: Modifier = Modifier,
    clearable: Boolean = false, emptyText: String = "Not set",
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true }, modifier = modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Arovia.colors.border), colors = ButtonDefaults.outlinedButtonColors(contentColor = Arovia.colors.text),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textSecondary)
            Text(value?.let { com.arovia.app.util.Fmt.date(it) } ?: emptyText, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = {
                Row {
                    if (clearable) TextButton(onClick = { onChange(null); open = false }) { Text("Clear") }
                    TextButton(onClick = { open = false }) { Text("Cancel") }
                }
            },
        ) { DatePicker(state = state) }
    }
}

// ------------------------------------------------------------------------------ progress ring

@Composable
fun ProgressRing(
    progress: Float?, color: Color, modifier: Modifier = Modifier, size: Dp = 84.dp, stroke: Dp = 9.dp,
    content: @Composable () -> Unit = {},
) {
    val track = Arovia.colors.border
    val anim by animateFloatAsState(progress?.coerceIn(0f, 1f) ?: 0f, tween(700), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val inset = s / 2
            val arc = Size(this.size.width - s, this.size.height - s)
            if (progress == null) {
                drawArc(Pal.Neutral.copy(alpha = 0.55f), 0f, 360f, false, Offset(inset, inset), arc,
                    style = Stroke(s * 0.6f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 12f))))
            } else {
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(s, cap = StrokeCap.Round))
                if (anim > 0.001f) drawArc(color, -90f, 360f * anim, false, Offset(inset, inset), arc, style = Stroke(s, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

// ------------------------------------------------------------------------------ scaffolds

@Composable
fun AroviaScreen(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier, containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, color = Arovia.colors.text) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Arovia.colors.text) }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        content = content,
    )
}

@Composable
fun ScrollColumn(padding: PaddingValues, modifier: Modifier = Modifier, spacing: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(spacing), content = content,
    )
}

@Composable
fun Disclaimer(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textTertiary)
}

@Composable
fun KeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.textSecondary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
