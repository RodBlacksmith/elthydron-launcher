package com.elthydron.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette

/** Stops taps on a full-screen overlay from falling through to the screen beneath. */
fun Modifier.blockTouches(): Modifier = this.pointerInput(Unit) { detectTapGestures { } }

/** A translucent panel, the same on every screen. */
@Composable
fun Modifier.glass(): Modifier {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    return this
        .clip(shape)
        .background(p.surface)
        .border(0.5.dp, p.accent.copy(alpha = 0.25f), shape)
}

@Composable
fun OverlayHeader(title: String, onClose: () -> Unit, extra: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontFamily = fonts.lore,
            fontSize = 30.sp,
            color = p.accent,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        extra()
        TextButton(onClick = onClose) {
            Text("✕", fontSize = 20.sp, color = p.text, fontFamily = FontFamily.Default)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontFamily = fonts.lore, fontSize = 22.sp, color = p.accent, modifier = Modifier.weight(1f))
        if (action != null) action()
    }
}

@Composable
fun DimText(text: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(text, color = p.textDim, fontSize = 13.sp, modifier = modifier, fontFamily = FontFamily.Default)
}

/** A small rounded label, e.g. "+10 XP" or "top". */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** A toggle chip: selected chips fill with the accent. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        text,
        color = if (selected) Color(0xFF1A1208) else p.text,
        fontSize = 13.sp,
        fontFamily = FontFamily.Default,
        modifier = Modifier
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) p.accent else p.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** An app's icon with its name under it, for the three folders. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: AppEntry,
    labelColor: Color,
    labelFont: FontFamily,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    holo: Color? = null,
    flicker: Float = 1f,
) {
    Column(
        modifier
            .width(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (holo == null) {
            Image(app.icon, contentDescription = app.label, modifier = Modifier.size(52.dp))
        } else {
            HoloIcon(app, holo, flicker)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            app.label,
            color = labelColor,
            fontSize = 11.sp,
            fontFamily = labelFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/**
 * An icon as a hologram: recoloured in the holo light, with a soft glow behind,
 * scanlines cut through it, and a flicker that sometimes jolts it sideways.
 */
@Composable
private fun HoloIcon(app: AppEntry, holo: Color, flicker: Float) {
    val tint = remember(holo) { ColorFilter.colorMatrix(holoMatrix(holo)) }
    Box(
        Modifier
            .size(52.dp)
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(listOf(holo.copy(alpha = 0.35f * flicker), Color.Transparent)),
                    radius = size.minDimension * 0.62f,
                )
                // The projector's base, a thin light just under the icon.
                drawLine(
                    holo.copy(alpha = 0.6f * flicker),
                    Offset(size.width * 0.22f, size.height - 1.dp.toPx()),
                    Offset(size.width * 0.78f, size.height - 1.dp.toPx()),
                    1.5.dp.toPx(),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            app.icon,
            contentDescription = app.label,
            colorFilter = tint,
            modifier = Modifier
                .size(46.dp)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = 0.55f + 0.45f * flicker
                    // Every so often the projection slips.
                    translationX = if (flicker < 0.79f) 2.dp.toPx() else 0f
                }
                .drawWithContent {
                    drawContent()
                    val step = 3.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            Color.Black,
                            Offset(0f, y),
                            Offset(size.width, y),
                            1.dp.toPx(),
                            alpha = 0.45f,
                            blendMode = BlendMode.DstOut,
                        )
                        y += step
                    }
                },
        )
    }
}

/** Turns any icon into shades of the holo colour, a little brighter than the original. */
private fun holoMatrix(c: Color): ColorMatrix {
    val k = 1.35f
    val r = c.red * k
    val g = c.green * k
    val b = c.blue * k
    return ColorMatrix(
        floatArrayOf(
            0.299f * r, 0.587f * r, 0.114f * r, 0f, 12f,
            0.299f * g, 0.587f * g, 0.114f * g, 0f, 18f,
            0.299f * b, 0.587f * b, 0.114f * b, 0f, 18f,
            0f, 0f, 0f, 0.92f, 0f,
        )
    )
}

/** "20:00", or "08:05" — 24-hour, as in Portugal. */
fun hhmm(millis: Long): String {
    val t = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    return String.format(java.util.Locale.UK, "%02d:%02d", t.hour, t.minute)
}

/** A thin progress bar. */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(p.text.copy(alpha = 0.10f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
    }
}

@Composable
fun bodyStyle() = MaterialTheme.typography.bodyLarge
