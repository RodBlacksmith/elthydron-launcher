package com.elthydron.keys

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Turning the keyboard on, choosing it, its look, and a box to try it in. */
class SetupActivity : ComponentActivity() {

    /** Bumped when the activity comes back to the front, so the ticks are re-checked. */
    private var checks by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Setup() }
    }

    override fun onResume() {
        super.onResume()
        checks++
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The keyboard picker is a dialog: closing it gives focus back without a resume.
        if (hasFocus) checks++
    }

    private fun isEnabled(): Boolean {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    private fun isChosen(): Boolean {
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        return current.startsWith("$packageName/")
    }

    @Composable
    private fun Setup() {
        var prefs by remember { mutableStateOf(KeysPrefs.load(this)) }
        val p = prefs.palette
        @Suppress("UNUSED_VARIABLE") val tick = checks
        val enabled = isEnabled()
        val chosen = isChosen()
        var trial by remember { mutableStateOf("") }

        fun change(key: String, value: Any) {
            KeysPrefs.set(this, key, value)
            prefs = KeysPrefs.load(this)
        }

        MaterialTheme(colorScheme = darkColorScheme(primary = p.accent, secondary = p.accent2)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text("Elthydron Keys", color = p.accent, fontFamily = KeysFonts.digits(this@SetupActivity, prefs.theme), fontSize = 34.sp)
                Text("T9, as on the old phones: one hand, no looking.", color = p.textDim, fontSize = 14.sp)
                Spacer(Modifier.height(20.dp))

                Step(
                    "1. Turn it on",
                    if (enabled) "On ✓" else "Android will warn that a keyboard can read what you type. " +
                        "That's true of every keyboard; this one keeps your words on the phone and never sends them anywhere.",
                    done = enabled,
                    button = "Open keyboard settings",
                    p = p,
                ) { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }

                Step(
                    "2. Make it your keyboard",
                    if (chosen) "Chosen ✓" else "Pick Elthydron Keys from the list.",
                    done = chosen,
                    button = "Choose keyboard",
                    p = p,
                ) { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }

                Section("Look", p)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("Faedhros", prefs.theme == "faedhros", p) { change("theme", "faedhros") }
                    Choice("Varxarion", prefs.theme == "varxarion", p) { change("theme", "varxarion") }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("Right thumb", prefs.hand == "right", p) { change("hand", "right") }
                    Choice("Left thumb", prefs.hand == "left", p) { change("hand", "left") }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, size) in listOf("Small" to 0.75f, "Medium" to 0.85f, "Large" to 1f)) {
                        Choice(label, kotlin.math.abs(prefs.scale - size) < 0.01f, p) { change("scale", size) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Buzz on every key", color = p.text, fontSize = 15.sp)
                        Text("The 5 buzzes harder, like the bump on a real keypad.", color = p.textDim, fontSize = 12.sp)
                    }
                    Switch(checked = prefs.haptics, onCheckedChange = { change("haptics", it) })
                }

                Section("Try it", p)
                OutlinedTextField(
                    value = trial,
                    onValueChange = { trial = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    placeholder = { Text("Olá! Tudo bem?") },
                )

                Section("How it types", p)
                for (line in listOf(
                    "2–9: one press per letter; the keyboard guesses the word.",
                    "* : the next word for the same keys (good → home → gone).",
                    "0 : space, and keeps the word.",
                    "1 after a word: Word. (press 1 again for , ? !); keep typing for I'm, don't.",
                    "Hyphens: the quick - key, then the next word (diz - me → diz-me).",
                    "# : Portuguese ⇄ English.",
                    "Hold a key for its number. Hold ⌫ to clear the word before.",
                    "No word fits? Tap \"Spell it\", spell it the old way, then 0: it's learnt.",
                    "⇧ : Abc → abc → ABC.   mode: T9 → Abc (multi-tap) → 123.",
                    "The quick row: . , ! ? : ' - @ and ↵, one tap each. ☺ opens the emoji (and the old text faces); 123 abc brings the keys back.",
                    ". , ! ? : bring their own space; ⌫ right after takes just the space away.",
                    "It remembers the word you last chose for the same keys, like the old phones did.",
                    "A wrong word in the bar? Hold it, then tap again: it's forgotten (spell it again to bring it back).",
                )) {
                    Text("•  $line", color = p.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp))
                }

                Section("Your words", p)
                Text(
                    "Words you spell and choose are kept on this phone only. Nothing is learnt in password boxes or incognito tabs.",
                    color = p.textDim,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                var forgotten by remember { mutableStateOf(false) }
                Text(
                    if (forgotten) "Forgotten." else "Forget everything it learnt",
                    color = p.accent2,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clickable {
                            change("forget", System.currentTimeMillis())
                            forgotten = true
                        }
                        .padding(vertical = 8.dp),
                )

                Spacer(Modifier.height(18.dp))
                Text(
                    "Word lists: FrequencyWords by Hermit Dave (OpenSubtitles 2018), CC BY-SA 4.0. Oxanium font: SIL Open Font Licence.",
                    color = p.textDim,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun Step(title: String, body: String, done: Boolean, button: String, p: KeysPalette, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(p.key.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .border(1.dp, if (done) p.accent.copy(alpha = 0.6f) else p.keyEdge.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(title, color = if (done) p.accent else p.text, fontSize = 18.sp)
        Text(body, color = p.textDim, fontSize = 13.sp)
        if (!done) {
            Text(
                button,
                color = p.accent,
                fontSize = 15.sp,
                modifier = Modifier.clickable(onClick = onClick).padding(top = 10.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun Section(title: String, p: KeysPalette) {
    Spacer(Modifier.height(20.dp))
    Text(title, color = p.accent, fontSize = 20.sp, fontFamily = FontFamily.Default)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Choice(label: String, selected: Boolean, p: KeysPalette, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) p.accent else p.text,
        fontSize = 15.sp,
        modifier = Modifier
            .background(if (selected) p.accent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(12.dp))
            .border(1.dp, if (selected) p.accent else p.keyEdge.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
