package com.arovia.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arovia.app.ui.components.AroviaCard
import com.arovia.app.ui.components.AroviaScreen
import com.arovia.app.ui.components.PrimaryButton
import com.arovia.app.ui.components.SecondaryButton
import com.arovia.app.ui.theme.Arovia
import com.arovia.app.ui.theme.Pal
import kotlinx.coroutines.delay

/** A calm 4-4-6 breathing guide: in for 4s, hold for 4s, out for 6s. No data is read or stored. */
@Composable
fun BreatheScreen(back: () -> Unit) {
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Ready when you are") }
    var rounds by remember { mutableIntStateOf(0) }
    val scale = remember { Animatable(0.55f) }

    LaunchedEffect(running) {
        if (!running) { phase = "Ready when you are"; scale.animateTo(0.55f, tween(600)); return@LaunchedEffect }
        while (true) {
            phase = "Breathe in"; scale.animateTo(1f, tween(4000, easing = FastOutSlowInEasing))
            phase = "Hold"; delay(4000)
            phase = "Breathe out slowly"; scale.animateTo(0.55f, tween(6000, easing = FastOutSlowInEasing))
            rounds++
        }
    }

    AroviaScreen("Breathe", back) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(300.dp).semantics { contentDescription = "Breathing guide. $phase" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(280.dp)) {
                    val c = Offset(size.width / 2, size.height / 2)
                    val r = size.minDimension / 2 * scale.value
                    drawCircle(Brush.radialGradient(listOf(Pal.Mint, Pal.Sky.copy(alpha = 0.6f)), c, r), r, c)
                    drawCircle(Pal.Lavender.copy(alpha = 0.5f), r * 0.72f, c)
                    drawCircle(Color.White.copy(alpha = 0.8f), r * 0.42f, c)
                }
                Text(phase, style = MaterialTheme.typography.titleMedium, color = Pal.Ink)
            }
            Text(
                if (rounds == 0) "A slow 4 · 4 · 6 rhythm helps the body settle. Follow the circle." else "Rounds completed: $rounds",
                style = MaterialTheme.typography.bodyLarge, color = Arovia.colors.textSecondary,
            )
            if (!running) PrimaryButton("Start", { rounds = 0; running = true }, Modifier.fillMaxWidth())
            else SecondaryButton("Stop", { running = false }, Modifier.fillMaxWidth())
            AroviaCard(Modifier.fillMaxWidth()) {
                Text(
                    "Breathing exercises are for relaxation only. If you feel chest pain, dizziness or trouble breathing, stop and seek medical help.",
                    style = MaterialTheme.typography.bodySmall, color = Arovia.colors.textSecondary,
                )
            }
        }
    }
}
