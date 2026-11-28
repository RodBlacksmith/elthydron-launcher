package com.elthydron.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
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

/** Spotify's own green, for Bardic Inspiration. */
val SpotifyGreen = Color(0xFF1DB954)

/** Five doors, and Bardic Inspiration at the bottom. */
@Composable
fun HallsScreen(act: MainActivity, onOpen: (FolderId) -> Unit, onOpenStone: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val all = act.apps.apps
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text("The Halls", color = p.accent, fontFamily = fonts.lore, fontSize = 38.sp)
        DimText("Five doors. Touch one.")
        Spacer(Modifier.height(10.dp))
        for (id in FolderId.values()) {
            val count = act.vault.folderApps(id, all).size
            val subtitle = when (id) {
                FolderId.TECHNOMANCY -> if (count == 1) "1 linked device" else "$count linked devices"
                FolderId.WEAVE -> if (count == 1) "1 thread of Elthydron" else "$count threads of Elthydron"
                FolderId.MULTITUDE -> if (count == 1) "1 world for your days off" else "$count worlds for your days off"
                FolderId.POLNEN -> if (count == 1) "1 channel across the water" else "$count channels across the water"
            }
            val holo = id == FolderId.TECHNOMANCY || id == FolderId.POLNEN
            val sigilColour = when (id) {
                FolderId.TECHNOMANCY, FolderId.POLNEN -> p.holo
                FolderId.WEAVE -> p.accent
                FolderId.MULTITUDE -> p.accent2
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .glass()
                    .clickable { onOpen(id) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(Modifier.size(50.dp)) {
                    when (id) {
                        FolderId.TECHNOMANCY -> hexSigil(sigilColour)
                        FolderId.WEAVE -> spiralSigil(sigilColour)
                        FolderId.MULTITUDE -> crowdSigil(sigilColour)
                        FolderId.POLNEN -> netSigil(sigilColour)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        if (holo) id.title.uppercase() else id.title,
                        color = if (holo) p.holo else p.text,
                        fontFamily = if (holo) fonts.tech else fonts.lore,
                        fontSize = if (holo) 17.sp else 22.sp,
                        letterSpacing = if (holo) 2.sp else 0.sp,
                    )
                    DimText(subtitle)
                }
            }
        }
        SendingStoneDoor(act, onOpenStone)
        Spacer(Modifier.weight(1f))
        BardicInspiration(act)
    }
}

/** The fifth door: your parties, and one touch to call any of them. */
@Composable
private fun SendingStoneDoor(act: MainActivity, onOpen: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val parties = act.vault.state.parties
    val stones = parties.sumOf { it.stones.size }
    val subtitle = (if (stones == 1) "1 companion" else "$stones companions") +
        " · " + (if (parties.size == 1) "1 party" else "${parties.size} parties")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .glass()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(50.dp)) { sendingSigil(p.accent) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Sending Stone", color = p.text, fontFamily = fonts.lore, fontSize = 22.sp)
            DimText(subtitle)
        }
    }
}

/** What Spotify is playing, with its controls. Spotify green. */
@Composable
private fun BardicInspiration(act: MainActivity) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val bard = act.bard
    val song = bard.song
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(shape)
            .background(Color(0xE6121212))
            .border(1.dp, SpotifyGreen.copy(alpha = 0.7f), shape)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bardic Inspiration", color = SpotifyGreen, fontFamily = fonts.lore, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text("d6", color = SpotifyGreen.copy(alpha = 0.7f), fontSize = 11.sp, fontFamily = FontFamily.Default)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SpotifyGreen.copy(alpha = 0.15f))
                    .clickable { bard.openSpotify() },
                contentAlignment = Alignment.Center,
            ) {
                val art = song?.art
                if (art != null) {
                    Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp))
                } else {
                    Text("♪", color = SpotifyGreen, fontSize = 24.sp, fontFamily = FontFamily.Default)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clickable { bard.openSpotify() }) {
                when {
                    !act.ravensEnabled -> {
                        Text("The bard needs notification access", color = p.text, fontSize = 14.sp, fontFamily = FontFamily.Default)
                        Text(
                            "The same leave Vyr asks for. Tap to give it.",
                            color = p.textDim, fontSize = 12.sp, fontFamily = FontFamily.Default,
                            modifier = Modifier.clickable { act.openNotificationAccess() },
                        )
                    }
                    song == null -> {
                        Text("The bard rests", color = p.text, fontSize = 15.sp, fontFamily = FontFamily.Default)
                        Text("Tap ▶ to call Spotify", color = p.textDim, fontSize = 12.sp, fontFamily = FontFamily.Default)
                    }
                    else -> {
                        Text(song.title, color = p.text, fontSize = 15.sp, fontFamily = FontFamily.Default, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = p.textDim, fontSize = 12.sp, fontFamily = FontFamily.Default, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            ControlButton(Control.PREVIOUS) { bard.previous() }
            ControlButton(if (song?.playing == true) Control.PAUSE else Control.PLAY, big = true) { bard.playPause() }
            ControlButton(Control.NEXT) { bard.next() }
        }
    }
}

private enum class Control { PREVIOUS, PLAY, PAUSE, NEXT }

/** Player buttons drawn by hand, so they look the same on every phone. */
@Composable
private fun ControlButton(kind: Control, big: Boolean = false, onClick: () -> Unit) {
    val diameter = if (big) 40.dp else 32.dp
    Box(
        Modifier
            .padding(start = 4.dp)
            .size(diameter)
            .clip(CircleShape)
            .background(if (big) SpotifyGreen else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (big) Color.Black else SpotifyGreen
        Canvas(Modifier.size(if (big) 16.dp else 14.dp)) {
            val w = size.width
            val h = size.height
            fun triangle(left: Float, right: Float, pointRight: Boolean) {
                val path = Path()
                if (pointRight) {
                    path.moveTo(left, 0f)
                    path.lineTo(right, h / 2f)
                    path.lineTo(left, h)
                } else {
                    path.moveTo(right, 0f)
                    path.lineTo(left, h / 2f)
                    path.lineTo(right, h)
                }
                path.close()
                drawPath(path, ink)
            }
            when (kind) {
                Control.PLAY -> triangle(w * 0.15f, w * 0.95f, true)
                Control.PAUSE -> {
                    drawRect(ink, Offset(w * 0.15f, 0f), Size(w * 0.25f, h))
                    drawRect(ink, Offset(w * 0.60f, 0f), Size(w * 0.25f, h))
                }
                Control.NEXT -> {
                    triangle(0f, w * 0.75f, true)
                    drawRect(ink, Offset(w * 0.78f, 0f), Size(w * 0.18f, h))
                }
                Control.PREVIOUS -> {
                    drawRect(ink, Offset(w * 0.04f, 0f), Size(w * 0.18f, h))
                    triangle(w * 0.25f, w, false)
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

/** A small irregular net: strands from a centre, joined by uneven rings. */
private fun DrawScope.netSigil(c: Color) {
    val centre = Offset(size.width / 2, size.height / 2)
    val maxR = min(size.width, size.height) * 0.48f
    val angles = listOf(0.1f, 1.2f, 2.0f, 3.3f, 4.1f, 5.2f)
    val lengths = listOf(1.0f, 0.75f, 0.95f, 0.8f, 1.0f, 0.7f)
    val stroke = 1.5.dp.toPx()
    val ends = angles.mapIndexed { i, a -> Offset(centre.x + maxR * lengths[i] * cos(a), centre.y + maxR * lengths[i] * sin(a)) }
    for (e in ends) {
        drawLine(c, centre, e, stroke)
        drawCircle(c, 2.dp.toPx(), e)
    }
    for (ring in listOf(0.45f, 0.75f)) {
        for (i in ends.indices) {
            val a = ends[i]
            val b = ends[(i + 1) % ends.size]
            val pa = Offset(centre.x + (a.x - centre.x) * ring, centre.y + (a.y - centre.y) * ring)
            val pb = Offset(centre.x + (b.x - centre.x) * ring, centre.y + (b.y - centre.y) * ring)
            drawLine(c.copy(alpha = 0.6f), pa, pb, stroke * 0.7f)
        }
    }
    drawCircle(c, 3.dp.toPx(), centre)
}
