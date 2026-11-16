package com.arovia.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

// ------------------------------------------------------------------------------ backdrop

/** Soft pastel "aurora" that sits behind every screen, fading to white. Drawn once, no animation. */
@Composable
fun PastelBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color.White)
        val w = size.width
        fun blob(c: Color, cx: Float, cy: Float, r: Float, a: Float) {
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = 0f)), Offset(cx, cy), r), r, Offset(cx, cy))
        }
        blob(Pal.Lavender, w * 0.02f, w * 0.05f, w * 0.95f, 1f)
        blob(Pal.Peach, w * 1.0f, w * 0.0f, w * 0.95f, 1f)
        blob(Pal.Sky, w * 0.0f, w * 0.55f, w * 0.75f, 0.9f)
        blob(Pal.Butter, w * 0.62f, w * -0.05f, w * 0.6f, 0.85f)
        blob(Pal.Mint, w * 1.0f, w * 0.62f, w * 0.55f, 0.7f)
    }
}

// ------------------------------------------------------------------------------ semicircle gauge

/** Half-ring gauge with big centred numbers (calorie intake style). */
@Composable
fun SemiGauge(
    progress: Float, color: Color, modifier: Modifier = Modifier, thickness: Dp = 20.dp,
    description: String = "Progress gauge", content: @Composable ColumnScope.() -> Unit,
) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(800), label = "gauge")
    val track = color.copy(alpha = 0.16f)
    Box(modifier.fillMaxWidth().aspectRatio(1.85f).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            val t = thickness.toPx()
            val d = size.width - t
            val tl = Offset(t / 2, t / 2)
            drawArc(track, 180f, 180f, false, tl, Size(d, d), style = Stroke(t, cap = StrokeCap.Round))
            if (anim > 0.002f) {
                drawArc(
                    Brush.horizontalGradient(listOf(color.copy(alpha = 0.65f), color), 0f, size.width),
                    180f, 180f * anim, false, tl, Size(d, d), style = Stroke(t, cap = StrokeCap.Round),
                )
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

// ------------------------------------------------------------------------------ macro rows

/** Icon chip + label + "value / goal" + soft gradient progress pill. */
@Composable
fun MacroRow(icon: ImageVector, color: Color, label: String, value: Float, goal: Float, unit: String = "g", modifier: Modifier = Modifier) {
    val frac by animateFloatAsState((if (goal <= 0f) 0f else value / goal).coerceIn(0f, 1f), tween(700), label = "macro")
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, color, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, modifier = Modifier.weight(1f))
                Text("${value.roundToInt()}", style = MaterialTheme.typography.titleSmall, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text(" / ${goal.roundToInt()} $unit", style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = 0.16f))) {
                if (frac > 0.005f) {
                    Box(
                        Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(5.dp))
                            .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.7f), color))),
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------ week strip

enum class DayMark { DONE, MISSED, NONE, PENDING }

/** Seven tappable day pills with a status mark on top (✓ done · ✕ missed · – nothing scheduled). */
@Composable
fun WeekStrip(
    days: List<LocalDate>, selected: LocalDate, marks: Map<LocalDate, DayMark>, maxDate: LocalDate,
    onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { d ->
            val sel = d == selected
            val future = d.isAfter(maxDate)
            val mark = marks[d] ?: DayMark.NONE
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(if (sel) Pal.Ink else Color.White.copy(alpha = if (future) 0.55f else 0.95f))
                    .border(BorderStroke(1.dp, if (sel) Pal.Ink else Arovia.colors.border), shape)
                    .clickable(enabled = !future) { onSelect(d) }
                    .padding(vertical = 10.dp)
                    .semantics { contentDescription = "${Fmt.date(d)}${if (sel) ", selected" else ""}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (mark) {
                    DayMark.DONE -> Icon(Icons.Rounded.CheckCircle, "All doses done", tint = Pal.Excellent, modifier = Modifier.size(16.dp))
                    DayMark.MISSED -> Icon(Icons.Rounded.Cancel, "Missed a dose", tint = Pal.Critical, modifier = Modifier.size(16.dp))
                    DayMark.PENDING -> Box(Modifier.size(16.dp).padding(4.dp).clip(CircleShape).background(Pal.Attention))
                    DayMark.NONE -> Icon(Icons.Rounded.Remove, null, tint = if (sel) Color.White.copy(alpha = 0.7f) else Arovia.colors.textTertiary, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(Fmt.dow(d).take(3), style = MaterialTheme.typography.labelSmall, color = if (sel) Color.White.copy(alpha = 0.85f) else Arovia.colors.textSecondary)
                Text(
                    "${d.dayOfMonth}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = if (sel) Color.White else if (future) Arovia.colors.textTertiary else Arovia.colors.text,
                )
            }
        }
    }
}

// ------------------------------------------------------------------------------ ruler picker

/** Drag-the-ruler number picker (weight / height), like a physical scale. */
@Composable
fun RulerPicker(
    value: Float, min: Float, max: Float, step: Float, unit: String, onChange: (Float) -> Unit,
    modifier: Modifier = Modifier, majorEvery: Int = 10, decimals: Int = 0, tint: Color = Pal.Mint,
) {
    var raw by remember(min, max, step) { mutableFloatStateOf(value.coerceIn(min, max)) }
    val tm = rememberTextMeasurer()
    val label = TextStyle(fontSize = 13.sp, color = Arovia.colors.textSecondary, fontWeight = FontWeight.Medium)
    val tick = Arovia.colors.textTertiary.copy(alpha = 0.55f)
    val ink = Pal.Ink
    val latest by rememberUpdatedState(onChange)
    val shown = ((raw / step).roundToInt() * step).coerceIn(min, max)

    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tint.copy(alpha = 0.55f)).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (decimals == 0) "${shown.roundToInt()}" else String.format("%.${decimals}f", shown),
                style = MaterialTheme.typography.displayMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(6.dp))
            Text(unit, style = MaterialTheme.typography.titleMedium, color = Arovia.colors.textSecondary, modifier = Modifier.padding(bottom = 8.dp))
        }
        val perTickDp = 11.dp
        Canvas(
            Modifier.fillMaxWidth().height(86.dp)
                .semantics { contentDescription = "Ruler picker, ${shown.roundToInt()} $unit. Drag left or right to change." }
                .pointerInput(min, max, step) {
                    val pxPerTick = perTickDp.toPx()
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        raw = (raw - dx / pxPerTick * step).coerceIn(min, max)
                        latest(((raw / step).roundToInt() * step).coerceIn(min, max))
                    }
                },
        ) {
            val cx = size.width / 2
            val pxPerTick = perTickDp.toPx()
            val half = (size.width / pxPerTick / 2).toInt() + 3
            val centerIdx = floor(raw / step).toInt()
            for (k in (centerIdx - half)..(centerIdx + half)) {
                val v = k * step
                if (v < min - 0.001f || v > max + 0.001f) continue
                val x = cx + (v - raw) / step * pxPerTick
                val major = k % majorEvery == 0
                val h = if (major) 34.dp.toPx() else if (k % (majorEvery / 2).coerceAtLeast(1) == 0) 24.dp.toPx() else 16.dp.toPx()
                drawLine(tick, Offset(x, 30.dp.toPx()), Offset(x, 30.dp.toPx() + h), if (major) 2.5f else 1.6f, cap = StrokeCap.Round)
                if (major) {
                    val r = tm.measure(v.roundToInt().toString(), label)
                    drawText(r, topLeft = Offset(x - r.size.width / 2f, 4.dp.toPx()))
                }
            }
            drawLine(ink, Offset(cx, 22.dp.toPx()), Offset(cx, size.height - 4.dp.toPx()), 6f, cap = StrokeCap.Round)
        }
    }
}

// ------------------------------------------------------------------------------ voice waves

/** Flowing wave lines for the AI voice card (inspired by voice-assistant UIs). Purely decorative. */
@Composable
fun Waveform(modifier: Modifier = Modifier, active: Boolean = true) {
    val t = rememberInfiniteTransition(label = "wave")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(if (active) 2600 else 7000, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val colors = listOf(Pal.Ink, Pal.Cyan.copy(alpha = 0.75f), Pal.Sky, Pal.Lavender, Pal.Cyan.copy(alpha = 0.4f))
    Canvas(modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = "Decorative sound wave" }) {
        val w = size.width; val h = size.height; val mid = h / 2
        colors.forEachIndexed { i, c ->
            val amp = h * (if (i == 0) 0.30f else 0.14f + 0.07f * (i % 3)) * (if (active) 1f else 0.45f)
            val freq = 1.4f + i * 0.45f
            val sh = phase * (if (i % 2 == 0) 1f else -1f) + i * 0.9f
            val path = Path()
            var x = 0f
            var first = true
            while (x <= w) {
                val env = sin((x / w) * PI).toFloat()
                val y = mid + sin((x / w) * 2 * PI.toFloat() * freq + sh) * amp * (0.35f + 0.65f * env)
                if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
                x += 6f
            }
            drawPath(path, c, style = Stroke(if (i == 0) 3.2f else 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ------------------------------------------------------------------------------ small helpers

/** Pastel tile with a big number — used for Home stats. */
@Composable
fun PastelStat(
    title: String, icon: ImageVector, color: Color, value: String, unit: String, subtitle: String,
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, extra: @Composable () -> Unit = {},
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(color.copy(alpha = 0.20f), color.copy(alpha = 0.07f))))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.18f)), shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = Arovia.colors.text, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold, maxLines = 1)
            if (unit.isNotBlank()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.labelMedium, color = Arovia.colors.textSecondary, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
            }
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary, maxLines = 2, textAlign = TextAlign.Start)
        Spacer(Modifier.height(8.dp))
        extra()
    }
}

/** Thin rounded progress pill (for tiles). */
@Composable
fun PillBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700), label = "pill")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(Color.White.copy(alpha = 0.7f))) {
        if (f > 0.005f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(height)).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.7f), color))))
    }
}
