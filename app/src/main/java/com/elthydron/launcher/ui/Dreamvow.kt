package com.elthydron.launcher.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.VyrStore
import com.elthydron.launcher.elth.Totem
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The Dreamvow: for the nights you passed out before making camp. It reads when the phone was
 * last really used, and asks whether that untouched stretch was your rest.
 */
@Composable
fun DreamvowDialog(act: MainActivity, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    var stretches by remember { mutableStateOf<List<Totem.Stretch>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    val access = act.totemAccess

    LaunchedEffect(access) {
        if (access) {
            stretches = withContext(Dispatchers.IO) {
                try {
                    Totem.untouched(ctx).filterNot { act.vyr.overlapsLogged(it.from, it.to) }
                } catch (e: Exception) {
                    emptyList()
                }
            }
        }
    }

    when {
        !access -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text("The totem needs Usage access") },
            text = {
                Text(
                    "To find when you last touched your phone, Elthydron needs Usage access. " +
                        "It reads only when the screen was in use, never what you did with it.\n\n" +
                        "Find Elthydron Launcher in the list and turn it on, then come back and touch Dreamvow again."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Totem.openAccessSettings(ctx)
                    onDone()
                }) { Text("Open settings", color = p.accent) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text("Not now", color = p.textDim) } },
        )

        stretches == null -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text("Reading the totem…") },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = p.textDim) } },
        )

        stretches!!.isEmpty() -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text("No rest in the totem") },
            text = {
                Text(
                    "In the last day the phone was never left alone for 30 minutes or more, " +
                        "or that rest is already in the Moonwake Logs."
                )
            },
            confirmButton = { TextButton(onClick = onDone) { Text("Understood", color = p.accent) } },
        )

        else -> {
            val list = stretches!!
            val s = list[index.coerceIn(0, list.size - 1)]
            val h = s.minutes / 60
            val m = s.minutes % 60
            val xp = if (s.minutes <= 16 * 60) VyrStore.restXp(s.minutes) else 0
            val target = act.vyr.topUpTarget(s.from)
            AlertDialog(
                onDismissRequest = onDone,
                title = { Text("You haven't touched the totem since ${hhmm(s.from)}.") },
                text = {
                    Text(
                        "Untouched until ${hhmm(s.to)} · ${h}h ${m}m" +
                            (if (s.wakes.isNotEmpty()) "\n(with a short wake at ${s.wakes.joinToString(", ") { hhmm(it) }})" else "") +
                            "\n" + when {
                                target != null -> {
                                    val total = target.minutes + s.minutes
                                    val gain = (if (total <= 16 * 60) VyrStore.restXp(total) else 0) -
                                        (if (target.minutes <= 16 * 60) VyrStore.restXp(target.minutes) else 0)
                                    "Tops up your last rest to ${total / 60}h ${total % 60}m" +
                                        (if (gain > 0) ": +$gain XP" else "") +
                                        (if (total in (8 * 60)..(16 * 60)) " and the Blessing." else ".")
                                }
                                s.minutes >= 8 * 60 && xp > 0 -> "+15 XP and the Blessing."
                                xp > 0 -> "+$xp XP."
                                else -> "A short rest: no XP, but a new day."
                            } +
                            "\n\nDid you reach camp?"
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (act.vyr.recordRest(s.from, s.to, "dreamvow")) {
                            act.toast("Written in the Moonwake Logs: ${h}h ${m}m")
                        } else {
                            act.toast("That rest is already in the logs")
                        }
                        onDone()
                    }) { Text("Yes", color = p.accent) }
                },
                dismissButton = {
                    Row {
                        if (list.size > 1) {
                            TextButton(onClick = { index = (index + 1) % list.size }) {
                                Text("Another stretch", color = p.text)
                            }
                        }
                        TextButton(onClick = onDone) { Text("No", color = p.textDim) }
                    }
                },
            )
        }
    }
}
