package com.elthydron.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.FolderId
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Three doors: Technomancy, The Weave, The Multitude. */
@Composable
fun HallsScreen(act: MainActivity, onOpen: (FolderId) -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val all = act.apps.apps
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("The Halls", color = p.accent, fontFamily = fonts.lore, fontSize = 40.sp)
        DimText("Three doors. Touch one.")
        Spacer(Modifier.height(18.dp))
        for (id in FolderId.values()) {
            val count = act.vault.folderApps(id, all).size
            val subtitle = when (id) {
                FolderId.TECHNOMANCY -> if (count == 1) "1 linked device" else "$count linked devices"
                FolderId.WEAVE -> if (count == 1) "1 thread of Elthydron" else "$count threads of Elthydron"
                FolderId.MULTITUDE -> if (count == 1) "1 world for your days off" else "$count worlds for your days off"
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .glass()
                    .clickable { onOpen(id) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sigilColour = when (id) {
                    FolderId.TECHNOMANCY -> p.holo
                    FolderId.WEAVE -> p.accent
                    FolderId.MULTITUDE -> p.accent2
                }
                Canvas(Modifier.size(64.dp)) {
                    when (id) {
                        FolderId.TECHNOMANCY -> hexSigil(sigilColour)
                        FolderId.WEAVE -> spiralSigil(sigilColour)
                        FolderId.MULTITUDE -> crowdSigil(sigilColour)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        id.title,
                        color = p.text,
                        fontFamily = if (id == FolderId.TECHNOMANCY) fonts.tech else fonts.lore,
                        fontSize = 24.sp,
                    )
                    DimText(subtitle)
                }
            }
        }
    }
}

private fun DrawScope.hexSigil(c: Color) {
    val centre = Offset(size.width / 2, size.height / 2)
    for ((scale, alpha) in listOf(0.46f to 1f, 0.28f to 0.6f)) {
        val r = min(size.width, size.height) * scale
        val path = Path()
        for (i in 0..6) {
            val a = (PI / 3 * i - PI / 2).toFloat()
            val pt = Offset(centre.x + r * cos(a), centre.y + r * sin(a))
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        drawPath(path, c.copy(alpha = alpha), style = Stroke(width = 2.dp.toPx()))
    }
    // Circuit traces from the inner hexagon.
    val inner = min(size.width, size.height) * 0.28f
    for (i in listOf(0, 2, 4)) {
        val a = (PI / 3 * i - PI / 2).toFloat()
        val from = Offset(centre.x + inner * cos(a), centre.y + inner * sin(a))
        drawLine(c.copy(alpha = 0.8f), centre, from, 1.5.dp.toPx())
        drawCircle(c, 2.5.dp.toPx(), from)
    }
    drawCircle(c, 3.dp.toPx(), centre)
}

private fun DrawScope.spiralSigil(c: Color) {
    val centre = Offset(size.width / 2, size.height / 2)
    val maxR = min(size.width, size.height) * 0.47f
    val turns = 2.6f
    val path = Path()
    val steps = 120
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val a = t * turns * 2f * PI.toFloat()
        val r = maxR * t
        val x = centre.x + r * cos(a)
        val y = centre.y + r * sin(a)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, c, style = Stroke(width = 2.dp.toPx()))
    drawCircle(c, 3.dp.toPx(), centre)
}

private fun DrawScope.crowdSigil(c: Color) {
    val centre = Offset(size.width / 2, size.height / 2)
    val r = min(size.width, size.height) * 0.30f
    drawCircle(c, 6.dp.toPx(), centre)
    for (i in 0 until 7) {
        val a = (2 * PI / 7 * i).toFloat()
        val dot = Offset(centre.x + r * cos(a), centre.y + r * sin(a))
        drawCircle(c.copy(alpha = 0.75f), 4.dp.toPx(), dot)
    }
    for (i in 0 until 11) {
        val a = (2 * PI / 11 * i + 0.3).toFloat()
        val dot = Offset(centre.x + r * 1.55f * cos(a), centre.y + r * 1.55f * sin(a))
        drawCircle(c.copy(alpha = 0.4f), 2.5.dp.toPx(), dot)
    }
}
