package com.elthydron.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.Rest
import com.elthydron.launcher.data.VyrStore
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

/** One line of the logs, grouped under its week. */
private sealed class LogLine {
    data class Week(val monday: LocalDate, val count: Int, val avgMinutes: Int) : LogLine()
    data class Entry(val rest: Rest) : LogLine()
}

/**
 * The Moonwake Logs: every rest for the last three months, newest first, so you can see your
 * schedule. Each night is drawn on a strip from 18:00 to 18:00, which fits both your shifts.
 */
@Composable
fun MoonwakeLogsOverlay(act: MainActivity, onClose: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val rests = act.vyr.hero.rests
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()

    val lines = remember(rests) {
        val out = ArrayList<LogLine>()
        val byWeek = rests.groupBy { restDate(it, zone).with(DayOfWeek.MONDAY) }
        for (monday in byWeek.keys.sortedDescending()) {
            val week = byWeek.getValue(monday)
            out += LogLine.Week(monday, week.size, week.map { it.minutes }.average().toInt())
            week.forEach { out += LogLine.Entry(it) }
        }
        out
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f))
            .blockTouches()
    ) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            item {
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Moonwake Logs",
                        color = p.accent,
                        fontFamily = fonts.lore,
                        fontSize = 32.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "✕",
                        color = p.textDim,
                        fontFamily = FontFamily.Default,
                        fontSize = 22.sp,
                        modifier = Modifier.clickable(onClick = onClose).padding(10.dp),
                    )
                }
                DimText("Every rest from the last three months. Hold one to strike it out.")
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().glass().padding(14.dp)) {
                    Summary("Last 7 days", rests.filter { inLast(it, 7, now, zone) })
                    Spacer(Modifier.height(6.dp))
                    Summary("Last 30 days", rests.filter { inLast(it, 30, now, zone) })
                    Spacer(Modifier.height(6.dp))
                    Summary("Last 3 months", rests)
                }
                Spacer(Modifier.height(8.dp))
            }

            if (rests.isEmpty()) {
                item {
                    DimText(
                        "Nothing logged yet. Make camp when you lie down, or touch Dreamvow when you wake.",
                        Modifier.padding(vertical = 20.dp),
                    )
                }
            }

            items(lines) { line ->
                when (line) {
                    is LogLine.Week -> {
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                            Text(
                                "Week of ${line.monday.format(dayFormat)}",
                                color = p.accent2,
                                fontFamily = fonts.lore,
                                fontSize = 18.sp,
                                modifier = Modifier.weight(1f),
                            )
                            DimText("${line.count} · avg ${hm(line.avgMinutes)}")
                        }
                        StripScale()
                    }
                    is LogLine.Entry -> LogEntry(act, line.rest, zone)
                }
            }
            item { Spacer(Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun Summary(label: String, rests: List<Rest>) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = p.text, fontFamily = FontFamily.Default, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (rests.isEmpty()) {
            DimText("—")
        } else {
            val avg = rests.map { it.minutes }.average().toInt()
            val blessed = rests.count { it.minutes in (8 * 60)..(16 * 60) }
            DimText("${rests.size} rests · avg ${hm(avg)}" + if (blessed > 0) " · ✦ $blessed" else "")
        }
    }
}

/** The hours above each week's strips. */
@Composable
private fun StripScale() {
    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        val labels = listOf("18", "00", "06", "12", "18")
        for ((i, label) in labels.withIndex()) {
            DimText(label)
            if (i < labels.size - 1) Spacer(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogEntry(act: MainActivity, rest: Rest, zone: ZoneId) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    var menu by remember { mutableStateOf(false) }
    val counted = rest.minutes <= 16 * 60
    val xp = if (counted) VyrStore.restXp(rest.minutes) else 0
    val blessed = counted && rest.minutes >= 8 * 60
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .glass()
                .combinedClickable(onClick = {}, onLongClick = { menu = true })
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    restDate(rest, zone).format(dayFormat),
                    color = p.text,
                    fontFamily = fonts.lore,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    when {
                        blessed -> "+$xp ✦"
                        xp > 0 -> "+$xp"
                        else -> "—"
                    },
                    color = if (xp > 0) p.accent else p.textDim,
                    fontFamily = FontFamily.Default,
                    fontSize = 14.sp,
                    textAlign = TextAlign.End,
                )
            }
            val times = if (rest.end > 0L) "${hhmm(rest.start)} → ${hhmm(rest.end)} · " else ""
            val how = when (rest.source) {
                "camp" -> " · camp"
                "dreamvow" -> " · Dreamvow"
                "saa" -> " · Sleep as Android"
                else -> ""
            }
            val topped = when (rest.topUps) {
                0 -> ""
                1 -> " · topped up"
                else -> " · topped up ×${rest.topUps}"
            }
            DimText(times + hm(rest.minutes) + " slept" + how + topped)
            if (rest.end > 0L) {
                Spacer(Modifier.height(5.dp))
                NightStrip(rest, zone, if (blessed) p.accent else p.accent2, p.textDim)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Strike from the logs") }, onClick = {
                menu = false
                act.vyr.strikeRest(rest)
            })
        }
    }
}

/** A day from 18:00 to 18:00, with the rest drawn on it. */
@Composable
private fun NightStrip(rest: Rest, zone: ZoneId, color: Color, track: Color) {
    val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(rest.end), zone)
    val anchorDate = if (end.hour >= 18) end.toLocalDate() else end.toLocalDate().minusDays(1)
    val anchor = anchorDate.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
    val span = 24 * 60 * 60 * 1000f
    val a = ((rest.start - anchor) / span).coerceIn(0f, 1f)
    val b = ((rest.end - anchor) / span).coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track.copy(alpha = 0.18f), cornerRadius = r)
        for (q in 1..3) {
            val x = size.width * q / 4f
            drawLine(track.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        }
        if (b > a) {
            drawRoundRect(
                color,
                topLeft = Offset(size.width * a, 0f),
                size = Size(size.width * (b - a), size.height),
                cornerRadius = r,
            )
        }
    }
}

/** The day a rest belongs to: the date you woke. */
private fun restDate(rest: Rest, zone: ZoneId): LocalDate =
    if (rest.end > 0L) {
        Instant.ofEpochMilli(rest.end).atZone(zone).toLocalDate()
    } else {
        try {
            LocalDate.parse(rest.day)
        } catch (e: Exception) {
            LocalDate.now()
        }
    }

private fun inLast(rest: Rest, days: Long, now: Long, zone: ZoneId): Boolean {
    val since = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minus(days - 1, ChronoUnit.DAYS)
    return !restDate(rest, zone).isBefore(since)
}

private fun hm(minutes: Int): String = "${minutes / 60}h ${minutes % 60}m"
