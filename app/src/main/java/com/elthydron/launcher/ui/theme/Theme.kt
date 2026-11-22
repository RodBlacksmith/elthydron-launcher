package com.elthydron.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontFamily
import com.elthydron.launcher.data.ThemeId

enum class Motif { STARS, GEARS }

data class ElthPalette(
    val name: String,
    val bgTop: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceSolid: Color,
    val accent: Color,
    val accent2: Color,
    val text: Color,
    val textDim: Color,
    val font: FontFamily,
    val motif: Motif,
)

/** Faedhros: the world of magic. Violet night and gold (Vyr's eyes and his cat's). */
val FaedhrosPalette = ElthPalette(
    name = "Faedhros",
    bgTop = Color(0xFF0D0716),
    bgBottom = Color(0xFF2B1545),
    surface = Color(0xB3201330),
    surfaceSolid = Color(0xFF231536),
    accent = Color(0xFFD9AE4E),
    accent2 = Color(0xFF9D72DB),
    text = Color(0xFFF1EAF8),
    textDim = Color(0xFFB4A6C6),
    font = FontFamily.Serif,
    motif = Motif.STARS,
)

/** Varxarion: steam, brass and circuitry. */
val VarxarionPalette = ElthPalette(
    name = "Varxarion",
    bgTop = Color(0xFF0B0D10),
    bgBottom = Color(0xFF2A211A),
    surface = Color(0xB31B1D21),
    surfaceSolid = Color(0xFF1F2226),
    accent = Color(0xFFC9923F),
    accent2 = Color(0xFF39D5C9),
    text = Color(0xFFECE6DA),
    textDim = Color(0xFFA9A093),
    font = FontFamily.Monospace,
    motif = Motif.GEARS,
)

val LocalPalette = staticCompositionLocalOf { FaedhrosPalette }

/** Soft shadow so labels stay readable on any background. */
val LabelShadow = Shadow(color = Color(0x99000000), offset = Offset(0f, 2f), blurRadius = 6f)

@Composable
fun ElthTheme(theme: ThemeId, content: @Composable () -> Unit) {
    val p = if (theme == ThemeId.VARXARION) VarxarionPalette else FaedhrosPalette
    val scheme = darkColorScheme(
        primary = p.accent,
        onPrimary = Color(0xFF1A1208),
        secondary = p.accent2,
        onSecondary = Color.Black,
        background = p.bgTop,
        onBackground = p.text,
        surface = p.surfaceSolid,
        onSurface = p.text,
        surfaceVariant = p.surfaceSolid,
        onSurfaceVariant = p.textDim,
        surfaceContainer = p.surfaceSolid,
        surfaceContainerHigh = p.surfaceSolid,
        outline = p.textDim,
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = withFont(Typography(), p.font), content = content)
    }
}

private fun withFont(t: Typography, f: FontFamily) = Typography(
    displayLarge = t.displayLarge.copy(fontFamily = f),
    displayMedium = t.displayMedium.copy(fontFamily = f),
    displaySmall = t.displaySmall.copy(fontFamily = f),
    headlineLarge = t.headlineLarge.copy(fontFamily = f),
    headlineMedium = t.headlineMedium.copy(fontFamily = f),
    headlineSmall = t.headlineSmall.copy(fontFamily = f),
    titleLarge = t.titleLarge.copy(fontFamily = f),
    titleMedium = t.titleMedium.copy(fontFamily = f),
    titleSmall = t.titleSmall.copy(fontFamily = f),
    bodyLarge = t.bodyLarge.copy(fontFamily = f),
    bodyMedium = t.bodyMedium.copy(fontFamily = f),
    bodySmall = t.bodySmall.copy(fontFamily = f),
    labelLarge = t.labelLarge.copy(fontFamily = f),
    labelMedium = t.labelMedium.copy(fontFamily = f),
    labelSmall = t.labelSmall.copy(fontFamily = f),
)
