package com.elthydron.launcher.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.Levels
import com.elthydron.launcher.data.VyrStore
import com.elthydron.launcher.elth.Body
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import java.time.LocalDate
import java.util.Locale

/** The journey you're walking. Distance is a placeholder until it's measured on the Azgaar map. */
private const val JOURNEY_FROM = "Kur-Taulë"
private const val JOURNEY_TO = "Numbë"
private const val JOURNEY_MILES = 60.0

/** The hero's sheet: level and XP, last night's Long Rest, and the journey on foot. */
@Composable
fun HeroScreen(act: MainActivity) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val ctx = LocalContext.current
    val h = act.vyr.hero
    val name = act.vault.state.heroName
    val level = Levels.of(h.xp)
    val todayKey = LocalDate.now().toString()
    val stepsToday = h.stepsByDay[todayKey] ?: 0
    val askSteps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { act.refresh() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(name, color = p.accent, fontFamily = fonts.lore, fontSize = 40.sp)
        Text("Level ${level.level}", color = p.text, fontFamily = fonts.lore, fontSize = 22.sp)
        Spacer(Modifier.height(10.dp))
        Bar(level.into.toFloat() / level.needed, p.accent2)
        Spacer(Modifier.height(4.dp))
        DimText("${level.into} / ${level.needed} XP to level ${level.level + 1}  ·  ${h.xp} XP in all")

        // ---- Long rest -------------------------------------------------------------
        SectionLabel("Long rest")
        Column(Modifier.fillMaxWidth().glass().padding(14.dp)) {
            val last = h.rests.firstOrNull()
            when {
                h.sleepStart > 0L -> {
                    Text("Camp is made. Resting since ${hhmm(h.sleepStart)}…", color = p.text, fontFamily = FontFamily.Default)
                }
                last != null -> {
                    val hp = (last.minutes * 100 / (8 * 60)).coerceIn(0, 100)
                    Text(
                        "${last.minutes / 60}h ${last.minutes % 60}m · " + if (last.day == todayKey) "last night" else last.day,
                        color = p.text,
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Default,
                    )
                    Spacer(Modifier.height(8.dp))
                    Bar(hp / 100f, if (hp >= 85) p.accent else p.accent2)
                    Spacer(Modifier.height(4.dp))
                    DimText(if (hp >= 85) "HP $hp% · fully rested" else "HP $hp%")
                }
                else -> {
                    DimText("No rest recorded yet. When Sleep as Android stops tracking, the night lands here.")
                }
            }
            if (h.sleepStart == 0L) {
                TextButton(onClick = {
                    if (!Body.makeCamp(ctx)) act.toast("Sleep as Android isn't installed")
                }) { Text("Make camp (start sleep tracking)", color = p.accent) }
            }
        }

        // ---- The journey -----------------------------------------------------------
        SectionLabel("The journey")
        Column(Modifier.fillMaxWidth().glass().padding(14.dp)) {
            val miles = h.journeySteps.toDouble() / VyrStore.STEPS_PER_MILE
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(JOURNEY_FROM, color = p.text, fontFamily = fonts.lore, fontSize = 20.sp)
                Text("  →  ", color = p.textDim, fontFamily = FontFamily.Default)
                Text(JOURNEY_TO, color = p.text, fontFamily = fonts.lore, fontSize = 20.sp)
            }
            Spacer(Modifier.height(8.dp))
            Bar((miles / JOURNEY_MILES).toFloat(), p.accent)
            Spacer(Modifier.height(4.dp))
            if (miles >= JOURNEY_MILES) {
                DimText("You've reached $JOURNEY_TO. ${fmt(miles)} miles walked.")
            } else {
                DimText("${fmt(miles)} of ${JOURNEY_MILES.toInt()} miles")
            }
            Spacer(Modifier.height(6.dp))
            if (!act.stepsAllowed) {
                TextButton(onClick = { askSteps.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) {
                    Text("Count my steps", color = p.accent)
                }
            } else {
                Text(
                    "Today: $stepsToday steps · ${fmt(stepsToday.toDouble() / VyrStore.STEPS_PER_MILE)} miles",
                    color = p.text,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Default,
                )
            }
        }

        // ---- This week -------------------------------------------------------------
        SectionLabel("This week")
        val weekAgo = System.currentTimeMillis() - 7L * VyrStore.DAY
        val questsDone = act.vyr.quests.count { it.done && it.doneAt > weekAgo }
        val weekStart = LocalDate.now().minusDays(6).toString()
        val weekSteps = h.stepsByDay.filterKeys { it >= weekStart }.values.sum()
        val rests = h.rests.count { it.day >= weekStart }
        Column(Modifier.fillMaxWidth().glass().padding(14.dp)) {
            WeekRow("Quests done", "$questsDone")
            WeekRow("Steps", "$weekSteps")
            WeekRow("Nights recorded", "$rests")
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun WeekRow(label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = p.textDim, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
        Text(value, color = p.text, fontFamily = FontFamily.Default)
    }
}

private fun fmt(x: Double) = String.format(Locale.UK, "%.1f", x)
