package com.arovia.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arovia.app.logic.Tone

/** Module + status colours from the Arovia design spec. The same metric always uses the same colour. */
object Pal {
    // Soft, friendly "pastel on white" palette. Deep enough to read as icons / bars on white, light enough to feel gentle.
    val Teal = Color(0xFF1B9E8F)
    val Cyan = Color(0xFF3DBFE0)
    val Blue = Color(0xFF5B9BF0)
    val Violet = Color(0xFF9B7BF2)

    val Meds = Color(0xFF9B7BF2)
    val Nutrition = Color(0xFFF39B6B)
    val Scanner = Color(0xFFF2BE4B)
    val Heart = Color(0xFFEF6F8E)
    val Sleep = Color(0xFF7C8DF0)
    val Activity = Color(0xFF3DBE9A)
    val Oxygen = Color(0xFF4FA8EE)
    val Ai = Color(0xFF3BB7B0)
    val Body = Color(0xFF5AA6DA)
    val Water = Color(0xFF3DBFE0)

    val Excellent = Color(0xFF2FBF86)
    val Good = Color(0xFF7CC65A)
    val Attention = Color(0xFFF0B13B)
    val Warning = Color(0xFFF0804A)
    val Critical = Color(0xFFE5566B)
    val Neutral = Color(0xFF8B94AD)

    val SleepDeep = Color(0xFF5B63D6)
    val SleepRem = Color(0xFFBFB5FF)

    // pastel surfaces used by the backdrop and soft tiles
    val Peach = Color(0xFFFFE2D1)
    val Lavender = Color(0xFFE7E0FF)
    val Sky = Color(0xFFD8ECFF)
    val Mint = Color(0xFFD9F5EA)
    val Butter = Color(0xFFFFF0C9)
    val Rose = Color(0xFFFFDDE6)
    val Ink = Color(0xFF22304A)

    fun tone(t: Tone): Color = when (t) {
        Tone.EXCELLENT -> Excellent; Tone.GOOD -> Good; Tone.ATTENTION -> Attention
        Tone.WARNING -> Warning; Tone.CRITICAL -> Critical; Tone.NEUTRAL -> Neutral
    }
    fun toneWord(t: Tone): String = when (t) {
        Tone.EXCELLENT -> "Excellent"; Tone.GOOD -> "Good"; Tone.ATTENTION -> "Attention"
        Tone.WARNING -> "Warning"; Tone.CRITICAL -> "Critical"; Tone.NEUTRAL -> "No data"
    }
}

@androidx.compose.runtime.Immutable
data class AroviaColors(
    val dark: Boolean,
    val bg: Color,
    val bgAlt: Color,
    val card: Color,
    val elevated: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    /** Teal that is readable as TEXT on this theme's surfaces. */
    val accentText: Color,
    val onAccent: Color,
)

private val LightColors = AroviaColors(
    dark = false, bg = Color(0xFFFFFFFF), bgAlt = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF), elevated = Color(0xFFF3F5FB),
    border = Color(0xFFE9ECF5), text = Color(0xFF1F2540), textSecondary = Color(0xFF555E7C), textTertiary = Color(0xFF7A839F),
    accentText = Color(0xFF16806F), onAccent = Color(0xFFFFFFFF),
)

val LocalAroviaColors = staticCompositionLocalOf { LightColors }
val LocalSimpleMode = compositionLocalOf { false }

object Arovia {
    val colors: AroviaColors @Composable @ReadOnlyComposable get() = LocalAroviaColors.current
}

private val Font = FontFamily.Default // swap for Manrope / Plus Jakarta Sans by adding a font file in res/font (see README)

private fun ts(size: Int, weight: FontWeight, line: Int, spacing: Double = 0.0) =
    TextStyle(fontFamily = Font, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, letterSpacing = spacing.sp)

private val AroviaTypography = Typography(
    displayLarge = ts(44, FontWeight.SemiBold, 50, -0.8),
    displayMedium = ts(36, FontWeight.SemiBold, 42, -0.6),
    displaySmall = ts(30, FontWeight.SemiBold, 36, -0.4),
    headlineLarge = ts(28, FontWeight.SemiBold, 34, -0.3),
    headlineMedium = ts(24, FontWeight.SemiBold, 30, -0.2),
    headlineSmall = ts(20, FontWeight.SemiBold, 26),
    titleLarge = ts(20, FontWeight.SemiBold, 26),
    titleMedium = ts(16, FontWeight.SemiBold, 22, 0.1),
    titleSmall = ts(14, FontWeight.SemiBold, 20, 0.1),
    bodyLarge = ts(16, FontWeight.Normal, 24),
    bodyMedium = ts(14, FontWeight.Normal, 21),
    bodySmall = ts(12, FontWeight.Normal, 17, 0.1),
    labelLarge = ts(14, FontWeight.Medium, 20, 0.1),
    labelMedium = ts(12, FontWeight.Medium, 16, 0.3),
    labelSmall = ts(11, FontWeight.Medium, 15, 0.4),
)

private val AroviaShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

@Composable
fun AroviaTheme(mode: String, simple: Boolean, textSize: String = "Normal", content: @Composable () -> Unit) {
    // Arovia is light-only: white surfaces with pastel accents. (`mode` is kept so old saved settings still load.)
    val c = LightColors
    val scheme = lightColorScheme(
        primary = Pal.Teal, onPrimary = c.onAccent, secondary = Pal.Violet, onSecondary = Color.White, tertiary = Pal.Nutrition,
        background = c.bg, onBackground = c.text, surface = c.card, onSurface = c.text, surfaceVariant = c.elevated,
        onSurfaceVariant = c.textSecondary, outline = Color(0xFFCBD1E2), outlineVariant = c.border,
        error = Pal.Critical, surfaceContainer = c.card, surfaceContainerHigh = c.elevated, surfaceContainerHighest = c.elevated,
        surfaceContainerLow = c.bgAlt, surfaceContainerLowest = Color.White, primaryContainer = Pal.Mint, onPrimaryContainer = Color(0xFF0B4F46),
        secondaryContainer = Pal.Lavender, onSecondaryContainer = c.text,
    )
    val base = LocalDensity.current
    val sizeBoost = when (textSize) { "Large" -> 1.15f; "Extra large" -> 1.3f; else -> 1f }
    val density = if (simple || sizeBoost != 1f) Density(base.density, base.fontScale * sizeBoost * (if (simple) 1.1f else 1f)) else base
    CompositionLocalProvider(LocalAroviaColors provides c, LocalSimpleMode provides simple, LocalDensity provides density) {
        MaterialTheme(colorScheme = scheme, typography = AroviaTypography, shapes = AroviaShapes, content = content)
    }
}
