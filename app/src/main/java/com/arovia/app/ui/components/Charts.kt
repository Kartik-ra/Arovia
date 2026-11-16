package com.arovia.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arovia.app.health.DayValue
import com.arovia.app.health.SleepNight
import com.arovia.app.health.SleepStage
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import com.arovia.app.util.Fmt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ChartPoint(val label: String, val value: Float?, val detail: String = "")
data class BarItem(val label: String, val value: Float, val detail: String = "")

private fun niceRange(lo: Float, hi: Float): Pair<Float, Float> {
    var a = lo; var b = hi
    if (abs(b - a) < 0.0001f) { a -= 1f; b += 1f }
    val pad = (b - a) * 0.12f
    return (a - pad) to (b + pad)
}

/** Interactive line chart: tap or drag to read the exact value and time of any point. */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    color: Color,
    unit: String,
    modifier: Modifier = Modifier,
    yFormatter: (Float) -> String = { it.roundToInt().toString() },
    minY: Float? = null,
    maxY: Float? = null,
    goal: Float? = null,
    secondary: List<ChartPoint>? = null,
    secondaryColor: Color = Pal.Neutral,
    secondaryName: String = "",
    height: Int = 190,
) {
    val tm = rememberTextMeasurer()
    val axis = TextStyle(fontSize = 10.sp, color = Arovia.colors.textTertiary)
    val grid = Arovia.colors.border
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val n = points.size
    val allVals = points.mapNotNull { it.value } + (secondary?.mapNotNull { it.value } ?: emptyList()) + listOfNotNull(goal)
    val desc = if (allVals.isEmpty()) "Chart with no data" else "Line chart of $n points from ${yFormatter(allVals.min())} to ${yFormatter(allVals.max())} $unit"

    Column(modifier.fillMaxWidth()) {
        val sel = selected?.let { points.getOrNull(it) }
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sel?.value != null) {
                Text(yFormatter(sel.value), style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text(" $unit", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                Spacer(Modifier.width(10.dp))
                Text(sel.label + if (sel.detail.isNotBlank()) " · ${sel.detail}" else "", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
            } else {
                Text("Tap or drag on the chart to see exact values", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textTertiary)
            }
        }
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).semantics { contentDescription = desc }
                .pointerInput(n) {
                    detectTapGestures { off ->
                        if (n > 0) {
                            val left = 40.dp.toPx(); val w = size.width - left - 8.dp.toPx()
                            val i = if (n == 1) 0 else (((off.x - left) / w) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                            selected = i
                        }
                    }
                }
                .pointerInput(n) {
                    detectHorizontalDragGestures { change, _ ->
                        if (n > 0) {
                            val left = 40.dp.toPx(); val w = size.width - left - 8.dp.toPx()
                            selected = if (n == 1) 0 else (((change.position.x - left) / w) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                        }
                    }
                }
        ) {
            val left = 40.dp.toPx(); val right = 8.dp.toPx(); val top = 8.dp.toPx(); val bottom = 20.dp.toPx()
            val w = size.width - left - right; val h = size.height - top - bottom
            if (allVals.isEmpty()) return@Canvas
            val lo0 = minY ?: allVals.min(); val hi0 = maxY ?: allVals.max()
            val (lo, hi) = if (minY != null && maxY != null) minY to maxY else niceRange(lo0, hi0)
            fun yOf(v: Float) = top + h - (v - lo) / (hi - lo) * h
            fun xOf(i: Int) = if (n <= 1) left + w / 2 else left + w * i / (n - 1)

            // grid + y labels
            for (k in 0..3) {
                val v = lo + (hi - lo) * k / 3f
                val y = yOf(v)
                drawLine(grid, Offset(left, y), Offset(size.width - right, y), 1f)
                val r = tm.measure(yFormatter(v), axis)
                drawText(r, topLeft = Offset(left - 6.dp.toPx() - r.size.width, y - r.size.height / 2f))
            }
            // x labels (at most 6)
            if (n > 0) {
                val step = max(1, (n - 1) / 5 + if ((n - 1) % 5 == 0) 0 else 1)
                var i = 0
                while (i < n) {
                    val r = tm.measure(points[i].label, axis)
                    val x = (xOf(i) - r.size.width / 2f).coerceIn(left - 8.dp.toPx(), size.width - r.size.width.toFloat())
                    drawText(r, topLeft = Offset(x, size.height - bottom + 4.dp.toPx()))
                    i += step
                }
            }
            // goal line
            goal?.let { g ->
                if (g in lo..hi) drawLine(Pal.Good.copy(alpha = 0.8f), Offset(left, yOf(g)), Offset(size.width - right, yOf(g)), 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }

            fun drawSeries(pts: List<ChartPoint>, c: Color, fillArea: Boolean, dashed: Boolean) {
                val segs = ArrayList<List<Pair<Float, Float>>>()
                var cur = ArrayList<Pair<Float, Float>>()
                pts.forEachIndexed { i, p ->
                    val v = p.value
                    if (v == null) { if (cur.isNotEmpty()) { segs += cur; cur = ArrayList() } }
                    else cur += xOf(i) to yOf(v)
                }
                if (cur.isNotEmpty()) segs += cur
                for (s in segs) {
                    if (s.size == 1) { drawCircle(c, 4.dp.toPx(), Offset(s[0].first, s[0].second)); continue }
                    val path = Path().apply {
                        moveTo(s[0].first, s[0].second)
                        for (j in 1 until s.size) {
                            val (x0, y0) = s[j - 1]; val (x1, y1) = s[j]
                            val mx = (x0 + x1) / 2f
                            cubicTo(mx, y0, mx, y1, x1, y1)
                        }
                    }
                    if (fillArea) {
                        val fill = Path().apply {
                            addPath(path); lineTo(s.last().first, top + h); lineTo(s.first().first, top + h); close()
                        }
                        drawPath(fill, Brush.verticalGradient(listOf(c.copy(alpha = 0.28f), c.copy(alpha = 0f)), top, top + h))
                    }
                    drawPath(path, c, style = Stroke(
                        width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null,
                    ))
                }
                if (pts.size <= 31) pts.forEachIndexed { i, p -> p.value?.let { drawCircle(c, if (dashed) 2.5.dp.toPx() else 3.dp.toPx(), Offset(xOf(i), yOf(it))) } }
            }
            secondary?.let { drawSeries(it, secondaryColor, false, true) }
            drawSeries(points, color, true, false)

            selected?.let { i ->
                points.getOrNull(i)?.value?.let { v ->
                    drawLine(color.copy(alpha = 0.5f), Offset(xOf(i), top), Offset(xOf(i), top + h), 1.5f)
                    drawCircle(Color.White, 7.dp.toPx(), Offset(xOf(i), yOf(v)))
                    drawCircle(color, 5.dp.toPx(), Offset(xOf(i), yOf(v)))
                }
            }
        }
        if (secondary != null && secondaryName.isNotBlank()) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 14.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(color)); Spacer(Modifier.width(6.dp))
                Text(unit.ifBlank { "Value" }, style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textSecondary)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.size(width = 14.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(secondaryColor)); Spacer(Modifier.width(6.dp))
                Text(secondaryName, style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textSecondary)
            }
        }
    }
}

/** Bar chart with optional goal line. Tap a bar to inspect it. */
@Composable
fun BarChart(
    items: List<BarItem>,
    color: Color,
    unit: String,
    modifier: Modifier = Modifier,
    goal: Float? = null,
    valueFormatter: (Float) -> String = { it.roundToInt().toString() },
    height: Int = 180,
    maxValue: Float? = null,
) {
    val tm = rememberTextMeasurer()
    val axis = TextStyle(fontSize = 10.sp, color = Arovia.colors.textTertiary)
    val grid = Arovia.colors.border
    var selected by remember(items) { mutableStateOf<Int?>(null) }
    val n = items.size
    Column(modifier.fillMaxWidth()) {
        val sel = selected?.let { items.getOrNull(it) }
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sel != null) {
                Text(valueFormatter(sel.value), style = MaterialTheme.typography.titleMedium, color = Arovia.colors.text, fontWeight = FontWeight.Bold)
                Text(" $unit", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
                Spacer(Modifier.width(10.dp))
                Text(sel.label + if (sel.detail.isNotBlank()) " · ${sel.detail}" else "", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary)
            } else Text("Tap a bar to see its value", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textTertiary)
        }
        Canvas(
            Modifier.fillMaxWidth().height(height.dp)
                .semantics { contentDescription = "Bar chart with $n bars" }
                .pointerInput(n) {
                    detectTapGestures { off ->
                        if (n > 0) {
                            val left = 40.dp.toPx(); val w = size.width - left - 8.dp.toPx()
                            selected = ((off.x - left) / (w / n)).toInt().coerceIn(0, n - 1)
                        }
                    }
                }
        ) {
            val left = 40.dp.toPx(); val right = 8.dp.toPx(); val top = 8.dp.toPx(); val bottom = 20.dp.toPx()
            val w = size.width - left - right; val h = size.height - top - bottom
            if (n == 0) return@Canvas
            val hi = (maxValue ?: max(items.maxOf { it.value }, goal ?: 0f)).let { if (it <= 0f) 1f else it * 1.15f }
            fun yOf(v: Float) = top + h - v / hi * h
            for (k in 0..2) {
                val v = hi * k / 2f
                val y = yOf(v)
                drawLine(grid, Offset(left, y), Offset(size.width - right, y), 1f)
                val r = tm.measure(valueFormatter(v), axis)
                drawText(r, topLeft = Offset(left - 6.dp.toPx() - r.size.width, y - r.size.height / 2f))
            }
            val slot = w / n
            val bw = min(slot * 0.62f, 28.dp.toPx())
            val labelEvery = if (n > 8) (n + 5) / 6 else 1
            items.forEachIndexed { i, it ->
                val x = left + slot * i + (slot - bw) / 2
                val y = yOf(it.value)
                val isSel = selected == i
                val c = if (selected == null || isSel) color else color.copy(alpha = 0.45f)
                if (it.value > 0f) drawRoundRect(c, Offset(x, y), Size(bw, top + h - y), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                if (i % labelEvery == 0) {
                    val r = tm.measure(it.label, axis)
                    drawText(r, topLeft = Offset(x + bw / 2 - r.size.width / 2f, size.height - bottom + 4.dp.toPx()))
                }
            }
            goal?.let { g ->
                drawLine(Pal.Good.copy(alpha = 0.85f), Offset(left, yOf(g)), Offset(size.width - right, yOf(g)), 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }
        }
        if (goal != null) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 14.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Pal.Good)); Spacer(Modifier.width(6.dp))
                Text("Goal ${valueFormatter(goal)} $unit", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textSecondary)
            }
        }
    }
}

@Composable
fun Sparkline(values: List<Float?>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { contentDescription = "Trend line" }) {
        val v = values.mapIndexedNotNull { i, x -> x?.let { i to it } }
        if (v.size < 2) return@Canvas
        val lo = v.minOf { it.second }; val hi = v.maxOf { it.second }
        val (a, b) = niceRange(lo, hi)
        val n = values.size
        val pad = 3.dp.toPx()
        fun x(i: Int) = pad + (size.width - 2 * pad) * i / max(1, n - 1)
        fun y(f: Float) = pad + (size.height - 2 * pad) * (1 - (f - a) / (b - a))
        val path = Path()
        v.forEachIndexed { k, (i, f) ->
            if (k == 0) path.moveTo(x(i), y(f)) else {
                val (pi, pf) = v[k - 1]
                val mx = (x(pi) + x(i)) / 2
                path.cubicTo(mx, y(pf), mx, y(f), x(i), y(f))
            }
        }
        drawPath(path, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val last = v.last()
        drawCircle(color, 3.2.dp.toPx(), Offset(x(last.first), y(last.second)))
    }
}

fun stageColor(s: SleepStage): Color = when (s) {
    SleepStage.AWAKE -> Pal.Attention
    SleepStage.REM -> Pal.SleepRem
    SleepStage.LIGHT -> Pal.Sleep
    SleepStage.DEEP -> Pal.SleepDeep
}

fun stageName(s: SleepStage): String = when (s) {
    SleepStage.AWAKE -> "Awake"; SleepStage.REM -> "REM"; SleepStage.LIGHT -> "Light"; SleepStage.DEEP -> "Deep"
}

/** Hypnogram: one lane per sleep stage over the night. */
@Composable
fun SleepTimeline(night: SleepNight, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    val axis = TextStyle(fontSize = 10.sp, color = Arovia.colors.textTertiary)
    val total = max(1, java.time.Duration.between(night.start, night.end).toMinutes().toInt())
    val lanes = listOf(SleepStage.AWAKE, SleepStage.REM, SleepStage.LIGHT, SleepStage.DEEP)
    val laneBg = Arovia.colors.elevated.copy(alpha = 0.6f)
    Canvas(modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = "Sleep stage timeline from ${Fmt.time(night.start)} to ${Fmt.time(night.end)}" }) {
        val left = 44.dp.toPx(); val right = 6.dp.toPx(); val top = 4.dp.toPx(); val bottom = 20.dp.toPx()
        val w = size.width - left - right; val h = size.height - top - bottom
        val laneH = h / lanes.size
        lanes.forEachIndexed { i, st ->
            val y = top + laneH * i
            drawRoundRect(laneBg, Offset(left, y + 2.dp.toPx()), Size(w, laneH - 4.dp.toPx()), CornerRadius(6.dp.toPx()))
            val r = tm.measure(stageName(st), axis)
            drawText(r, topLeft = Offset(left - 6.dp.toPx() - r.size.width, y + laneH / 2 - r.size.height / 2f))
        }
        for (s in night.segs) {
            val lane = lanes.indexOf(s.stage)
            val y = top + laneH * lane + 3.dp.toPx()
            val x = left + w * s.startMin / total
            val sw = max(2.dp.toPx(), w * s.durMin / total)
            drawRoundRect(stageColor(s.stage), Offset(x, y), Size(sw, laneH - 6.dp.toPx()), CornerRadius(5.dp.toPx()))
        }
        val a = tm.measure(Fmt.time(night.start), axis); val b = tm.measure(Fmt.time(night.end), axis)
        drawText(a, topLeft = Offset(left, size.height - bottom + 4.dp.toPx()))
        drawText(b, topLeft = Offset(size.width - right - b.size.width, size.height - bottom + 4.dp.toPx()))
    }
}

/** Horizontal stacked composition bar. Always paired with a text legend (never colour only). */
@Composable
fun StackedBar(parts: List<Triple<String, Float, Color>>, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.0001f)
    Row(modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Arovia.colors.border)) {
        parts.forEach { (_, v, c) -> if (v > 0f) Box(Modifier.weight(v / total).height(14.dp).background(c)) }
    }
}

@Composable
fun LegendDot(color: Color, label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold)
    }
}

/** Month grid; the number of steps is written in every cell so it never relies on colour alone. */
@Composable
fun ActivityCalendar(days: List<DayValue>, goal: Double, color: Color, modifier: Modifier = Modifier) {
    if (days.isEmpty()) return
    val first = days.first().date
    val lead = first.dayOfWeek.value - 1 // Monday = 0
    val cells = List(lead) { null as DayValue? } + days
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textTertiary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(0.9f), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val ratio = ((d.value ?: 0.0) / goal).coerceIn(0.0, 1.0).toFloat()
                            Box(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    .background(if (d.value == null) Arovia.colors.elevated else color.copy(alpha = 0.12f + 0.55f * ratio)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${d.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = Arovia.colors.textSecondary)
                                    Text(
                                        d.value?.let { v -> if (v >= 1000) String.format("%.1fk", v / 1000) else v.roundToInt().toString() } ?: "–",
                                        style = MaterialTheme.typography.labelMedium, color = Arovia.colors.text, fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Darker cells are closer to your daily goal. Grey means no data.", style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textTertiary)
    }
}

