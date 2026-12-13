package com.elthydron.keys

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val QUICK_TOP = listOf(".", ",", "!", "?", ":")
private val QUICK_BOTTOM = listOf("'", "-", "@")

/**
 * The keypad: a word bar across the top, then the old 3×4 phone keys narrowed to your thumb's
 * side, with two rows of quick marks above them. The other side holds the rarer buttons.
 */
@Composable
fun KeyboardUi(service: KeysService) {
    val look by service.look
    val prefs by service.prefs
    val p = prefs.palette
    val ctx = LocalContext.current
    val digits = remember(prefs.theme) { KeysFonts.digits(ctx, prefs.theme) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
            .padding(bottom = 6.dp)
    ) {
        val k = prefs.scale.coerceIn(0.6f, 1.2f)
        var emojiOpen by remember { mutableStateOf(false) }
        val session by service.session
        LaunchedEffect(session) { emojiOpen = false }
        // The emoji panel takes exactly the keypad's place, so nothing jumps.
        val padHeight = ((34 + 34 + 42 + 54 * 4) * k + 4 * 6).dp
        WordBar(service, look, p)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            // Smaller keys sit closer to your thumb; the space they free goes next to the side buttons.
            val pad = (0.81f * (1f - k)).coerceAtLeast(0f)
            val main: @Composable (Modifier) -> Unit = { m ->
                if (emojiOpen) {
                    EmojiPanel(service, p, k, padHeight, onClose = { emojiOpen = false }, modifier = m)
                } else {
                    Keypad(service, look, p, digits, k, m, onEmoji = { emojiOpen = true })
                }
            }
            if (prefs.hand == "right") {
                SideColumn(service, p, k, Modifier.weight(0.19f))
                if (pad > 0f) Spacer(Modifier.weight(pad))
                main(Modifier.weight(0.81f * k))
            } else {
                main(Modifier.weight(0.81f * k))
                if (pad > 0f) Spacer(Modifier.weight(pad))
                SideColumn(service, p, k, Modifier.weight(0.19f))
            }
        }
    }
}

/** The words on offer for the keys pressed; tap one to use it. */
@Composable
private fun WordBar(service: KeysService, look: Look, p: KeysPalette) {
    val listState = rememberLazyListState()
    // The word held for forgetting, waiting for the confirming tap.
    var confirming by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(look.candidates) { confirming = null }
    LaunchedEffect(confirming) {
        if (confirming != null) {
            kotlinx.coroutines.delay(4000)
            confirming = null
        }
    }
    LaunchedEffect(look.index, look.candidates) {
        if (look.candidates.isNotEmpty()) listState.animateScrollToItem(look.index.coerceAtMost(look.candidates.size - 1))
    }
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            look.lang.uppercase(),
            color = p.accent,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.padding(end = 6.dp),
        )
        Text(
            when (look.mode) {
                Mode.T9 -> "T9 " + caseLabel(look.shownCase, look.case)
                Mode.ABC -> caseLabel(look.shownCase, look.case)
                Mode.NUM -> "123"
            },
            color = p.textDim,
            fontSize = 12.sp,
            modifier = Modifier.padding(end = 8.dp),
        )
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            when {
                look.loading && look.mode == Mode.T9 -> Hint("Waking the word lists…", p)
                look.spelling -> Hint("Spell it with taps, then 0 to keep it", p)
                look.stuck -> Chip("Spell it", p.accent, p, filled = true) { service.buzz(KeysService.Buzz.SMALL); service.act { spell() } }
                look.candidates.isEmpty() -> Hint(
                    when (look.mode) {
                        Mode.T9 -> "1 . , ?   * next   0 space   # ${if (look.lang == "pt") "EN" else "PT"}"
                        Mode.ABC -> "Tap again for the next letter"
                        Mode.NUM -> "Numbers"
                    },
                    p,
                )
                else -> LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(look.candidates) { i, word ->
                        if (confirming == i && !look.punctuation) {
                            // Held: one more tap forgets it; tap anything else and nothing happens.
                            Chip("Forget “$word”?", p.accent2, p, filled = true, onHold = { confirming = null }) {
                                service.buzz(KeysService.Buzz.HOLD)
                                confirming = null
                                service.forget(i)
                            }
                        } else {
                            Chip(
                                word, if (i == look.index) p.accent else p.text, p, filled = i == look.index,
                                onHold = if (look.punctuation) null else ({
                                    service.buzz(KeysService.Buzz.HOLD)
                                    confirming = i
                                }),
                            ) {
                                confirming = null
                                service.buzz(KeysService.Buzz.SMALL)
                                service.act { pick(i) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Abc: a capital to start each sentence (as on the old phones). abc: none. ABC: all. */
@Suppress("UNUSED_PARAMETER")
private fun caseLabel(shown: Case, mode: Case): String = when (mode) {
    Case.UPPER -> "ABC"
    Case.LOWER -> "abc"
    Case.AUTO -> "Abc"
}

@Composable
private fun Hint(text: String, p: KeysPalette) {
    Text(text, color = p.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Chip(
    text: String,
    color: Color,
    p: KeysPalette,
    filled: Boolean,
    onHold: (() -> Unit)? = null,
    onTap: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (filled) p.accent.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, if (filled) p.accent.copy(alpha = 0.7f) else p.keyEdge.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .pointerInput(text, onHold) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = if (onHold != null) ({ onHold() }) else null,
                )
            }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, color = color, fontSize = 16.sp, maxLines = 1)
    }
}

/** The quick marks, the controls, and the twelve keys. */
@Composable
private fun Keypad(service: KeysService, look: Look, p: KeysPalette, digits: FontFamily, k: Float, modifier: Modifier, onEmoji: () -> Unit) {
    val gap = 4.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(Modifier.fillMaxWidth().height((34 * k).dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (mark in QUICK_TOP) QuickKey(service, mark, p, k, Modifier.weight(1f)) { service.act { symbol(mark) } }
        }
        Row(Modifier.fillMaxWidth().height((34 * k).dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (mark in QUICK_BOTTOM) QuickKey(service, mark, p, k, Modifier.weight(1f)) { service.act { symbol(mark) } }
            QuickKey(service, "☺", p, k, Modifier.weight(1f)) { onEmoji() }
            QuickKey(service, "↵", p, k, Modifier.weight(1f), strong = true) { service.act { enter() } }
        }
        Row(Modifier.fillMaxWidth().height((42 * k).dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            ControlKey(caseLabel(look.shownCase, look.case), "⇧", p, k) { service.act { cycleCase() } }
            ControlKey(
                when (look.mode) {
                    Mode.T9 -> "T9"
                    Mode.ABC -> "Abc"
                    Mode.NUM -> "123"
                },
                "mode",
                p,
                k,
            ) { service.act { cycleMode() } }
            Key(
                service, p, digits, k, Modifier.weight(1f).fillMaxHeight(),
                big = "⌫", small = "hold: word", bigSize = 20,
                buzz = KeysService.Buzz.KEY,
                onTap = { service.act { backspace() } },
                onHold = { service.act { holdBackspace() } },
            )
        }
        val rows = listOf(
            listOf("1" to ".,?!", "2" to "abc", "3" to "def"),
            listOf("4" to "ghi", "5" to "jkl", "6" to "mno"),
            listOf("7" to "pqrs", "8" to "tuv", "9" to "wxyz"),
        )
        for (row in rows) {
            Row(Modifier.fillMaxWidth().height((54 * k).dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for ((d, letters) in row) {
                    val c = d[0]
                    Key(
                        service, p, digits, k, Modifier.weight(1f).fillMaxHeight(),
                        big = d, small = letters,
                        nub = c == '5',
                        buzz = if (c == '5') KeysService.Buzz.NUB else KeysService.Buzz.KEY,
                        onTap = { service.act { digit(c) } },
                        onHold = { service.act { holdDigit(c) } },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().height((54 * k).dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            Key(
                service, p, digits, k, Modifier.weight(1f).fillMaxHeight(),
                big = "*", small = if (look.mode == Mode.T9) "next" else "marks",
                buzz = KeysService.Buzz.KEY,
                onTap = { service.act { star() } },
                onHold = { service.act { star() } },
            )
            Key(
                service, p, digits, k, Modifier.weight(1f).fillMaxHeight(),
                big = "0", small = "␣",
                buzz = KeysService.Buzz.SPACE,
                onTap = { service.act { digit('0') } },
                onHold = { service.act { holdDigit('0') } },
            )
            Key(
                service, p, digits, k, Modifier.weight(1f).fillMaxHeight(),
                big = "#", small = if (look.lang == "pt") "PT → EN" else "EN → PT",
                buzz = KeysService.Buzz.KEY,
                onTap = { service.switchLanguage() },
                onHold = { service.switchLanguage() },
            )
        }
    }
}

/** A phone key: tap for its letters, hold for its number. */
@Composable
private fun Key(
    service: KeysService,
    p: KeysPalette,
    digits: FontFamily,
    k: Float,
    modifier: Modifier,
    big: String,
    small: String,
    bigSize: Int = 24,
    nub: Boolean = false,
    buzz: KeysService.Buzz,
    onTap: () -> Unit,
    onHold: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) p.accent.copy(alpha = 0.32f) else p.key)
            .border(1.dp, if (pressed) p.accent else p.keyEdge, RoundedCornerShape(12.dp))
            .pointerInput(big) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        service.buzz(buzz)
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onTap() },
                    onLongPress = {
                        service.buzz(KeysService.Buzz.HOLD)
                        onHold()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, color = p.accent, fontFamily = digits, fontSize = (bigSize * k).sp, maxLines = 1)
            Text(small, color = p.textDim, fontSize = (11 * k).coerceAtLeast(8.5f).sp, maxLines = 1)
            if (nub) {
                Spacer(Modifier.height(2.dp))
                Box(Modifier.size(width = 10.dp, height = 3.dp).clip(CircleShape).background(p.accent2))
            }
        }
    }
}

@Composable
private fun RowScope.ControlKey(label: String, small: String, p: KeysPalette, k: Float, onTap: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) p.accent2.copy(alpha = 0.3f) else p.key.copy(alpha = 0.7f))
            .border(1.dp, p.accent2.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onTap() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = p.accent2, fontSize = (15 * k).sp, fontWeight = FontWeight.Bold)
            Text(small, color = p.textDim, fontSize = 9.sp)
        }
    }
}

@Composable
private fun QuickKey(service: KeysService, mark: String, p: KeysPalette, k: Float, modifier: Modifier, strong: Boolean = false, onTap: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .background(
                when {
                    pressed -> p.accent.copy(alpha = 0.3f)
                    strong -> p.accent.copy(alpha = 0.14f)
                    else -> p.key.copy(alpha = 0.6f)
                }
            )
            .border(1.dp, if (strong) p.accent.copy(alpha = 0.6f) else p.keyEdge.copy(alpha = 0.3f), RoundedCornerShape(9.dp))
            .pointerInput(mark) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        service.buzz(KeysService.Buzz.SMALL)
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onTap() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(mark, color = if (strong) p.accent else p.text, fontSize = ((if (strong) 18 else 17) * k).sp, fontWeight = FontWeight.Bold)
    }
}

/** The rarer buttons, on the side away from your thumb. */
@Composable
private fun SideColumn(service: KeysService, p: KeysPalette, k: Float, modifier: Modifier) {
    Column(
        modifier.padding(end = 4.dp, start = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SideButton("⇆", "swap", p, (66 * k).dp) { service.buzz(KeysService.Buzz.SMALL); service.swapHand() }
        SideButton("🌐", "keyboard", p, (66 * k).dp) { service.nextKeyboard() }
        SideButton("⌄", "hide", p, (66 * k).dp) { service.hide() }
        SideButton("⚙", "setup", p, (66 * k).dp) { service.openSetup() }
    }
}

@Composable
private fun SideButton(icon: String, label: String, p: KeysPalette, height: Dp = 66.dp, onTap: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(p.key.copy(alpha = 0.45f))
            .border(1.dp, p.keyEdge.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .pointerInput(label) { detectTapGestures(onTap = { onTap() }) },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, color = p.accent2, fontSize = 20.sp)
            Text(label, color = p.textDim, fontSize = 9.sp)
        }
    }
}
