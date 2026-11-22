package com.elthydron.launcher.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The home screen backdrop: either Elthydron art or the phone's own wallpaper. */
@Composable
fun ElthBackground(useWallpaper: Boolean) {
    val p = LocalPalette.current
    if (useWallpaper) {
        // The real wallpaper shows through the window; just darken it a touch.
        Box(Modifier.fillMaxSize().background(Color(0x33000000)))
        return
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
        val rnd = java.util.Random(1345L)
        when (p.motif) {
            Motif.STARS -> {
                repeat(110) {
                    val x = rnd.nextFloat() * size.width
                    val y = rnd.nextFloat() * size.height
                    val r = (0.5f + rnd.nextFloat() * 1.6f) * density
                    drawCircle(p.text.copy(alpha = 0.12f + rnd.nextFloat() * 0.45f), r, Offset(x, y))
                }
                // Faint ripples, after Ripple Writing.
                val centre = Offset(size.width * 0.78f, size.height * 0.22f)
                for (i in 1..5) {
                    drawCircle(
                        p.accent.copy(alpha = 0.05f),
                        size.width * 0.08f * i,
                        centre,
                        style = Stroke(width = 1.2f * density),
                    )
                }
            }

            Motif.GEARS -> {
                val step = 44f * density
                val line = p.accent.copy(alpha = 0.035f)
                var x = 0f
                while (x < size.width) {
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(line, Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }
                val gears = listOf(
                    Triple(0.15f, 0.30f, 0.22f),
                    Triple(0.85f, 0.65f, 0.30f),
                    Triple(0.55f, 0.92f, 0.16f),
                )
                val gearColour = p.accent.copy(alpha = 0.07f)
                for ((fx, fy, fr) in gears) {
                    val c = Offset(size.width * fx, size.height * fy)
                    val r = size.width * fr
                    drawCircle(gearColour, r, c, style = Stroke(width = 2f * density))
                    drawCircle(gearColour, r * 0.55f, c, style = Stroke(width = 1.5f * density))
                    for (k in 0 until 16) {
                        val a = k * (2.0 * PI / 16.0)
                        val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                        drawLine(gearColour, c + dir * r, c + dir * (r + 10f * density), 4f * density)
                    }
                }
            }
        }
    }
}
