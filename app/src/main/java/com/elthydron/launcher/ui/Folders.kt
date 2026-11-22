package com.elthydron.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.data.FolderId
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Lets a folder's long-press menu change an icon without passing the activity everywhere. */
private val LocalIconChanger = androidx.compose.runtime.staticCompositionLocalOf<(AppEntry) -> Unit> { {} }

@Composable
fun FolderOverlay(act: MainActivity, id: FolderId, onClose: () -> Unit, onAdd: () -> Unit) {
    val apps = act.vault.folderApps(id, act.apps.apps)
    val open: (AppEntry) -> Unit = { app ->
        act.launch(app)
        onClose()
    }
    val remove: (AppEntry) -> Unit = { app -> act.vault.removeFromFolder(id, app.key) }
    androidx.compose.runtime.CompositionLocalProvider(LocalIconChanger provides { app: AppEntry -> act.changeIcon(app) }) {
        FolderBody(id, apps, open, remove, onClose, onAdd)
    }
}

@Composable
private fun FolderBody(
    id: FolderId,
    apps: List<AppEntry>,
    open: (AppEntry) -> Unit,
    remove: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
) {
    when (id) {
        FolderId.TECHNOMANCY -> HoloWindow(apps, open, remove, onClose, onAdd)
        FolderId.WEAVE -> WeaveSpiral(apps, open, remove, onClose, onAdd)
        FolderId.MULTITUDE -> MultitudeGathering(apps, open, remove, onClose, onAdd)
        FolderId.POLNEN -> PolnenNet(apps, open, remove, onClose, onAdd)
    }
}

/** An app inside a folder; long-press offers to take it out. */
@Composable
private fun FolderApp(
    app: AppEntry,
    labelColor: Color,
    labelFont: FontFamily,
    folderTitle: String,
    onOpen: (AppEntry) -> Unit,
    onRemove: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
    holo: Color? = null,
    flicker: Float = 1f,
) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        AppIcon(
            app, labelColor, labelFont,
            onClick = { onOpen(app) },
            onLongClick = { menu = true },
            holo = holo,
            flicker = flicker,
        )
        val changeIcon = LocalIconChanger.current
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Change icon") },
                onClick = {
                    menu = false
                    changeIcon(app)
                },
            )
            DropdownMenuItem(
                text = { Text("Take out of $folderTitle") },
                onClick = {
                    menu = false
                    onRemove(app)
                },
            )
        }
    }
}

// ---- Technomancy: a holo window that projects open ---------------------------------

@Composable
private fun HoloWindow(
    apps: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onRemove: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val holo = p.holo
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    val flicker by rememberInfiniteTransition(label = "holo").animateFloat(
        initialValue = 0.86f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(110), RepeatMode.Reverse),
        label = "flicker",
    )
    val shape = RoundedCornerShape(6.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f * appear.value))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(316.dp)
                .graphicsLayer {
                    val v = appear.value
                    scaleY = 0.02f + 0.98f * v
                    scaleX = 0.85f + 0.15f * v
                    alpha = v * flicker
                }
                .pointerInput(Unit) { detectTapGestures { } }
                .background(holo.copy(alpha = 0.10f), shape)
                .border(1.dp, holo.copy(alpha = 0.75f), shape)
                .drawBehind {
                    // Scanlines.
                    val step = 4.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(holo.copy(alpha = 0.07f), Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                    // Corner brackets.
                    val len = 16.dp.toPx()
                    val w = 2.5.dp.toPx()
                    val c = holo
                    drawLine(c, Offset(0f, 0f), Offset(len, 0f), w)
                    drawLine(c, Offset(0f, 0f), Offset(0f, len), w)
                    drawLine(c, Offset(size.width, 0f), Offset(size.width - len, 0f), w)
                    drawLine(c, Offset(size.width, 0f), Offset(size.width, len), w)
                    drawLine(c, Offset(0f, size.height), Offset(len, size.height), w)
                    drawLine(c, Offset(0f, size.height), Offset(0f, size.height - len), w)
                    drawLine(c, Offset(size.width, size.height), Offset(size.width - len, size.height), w)
                    drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - len), w)
                }
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "TECHNOMANCY",
                    color = holo,
                    fontFamily = fonts.tech,
                    fontSize = 18.sp,
                    letterSpacing = 3.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "✕",
                    color = holo,
                    fontFamily = FontFamily.Default,
                    modifier = Modifier.clickable(onClick = onClose).padding(6.dp),
                )
            }
            Text(
                "${apps.size} LINKED · VARXARION RELAY",
                color = holo.copy(alpha = 0.65f),
                fontFamily = fonts.tech,
                fontSize = 11.sp,
                letterSpacing = 1.5.sp,
            )
            Spacer(Modifier.height(14.dp))
            if (apps.isEmpty()) {
                Text("NO DEVICES LINKED", color = holo.copy(alpha = 0.7f), fontFamily = fonts.tech, fontSize = 13.sp)
            }
            for (row in apps.chunked(3)) {
                Row(Modifier.fillMaxWidth()) {
                    for (app in row) key(app.key) {
                        FolderApp(app, holo, fonts.tech, "Technomancy", onOpen, onRemove, Modifier.weight(1f), holo = holo, flicker = flicker)
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "+ LINK AN APP",
                color = holo,
                fontFamily = fonts.tech,
                fontSize = 12.sp,
                letterSpacing = 2.sp,
                modifier = Modifier.clickable(onClick = onAdd).padding(vertical = 6.dp),
            )
        }
    }
}

// ---- The Weave: icons unwind from the centre along a spiral ------------------------

@Composable
private fun WeaveSpiral(
    apps: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onRemove: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val density = LocalDensity.current
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f * t.value))
            .pointerInput(Unit) { detectTapGestures { onClose() } }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val cx = w / 2f
        val cy = h * 0.52f
        val rMax = min(w, h) * 0.44f
        val r0 = with(density) { 58.dp.toPx() }
        val n = max(apps.size, 1)
        val thetaMax = (n * 1.05f).coerceIn(2.2f * PI.toFloat(), 4.2f * PI.toFloat())
        val progress = t.value

        // The spiral at angle θ, unwound by the animation's progress.
        fun radiusAt(theta: Float): Float = (r0 + (rMax - r0) * theta / thetaMax) * progress
        fun point(theta: Float): Offset {
            val r = radiusAt(theta)
            val a = theta - PI.toFloat() / 2f
            return Offset(cx + r * cos(a), cy + r * sin(a))
        }

        Canvas(Modifier.fillMaxSize()) {
            val path = Path()
            path.moveTo(cx, cy)
            val end = thetaMax * progress
            var th = 0f
            while (th <= end) {
                val pt = point(th)
                path.lineTo(pt.x, pt.y)
                th += 0.04f
            }
            drawPath(path, p.accent.copy(alpha = 0.55f), style = Stroke(width = 1.6.dp.toPx()))
            // A second, fainter thread half a turn behind: the weave.
            val path2 = Path()
            path2.moveTo(cx, cy)
            th = 0f
            while (th <= end) {
                val r = radiusAt(th) * 0.92f
                val a = th + PI.toFloat() / 2f
                path2.lineTo(cx + r * cos(a), cy + r * sin(a))
                th += 0.04f
            }
            drawPath(path2, p.accent2.copy(alpha = 0.35f), style = Stroke(width = 1.dp.toPx()))
            drawCircle(p.accent, 4.dp.toPx() * progress, Offset(cx, cy))
        }

        Text(
            "The Weave",
            color = p.accent,
            fontFamily = fonts.lore,
            fontSize = 34.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 28.dp)
                .alpha(progress),
        )

        val iconW = with(density) { 76.dp.toPx() }
        val iconH = with(density) { 80.dp.toPx() }
        apps.forEachIndexed { i, app ->
            key(app.key) {
                val pos = point(thetaMax * (i + 1) / n * progress)
                FolderApp(
                    app, p.text, fonts.lore, "The Weave", onOpen, onRemove,
                    Modifier
                        .offset { IntOffset((pos.x - iconW / 2).roundToInt(), (pos.y - iconH / 2).roundToInt()) }
                        .alpha(progress),
                )
            }
        }

        if (apps.isEmpty()) {
            DimText("No threads yet.", Modifier.align(Alignment.Center))
        }
        Text(
            "+ weave in an app",
            color = p.accent,
            fontFamily = fonts.lore,
            fontSize = 16.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp)
                .alpha(progress)
                .clickable(onClick = onAdd)
                .padding(8.dp),
        )
    }
}

// ---- The Multitude: a crowd gathers from every edge ---------------------------------

@Composable
private fun MultitudeGathering(
    apps: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onRemove: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val density = LocalDensity.current
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f * min(1f, t.value * 2f)))
            .pointerInput(Unit) { detectTapGestures { onClose() } }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val cols = 4
        val cellW = with(density) { 84.dp.toPx() }
        val cellH = with(density) { 92.dp.toPx() }
        val rows = ceil(apps.size / cols.toFloat()).toInt().coerceAtLeast(1)
        val gridW = cellW * cols
        val gridH = cellH * rows
        val left = (w - gridW) / 2f
        val top = max(with(density) { 150.dp.toPx() }, (h - gridH) / 2f)
        val far = sqrt(w * w + h * h)
        val iconW = with(density) { 76.dp.toPx() }

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 28.dp)
                .alpha(min(1f, t.value * 1.5f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("The Multitude", color = p.accent2, fontFamily = fonts.lore, fontSize = 34.sp)
            DimText(if (apps.size == 1) "1 world for your days off" else "${apps.size} worlds for your days off")
        }

        apps.forEachIndexed { i, app ->
            key(app.key) {
                val col = i % cols
                val row = i / cols
                val tx = left + col * cellW + (cellW - iconW) / 2f
                val ty = top + row * cellH
                // Each arrives from its own direction, a moment after the one before.
                val angle = i * 2.39996f
                val sx = w / 2f + far * cos(angle) - iconW / 2f
                val sy = h / 2f + far * sin(angle)
                val local = ((t.value * 1.6f) - i * 0.035f).coerceIn(0f, 1f)
                val e = easeOutBack(local)
                FolderApp(
                    app, p.text, fonts.lore, "The Multitude", onOpen, onRemove,
                    Modifier.offset {
                        IntOffset((sx + (tx - sx) * e).roundToInt(), (sy + (ty - sy) * e).roundToInt())
                    },
                )
            }
        }

        if (apps.isEmpty()) {
            DimText("No games found yet. Games join on their own when installed.", Modifier.align(Alignment.Center).padding(24.dp))
        }
        Text(
            "+ add a world",
            color = p.accent2,
            fontFamily = fonts.lore,
            fontSize = 16.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp)
                .clickable(onClick = onAdd)
                .padding(8.dp),
        )
    }
}

// ---- Across Polnen: a holo net, strands thrown out from the centre ----------------

/** One strand of the net: from the centre through two kinks to its end. */
private class Strand(val points: List<Offset>, val app: Int?)

@Composable
private fun PolnenNet(
    apps: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onRemove: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val density = LocalDensity.current
    val holo = p.holo
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val flicker by rememberInfiniteTransition(label = "net").animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(140), RepeatMode.Reverse),
        label = "flicker",
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f * min(1f, t.value * 2f)))
            .pointerInput(Unit) { detectTapGestures { onClose() } }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val cx = w / 2f
        val cy = h * 0.53f
        val margin = with(density) { 46.dp.toPx() }
        val rMax = min(w / 2f - margin, h * 0.30f)
        val strands = remember(apps.size, w, h) { weaveNet(apps.size, cx, cy, rMax) }
        val progress = t.value

        Canvas(Modifier.fillMaxSize()) {
            val line = holo.copy(alpha = 0.75f * flicker)
            val thin = holo.copy(alpha = 0.35f * flicker)
            val stroke = 1.4.dp.toPx()
            // Strands grow outwards first…
            for (s in strands) drawPartial(s.points, progress, line, if (s.app != null) stroke else stroke * 0.7f)
            // …then the uneven rings that make it a net.
            val ringAlpha = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
            if (ringAlpha > 0f) {
                for (k in 1..2) {
                    for (i in strands.indices) {
                        val a = strands[i].points[k]
                        val b = strands[(i + 1) % strands.size].points[k]
                        drawLine(thin.copy(alpha = thin.alpha * ringAlpha), a, b, stroke * 0.6f)
                    }
                }
            }
            for (s in strands) {
                for (k in 1 until s.points.size) {
                    if (progress >= k / 3f) drawCircle(holo.copy(alpha = flicker), 2.2.dp.toPx(), s.points[k])
                }
            }
            drawCircle(holo, (5.dp.toPx() + 2.dp.toPx() * flicker) * min(1f, progress * 3f), Offset(cx, cy))
        }

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 28.dp)
                .alpha(min(1f, progress * 1.5f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("ACROSS POLNEN", color = holo, fontFamily = fonts.tech, fontSize = 24.sp, letterSpacing = 4.sp)
            Text(
                if (apps.size == 1) "1 OPEN CHANNEL" else "${apps.size} OPEN CHANNELS",
                color = holo.copy(alpha = 0.65f),
                fontFamily = fonts.tech,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
            )
        }

        val iconW = with(density) { 76.dp.toPx() }
        val iconH = with(density) { 80.dp.toPx() }
        val appear = ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f)
        for (s in strands) {
            val index = s.app ?: continue
            if (index >= apps.size) continue
            val app = apps[index]
            val end = s.points.last()
            key(app.key) {
                FolderApp(
                    app, holo, fonts.tech, "Across Polnen", onOpen, onRemove,
                    Modifier
                        .offset { IntOffset((end.x - iconW / 2f).roundToInt(), (end.y - iconH / 2f).roundToInt()) }
                        .graphicsLayer {
                            alpha = appear
                            scaleX = 0.6f + 0.4f * appear
                            scaleY = 0.6f + 0.4f * appear
                        },
                    holo = holo,
                    flicker = flicker,
                )
            }
        }

        if (apps.isEmpty()) {
            Text("NO CHANNELS OPEN", color = holo, fontFamily = fonts.tech, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
        }
        Text(
            "+ OPEN A CHANNEL",
            color = holo,
            fontFamily = fonts.tech,
            fontSize = 12.sp,
            letterSpacing = 2.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp)
                .clickable(onClick = onAdd)
                .padding(8.dp),
        )
    }
}

/**
 * Throws the strands: one per app, plus a few loose ends so it reads as a net.
 * Angles and lengths are uneven on purpose, but always the same for the same number of apps.
 */
private fun weaveNet(appCount: Int, cx: Float, cy: Float, rMax: Float): List<Strand> {
    val rnd = java.util.Random(1345L + appCount)
    val loose = if (appCount == 0) 6 else 3
    val total = appCount + loose
    // Spread the app strands evenly among the loose ones.
    val appSlots = HashMap<Int, Int>()
    for (i in 0 until appCount) appSlots[(i * total) / appCount.coerceAtLeast(1)] = i
    val out = ArrayList<Strand>()
    val step = (2.0 * PI / total).toFloat()
    for (slot in 0 until total) {
        val app = appSlots[slot]
        val angle = slot * step - (PI / 2).toFloat() + (rnd.nextFloat() - 0.5f) * step * 0.55f
        val length = if (app != null) rMax * (0.78f + rnd.nextFloat() * 0.22f) else rMax * (0.38f + rnd.nextFloat() * 0.25f)
        val dirX = cos(angle)
        val dirY = sin(angle)
        val points = ArrayList<Offset>()
        points += Offset(cx, cy)
        for (k in 1..3) {
            val along = length * k / 3f
            // Kinks wander sideways a little; the end sits exactly on the strand.
            val wander = if (k == 3) 0f else (rnd.nextFloat() - 0.5f) * length * 0.22f
            points += Offset(cx + dirX * along - dirY * wander, cy + dirY * along + dirX * wander)
        }
        out += Strand(points, app)
    }
    return out
}

/** Draws a polyline up to [fraction] of its segments. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPartial(points: List<Offset>, fraction: Float, color: Color, width: Float) {
    val segments = points.size - 1
    val reach = fraction * segments
    for (i in 0 until segments) {
        val f = (reach - i).coerceIn(0f, 1f)
        if (f <= 0f) break
        val a = points[i]
        val b = points[i + 1]
        drawLine(color, a, Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f), width)
    }
}

private fun easeOutBack(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val u = x - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}
