package com.elthydron.launcher.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.Quest
import com.elthydron.launcher.data.Raven
import com.elthydron.launcher.data.RavenTier
import com.elthydron.launcher.data.RuleAction
import com.elthydron.launcher.elth.CalendarReader
import com.elthydron.launcher.elth.DayEvent
import com.elthydron.launcher.elth.RavenListener
import com.elthydron.launcher.elth.Reminders
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private enum class Kind(val label: String, val hint: String) {
    QUEST("Quest", "Check the window boards"),
    REMINDER("Reminder", "Call Catarina at 18:30"),
    NOTE("Note → Keep", "Idea for the Moonwake's log…"),
}

/** Vyr's ledger: today, quests, reminders and ravens. Tell him things in the box at the bottom. */
@Composable
fun VyrScreen(act: MainActivity) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val vyr = act.vyr
    var rulesOpen by remember { mutableStateOf(false) }
    var showAside by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val openQuests = vyr.quests.filter { !it.done }.sortedBy { it.created }
    val reminders = vyr.reminders.filter { !it.fired }
    val worth = vyr.ravens.filter { it.tier != RavenTier.ASIDE }
        .sortedWith(compareBy<Raven>({ it.tier != RavenTier.TOP }, { -it.posted }))
    val aside = vyr.ravens.filter { it.tier == RavenTier.ASIDE }
    val needsSetup = !act.calendarAllowed || !act.ravensEnabled || !act.stepsAllowed || !act.batteryFree

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                Text("Vyr's ledger", color = p.accent, fontFamily = fonts.lore, fontSize = 32.sp)
                DimText(today.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK) + ", " +
                    com.elthydron.launcher.elth.ElthCalendar.format(today).substringAfter(" · "))
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            ) {
                if (needsSetup) {
                    item { WakingVyr(act, Modifier.padding(top = 14.dp).glass().padding(14.dp), compact = true) }
                }

                item { SectionLabel("Today") }
                if (!act.calendarAllowed) {
                    item { DimText("Vyr can't see your calendar yet.") }
                } else if (act.events.isEmpty()) {
                    item { DimText("Nothing on the calendar today or tomorrow.") }
                }
                items(act.events, key = { "e${it.id}_${it.day}_${it.begin}" }) { e -> EventRow(act, e, today) }

                item { SectionLabel("Quests") }
                if (openQuests.isEmpty()) item { DimText("No open quests. Give Vyr one below.") }
                items(openQuests, key = { "q${it.id}" }) { q -> QuestRow(act, q) }

                if (reminders.isNotEmpty()) {
                    item { SectionLabel("Reminders") }
                    items(reminders, key = { "r${it.id}" }) { r ->
                        LongPressRow(
                            onLongPressLabel = "Forget this reminder",
                            onLongPressAction = { act.deleteReminder(r.id) },
                        ) {
                            Text(r.text, color = p.text, fontSize = 15.sp, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
                            Pill(whenLabel(r.at), p.accent2)
                        }
                    }
                }

                item {
                    SectionLabel("Ravens") {
                        TextButton(onClick = { rulesOpen = true }) { Text("Rules", color = p.accent2) }
                    }
                }
                if (!act.ravensEnabled) {
                    item {
                        Column {
                            DimText("Vyr reads Gmail and Proton notifications to find the emails that matter. He needs your leave first.")
                            TextButton(onClick = { act.openNotificationAccess() }) { Text("Give Vyr access", color = p.accent) }
                        }
                    }
                } else if (worth.isEmpty()) {
                    item { DimText("No ravens worth reading.") }
                }
                items(worth.take(15), key = { "v${it.key}" }) { r -> RavenRow(act, r) }
                if (aside.isNotEmpty()) {
                    item {
                        Text(
                            if (showAside) "Hide the ${aside.size} set aside" else "${aside.size} set aside by your rules",
                            color = p.textDim,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Default,
                            modifier = Modifier.clickable { showAside = !showAside }.padding(vertical = 8.dp),
                        )
                    }
                    if (showAside) items(aside.take(30), key = { "a${it.key}" }) { r -> RavenRow(act, r) }
                }
            }
            Composer(act)
        }
        if (rulesOpen) {
            BackHandler { rulesOpen = false }
            RulesSheet(act, onClose = { rulesOpen = false })
        }
    }
}

private fun whenLabel(at: Long): String {
    val date = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (date) {
        today -> hhmm(at)
        today.plusDays(1) -> "tomorrow ${hhmm(at)}"
        else -> "${date.dayOfMonth}/${date.monthValue} ${hhmm(at)}"
    }
}

@Composable
private fun EventRow(act: MainActivity, e: DayEvent, today: LocalDate) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable { CalendarReader.open(act, e) }.padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                e.allDay -> "all day"
                else -> hhmm(e.begin)
            },
            color = p.accent2,
            fontSize = 13.sp,
            fontFamily = FontFamily.Default,
            modifier = Modifier.width(64.dp),
        )
        Text(e.title, color = p.text, fontSize = 15.sp, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (e.day != today) Pill("tomorrow", p.textDim)
    }
}

@Composable
private fun QuestRow(act: MainActivity, q: Quest) {
    val p = LocalPalette.current
    LongPressRow(
        onLongPressLabel = "Abandon this quest",
        onLongPressAction = { act.vyr.deleteQuest(q.id) },
        onClick = {
            act.vyr.completeQuest(q.id)
            act.toast("Quest done · +${q.xp} XP")
        },
    ) {
        Text("◻", color = p.accent, fontSize = 18.sp, fontFamily = FontFamily.Default, modifier = Modifier.padding(end = 10.dp))
        Text(q.title, color = p.text, fontSize = 15.sp, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
        Pill("+${q.xp} XP", p.accent2)
    }
}

@Composable
private fun RavenRow(act: MainActivity, r: Raven) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable { RavenListener.open(act, r) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.sender,
                    color = if (r.tier == RavenTier.ASIDE) p.textDim else p.text,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Default,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                if (r.tier == RavenTier.TOP) Pill("top", p.accent)
                Spacer(Modifier.width(6.dp))
                DimText("${RavenListener.MAIL_APPS[r.pkg] ?: ""} · ${whenLabel(r.posted)}")
            }
            Text(r.subject, color = p.text, fontSize = 14.sp, fontFamily = FontFamily.Default, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (r.preview.isNotEmpty()) {
                Text(r.preview, color = p.textDim, fontSize = 13.sp, fontFamily = FontFamily.Default, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            "✕",
            color = p.textDim,
            fontFamily = FontFamily.Default,
            modifier = Modifier.clickable { act.vyr.dismissRaven(r.key) }.padding(start = 10.dp, top = 2.dp),
        )
    }
}

/** A row with a long-press menu holding one action. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LongPressRow(
    onLongPressLabel: String,
    onLongPressAction: () -> Unit,
    onClick: () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = { menu = true })
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(onLongPressLabel) }, onClick = {
                menu = false
                onLongPressAction()
            })
        }
    }
}

/** The box at the bottom: tell Vyr a quest, a reminder, or a note for Keep. */
@Composable
private fun Composer(act: MainActivity) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(Kind.QUEST) }
    var text by remember { mutableStateOf("") }

    fun submit() {
        val t = text.trim()
        if (t.isEmpty()) return
        when (kind) {
            Kind.QUEST -> act.vyr.addQuest(t)
            Kind.NOTE -> act.noteToKeep(t)
            Kind.REMINDER -> {
                val (what, at) = Reminders.parse(t)
                if (at != null) {
                    act.addReminder(what, at)
                    act.toast("Vyr will remind you · ${whenLabel(at)}")
                } else {
                    val now = LocalDateTime.now()
                    TimePickerDialog(
                        ctx,
                        { _, hour, minute ->
                            var pickedTime = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                            if (pickedTime.isBefore(LocalDateTime.now())) pickedTime = pickedTime.plusDays(1)
                            val millis = pickedTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            act.addReminder(what, millis)
                            act.toast("Vyr will remind you · ${whenLabel(millis)}")
                        },
                        (now.hour + 1) % 24,
                        0,
                        DateFormat.is24HourFormat(ctx),
                    ).show()
                }
            }
        }
        text = ""
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(p.surfaceSolid.copy(alpha = 0.94f))
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row {
            for (k in Kind.values()) Chip(k.label, kind == k) { kind = k }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(kind.hint, fontFamily = FontFamily.Default, maxLines = 1) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            TextButton(onClick = { submit() }) { Text("Tell Vyr", color = p.accent) }
        }
    }
}

/** Your rules for ravens: who goes on top, what gets set aside. */
@Composable
private fun RulesSheet(act: MainActivity, onClose: () -> Unit) {
    val p = LocalPalette.current
    var from by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var repliesOnly by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bgTop)
            .blockTouches()
            .statusBarsPadding()
            .imePadding()
    ) {
        OverlayHeader("Rules for ravens", onClose)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            DimText("The first rule that fits an email decides where it goes.")
            Spacer(Modifier.height(8.dp))
            for (r in act.vyr.rules) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val what = buildList {
                        if (r.from.isNotBlank()) add("from “${r.from}”")
                        if (r.subject.isNotBlank()) add("subject has “${r.subject}”")
                        if (r.repliesOnly) add("replies only")
                    }.joinToString(" · ")
                    Column(Modifier.weight(1f)) {
                        Text(what, color = p.text, fontSize = 15.sp, fontFamily = FontFamily.Default)
                        Pill(if (r.action == RuleAction.TOP) "→ top" else "→ set aside", if (r.action == RuleAction.TOP) p.accent else p.textDim)
                    }
                    TextButton(onClick = { act.vyr.deleteRule(r.id) }) { Text("✕", color = p.textDim) }
                }
            }

            SectionLabel("New rule")
            OutlinedTextField(
                value = from, onValueChange = { from = it }, singleLine = true,
                label = { Text("From (name contains)", fontFamily = FontFamily.Default) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = subject, onValueChange = { subject = it }, singleLine = true,
                label = { Text("Subject contains", fontFamily = FontFamily.Default) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Replies only", color = p.text, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
                Switch(checked = repliesOnly, onCheckedChange = { repliesOnly = it })
            }
            Row {
                TextButton(onClick = {
                    if (from.isNotBlank() || subject.isNotBlank()) {
                        act.vyr.addRule(from, subject, repliesOnly, RuleAction.TOP)
                        from = ""; subject = ""; repliesOnly = false
                    }
                }) { Text("Put on top", color = p.accent) }
                TextButton(onClick = {
                    if (from.isNotBlank() || subject.isNotBlank()) {
                        act.vyr.addRule(from, subject, repliesOnly, RuleAction.ASIDE)
                        from = ""; subject = ""; repliesOnly = false
                    }
                }) { Text("Set aside", color = p.textDim) }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** The permissions Vyr needs, each with its button. Shown on his page until done, and in Settings. */
@Composable
fun WakingVyr(act: MainActivity, modifier: Modifier = Modifier, compact: Boolean = false) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { act.refresh() }
    val askSteps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { act.refresh() }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { act.refresh() }

    Column(modifier) {
        if (compact) {
            Text("Waking Vyr", color = p.accent, fontFamily = fonts.lore, fontSize = 20.sp)
            DimText("A few permissions and he's fully awake. Each is one tap.")
            Spacer(Modifier.height(6.dp))
        }
        PermissionRow("Your calendar", act.calendarAllowed) { askCalendar.launch(Manifest.permission.READ_CALENDAR) }
        PermissionRow("Mail notifications (ravens)", act.ravensEnabled) { act.openNotificationAccess() }
        if (Build.VERSION.SDK_INT >= 29) {
            PermissionRow("Steps (the journey)", act.stepsAllowed) { askSteps.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            PermissionRow("Reminder notifications", false) { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        PermissionRow("No battery limits", act.batteryFree) { act.requestBatteryFreedom() }
        PermissionRow("Autostart (JOYUI)", null) { act.openAutostart() }
    }
}

@Composable
private fun PermissionRow(label: String, done: Boolean?, onAsk: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, fontSize = 14.sp, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
        if (done == true) {
            Text("✓", color = p.accent, fontSize = 16.sp, fontFamily = FontFamily.Default, modifier = Modifier.padding(12.dp))
        } else {
            TextButton(onClick = onAsk) { Text(if (done == null) "Open" else "Allow", color = p.accent) }
        }
    }
}
