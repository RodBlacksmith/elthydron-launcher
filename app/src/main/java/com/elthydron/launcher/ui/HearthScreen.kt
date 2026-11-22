package com.elthydron.launcher.ui

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.format.DateFormat
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.data.ClockSpot
import com.elthydron.launcher.data.RavenTier
import com.elthydron.launcher.elth.ElthCalendar
import com.elthydron.launcher.elth.FaceScan
import com.elthydron.launcher.ui.theme.LabelShadow
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Home. Your picture with the clock over it (placed where it covers no faces),
 * Vyr's briefing, and your paths. Swipe up for the Archive, down for notifications,
 * long-press anywhere empty for settings.
 */
@Composable
fun HearthScreen(
    act: MainActivity,
    onOpenArchive: () -> Unit,
    onOpenVyr: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddPath: () -> Unit,
) {
    val p = LocalPalette.current
    val vault = act.vault.state
    val density = LocalDensity.current

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                val threshold = 64.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -threshold) onOpenArchive()
                        else if (total > threshold) act.expandNotifications()
                    },
                    onDragCancel = { total = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    total += dragAmount
                }
            }
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenSettings() }) }
    ) {
        val frameHeight = maxHeight * 0.52f
        val frameWidth = maxWidth
        val picture = vault.hearthPicture
        val drawable by produceState<Drawable?>(initialValue = null, picture) {
            value = if (picture.isEmpty()) null else withContext(Dispatchers.IO) { loadPicture(picture) }
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(frameHeight)) {
                val clockHeight = 128.dp
                val topInset = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
                val frameWpx = with(density) { frameWidth.toPx() }
                val frameHpx = with(density) { frameHeight.toPx() }
                val d = drawable
                // The picture keeps (about) its own size: never cropped, never blown up to fill the screen.
                val pic: PicRect? = if (d == null) null else fitPicture(
                    d.intrinsicWidth, d.intrinsicHeight, frameWpx, frameHpx,
                    topY = with(density) { (topInset + 20.dp).toPx() },
                    bottomGap = with(density) { 28.dp.toPx() },
                )
                if (d != null && pic != null) {
                    val shape = RoundedCornerShape(20.dp)
                    AnimatedPicture(
                        d,
                        Modifier
                            .offset { IntOffset(pic.left.roundToInt(), pic.top.roundToInt()) }
                            .size(with(density) { pic.width.toDp() }, with(density) { pic.height.toDp() })
                            .clip(shape)
                            .border(1.dp, p.accent.copy(alpha = 0.5f), shape),
                    )
                }
                val clockHpx = with(density) { clockHeight.toPx() }
                val minY = with(density) { (topInset + 4.dp).toPx() }
                val maxY = frameHpx - clockHpx
                val yPx: Float = if (pic == null) {
                    with(density) { ((frameHeight - clockHeight) / 2 + topInset / 2).toPx() }
                } else {
                    val spot = if (vault.clockSpot != ClockSpot.AUTO) vault.clockSpot
                    else chooseClockSpot(act.hearthScan, pic, clockHpx, frameWpx, minY, maxY)
                    clockY(spot, pic, clockHpx, minY, maxY)
                }
                Clock(
                    Modifier
                        .fillMaxWidth()
                        .height(clockHeight)
                        .offset { IntOffset(0, yPx.roundToInt()) }
                )
                if (picture.isEmpty()) {
                    DimText(
                        "Long-press to choose a Hearth picture",
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                    )
                }
            }

            Briefing(act, onOpenVyr, Modifier.padding(horizontal = 20.dp))

            Paths(act, onAddPath, Modifier.padding(horizontal = 28.dp, vertical = 10.dp))

            Spacer(Modifier.weight(1f))
            Text(
                "︿  the Archive",
                color = p.textDim,
                fontSize = 12.sp,
                fontFamily = FontFamily.Default,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenArchive)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp, top = 6.dp),
            )
        }
    }
}

@Composable
private fun Clock(modifier: Modifier) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val wait = (60 - now.second) * 1000L - now.nano / 1_000_000L + 50L
            delay(wait.coerceAtLeast(500L))
        }
    }
    val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm"
    val shadowed = LocalTextStyle.current.copy(shadow = LabelShadow)
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            now.format(DateTimeFormatter.ofPattern(pattern)),
            color = p.accent,
            fontSize = 76.sp,
            fontFamily = fonts.lore,
            maxLines = 1,
            style = shadowed,
        )
        Text(
            ElthCalendar.format(now.toLocalDate()),
            color = p.text,
            fontSize = 15.sp,
            fontFamily = fonts.lore,
            maxLines = 1,
            style = shadowed,
        )
    }
}

/** Where the Hearth picture sits in its frame, in pixels. */
private class PicRect(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * The picture at its own pixel size, shrunk only if it's wider than about two-thirds of the
 * screen or taller than the frame, and grown only if it would be tiny.
 */
private fun fitPicture(w0: Int, h0: Int, frameW: Float, frameH: Float, topY: Float, bottomGap: Float): PicRect? {
    if (w0 <= 0 || h0 <= 0) return null
    val maxW = frameW * 0.66f
    val maxH = (frameH - topY - bottomGap).coerceAtLeast(1f)
    val minW = frameW * 0.42f
    var scale = minOf(1f, maxW / w0, maxH / h0)
    if (w0 * scale < minW) scale = minOf(minW / w0, maxH / h0)
    val w = w0 * scale
    val h = h0 * scale
    return PicRect((frameW - w) / 2f, topY + (frameH - topY - bottomGap - h) / 2f, w, h)
}

/** The clock overlaps the picture's top edge, its bottom edge, or sits across its middle. */
private fun clockY(spot: ClockSpot, pic: PicRect, clockH: Float, minY: Float, maxY: Float): Float {
    val y = when (spot) {
        ClockSpot.TOP -> pic.top - clockH * 0.40f
        ClockSpot.MIDDLE -> pic.top + (pic.height - clockH) / 2f
        else -> pic.top + pic.height - clockH * 0.60f
    }
    return y.coerceIn(minY, maxOf(minY, maxY))
}

/**
 * Picks the clock's place over the picture: bottom edge, top edge or middle, whichever covers
 * no face (or the least of one, if every place covers someone).
 */
private fun chooseClockSpot(scan: FaceScan?, pic: PicRect, clockH: Float, frameW: Float, minY: Float, maxY: Float): ClockSpot {
    if (scan == null || scan.spots.isEmpty()) return ClockSpot.BOTTOM
    val clockLeft = frameW * 0.18f
    val clockRight = frameW * 0.82f
    var best = ClockSpot.BOTTOM
    var bestCover = Float.MAX_VALUE
    for (slot in listOf(ClockSpot.BOTTOM, ClockSpot.TOP, ClockSpot.MIDDLE)) {
        val top = clockY(slot, pic, clockH, minY, maxY)
        val bottom = top + clockH
        var cover = 0f
        for (f in scan.spots) {
            val cx = pic.left + f.x * pic.width
            val cy = pic.top + f.y * pic.height
            val r = f.radius * pic.width
            val overlapX = minOf(clockRight, cx + r) - maxOf(clockLeft, cx - r)
            val overlapY = minOf(bottom, cy + r) - maxOf(top, cy - r)
            if (overlapX > 0f && overlapY > 0f) cover += overlapX * overlapY
        }
        if (cover == 0f) return slot
        if (cover < bestCover) {
            bestCover = cover
            best = slot
        }
    }
    return best
}

/** The Hearth picture. GIFs play. */
@Composable
private fun AnimatedPicture(d: Drawable, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, 20f * view.resources.displayMetrics.density)
                    }
                }
            }
        },
        modifier = modifier,
        update = { iv ->
            if (iv.drawable !== d) {
                iv.setImageDrawable(d)
                if (Build.VERSION.SDK_INT >= 28 && d is AnimatedImageDrawable) d.start()
            }
        },
    )
}

private fun loadPicture(path: String): Drawable? = try {
    val file = File(path)
    when {
        !file.exists() -> null
        Build.VERSION.SDK_INT >= 28 -> ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 1600) decoder.setTargetSampleSize(longest / 1600 + 1)
        }
        else -> BitmapFactory.decodeFile(path)?.let { BitmapDrawable(Resources.getSystem(), it) }
    }
} catch (e: Exception) {
    null
}

/** Vyr's few lines on the Hearth. Tap to open his ledger. */
@Composable
private fun Briefing(act: MainActivity, onOpenVyr: () -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val vyr = act.vyr
    val name = act.vault.state.heroName
    val hour = LocalDateTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "Good morning, $name."
        in 12..18 -> "Good afternoon, $name."
        in 19..23 -> "Good evening, $name."
        else -> "The night is deep, $name."
    }
    val lines = ArrayList<String>()
    val today = LocalDate.now()
    val next = act.events.firstOrNull()
    if (next != null) {
        val whenText = when {
            next.allDay && next.day == today -> "Today"
            next.allDay -> "Tomorrow"
            next.day == today -> "Next · ${hhmm(next.begin)}"
            else -> "Tomorrow · ${hhmm(next.begin)}"
        }
        lines += "$whenText — ${next.title}"
    }
    val open = vyr.quests.count { !it.done }
    if (open > 0) lines += if (open == 1) "1 quest open" else "$open quests open"
    val top = vyr.ravens.firstOrNull { it.tier == RavenTier.TOP }
    val worth = vyr.ravens.count { it.tier != RavenTier.ASIDE }
    when {
        top != null -> lines += "${top.sender} wrote: ${top.subject}"
        worth > 0 -> lines += if (worth == 1) "1 raven worth reading" else "$worth ravens worth reading"
    }
    val alarm = act.nextAlarm
    if (alarm != null && alarm - System.currentTimeMillis() < 24L * 60 * 60 * 1000) lines += "Alarm ${hhmm(alarm)}"
    if (lines.isEmpty()) lines += "Nothing waits for you. Rest, or set a quest."

    Column(
        modifier
            .fillMaxWidth()
            .glass()
            .clickable(onClick = onOpenVyr)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(greeting, color = p.accent, fontFamily = fonts.lore, fontSize = 20.sp)
        Spacer(Modifier.height(4.dp))
        for (line in lines) {
            Text(
                line,
                color = p.text,
                fontSize = 14.sp,
                fontFamily = FontFamily.Default,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 1.dp),
            )
        }
    }
}

/** Your five paths: apps as plain names. Long-press one to remove it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Paths(act: MainActivity, onAddPath: () -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val entries: List<AppEntry> = act.vault.state.paths.mapNotNull { act.apps.find(it) }
    Column(modifier.fillMaxWidth()) {
        for (app in entries.take(7)) key(app.key) {
            var menu by remember { mutableStateOf(false) }
            Box {
                Text(
                    app.label,
                    color = p.text,
                    fontSize = 26.sp,
                    fontFamily = fonts.lore,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = LabelShadow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { act.launch(app) }, onLongClick = { menu = true })
                        .padding(vertical = 5.dp),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Remove from the Hearth") },
                        onClick = {
                            menu = false
                            act.vault.removePath(app.key)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("App info") },
                        onClick = {
                            menu = false
                            act.apps.appInfo(app)
                        },
                    )
                }
            }
        }
        if (entries.size < 5 && act.apps.loaded) {
            Text(
                "+ add a path",
                color = p.textDim,
                fontSize = 15.sp,
                fontFamily = fonts.lore,
                modifier = Modifier.clickable(onClick = onAddPath).padding(vertical = 6.dp),
            )
        }
    }
}
