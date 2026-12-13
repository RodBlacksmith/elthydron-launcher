package com.elthydron.keys

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** The keyboard: Android talks to this, and it talks to the T9 brain and the keypad on screen. */
class KeysService : InputMethodService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    // Compose needs these to live inside a keyboard window.
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private val lexicons = ConcurrentHashMap<String, Lexicon>()
    private lateinit var composer: Composer
    private var info: EditorInfo? = null

    val look = mutableStateOf(Look("pt", Mode.T9, Case.AUTO, Case.UPPER, emptyList(), 0, false, false, false, true))
    val prefs = mutableStateOf(KeysPrefs())

    /** The emoji you used last, newest first. */
    val recentEmoji = mutableStateOf<List<String>>(emptyList())

    /** Goes up each time a text box opens, so the keypad comes back in place of the emoji. */
    val session = androidx.compose.runtime.mutableIntStateOf(0)

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        prefs.value = KeysPrefs.load(this)
        if (key == "forget") {
            for ((lang, lex) in lexicons) {
                lex.learned.clear()
                learnedFile(lang).delete()
            }
        }
    }

    private val editor = object : Editor {
        override fun commit(text: String) {
            currentInputConnection?.commitText(text, 1)
        }

        override fun compose(text: String) {
            currentInputConnection?.setComposingText(text, 1)
        }

        override fun finishComposing() {
            currentInputConnection?.finishComposingText()
        }

        override fun deleteBefore(count: Int) {
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                return
            }
            val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            if (before.isEmpty()) {
                // Nothing before the cursor: let the app decide (some delete a contact chip, etc.).
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                return
            }
            if (count == 1) {
                // One whole character as you see it: a family emoji or a flag goes in one press.
                val it = android.icu.text.BreakIterator.getCharacterInstance()
                it.setText(before)
                val start = it.preceding(before.length).coerceAtLeast(0)
                ic.deleteSurroundingText(before.length - start, 0)
            } else {
                ic.deleteSurroundingText(count, 0)
            }
        }

        override fun textBefore(count: Int): String =
            currentInputConnection?.getTextBeforeCursor(count, 0)?.toString() ?: ""

        override fun enter() {
            val ic = currentInputConnection ?: return
            val ei = info
            val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
            val noAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val multiLine = ((ei?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            if (!noAction && !multiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action)
            } else {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        prefs.value = KeysPrefs.load(this)
        recentEmoji.value = getSharedPreferences(KeysPrefs.FILE, Context.MODE_PRIVATE)
            .getString("recentEmoji", "").orEmpty().split('\n').filter { it.isNotEmpty() }
        getSharedPreferences(KeysPrefs.FILE, Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener)
        composer = Composer(editor, { lexicons[it] }, { lang -> saveLearned(lang) })
        // The word lists load in the background: the current language first.
        val first = prefs.value.lang
        thread(name = "keys-words") {
            for (lang in listOf(first, if (first == "pt") "en" else "pt")) loadLexicon(lang)
            android.os.Handler(mainLooper).post { refreshLook() }
        }
    }

    override fun onCreateInputView(): View {
        window.window?.decorView?.let { d ->
            d.setViewTreeLifecycleOwner(this)
            d.setViewTreeSavedStateRegistryOwner(this)
            d.setViewTreeViewModelStoreOwner(this)
        }
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@KeysService)
            setViewTreeSavedStateRegistryOwner(this@KeysService)
            setViewTreeViewModelStoreOwner(this@KeysService)
            setContent { KeyboardUi(this@KeysService) }
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        info = editorInfo
        if (lifecycleRegistry.currentState < Lifecycle.State.RESUMED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        val type = editorInfo?.inputType ?: 0
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val password = cls == InputType.TYPE_CLASS_TEXT && variation in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        ) || cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        val mode = when {
            cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME -> Mode.NUM
            password -> Mode.ABC
            else -> Mode.T9
        }
        composer.start(prefs.value.lang, mode)
        if (!restarting) session.intValue++
        val incognito = ((editorInfo?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        composer.learning = !password && !incognito
        composer.autoCapitals = cls == InputType.TYPE_CLASS_TEXT && variation !in setOf(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        ) && !password
        refreshLook()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (::composer.isInitialized) composer.finishAll()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // You tapped elsewhere in the text, or the app emptied the box (a message sent): start afresh.
        val movedAway = candidatesStart >= 0 && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)
        val emptied = candidatesStart < 0 && newSelStart == 0 && newSelEnd == 0 && oldSelStart > 0
        if (movedAway || emptied) {
            composer.cursorMoved()
            refreshLook()
        }
    }

    override fun onDestroy() {
        getSharedPreferences(KeysPrefs.FILE, Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    // ---- What the keys do ------------------------------------------------------------

    /** Runs a key's action as one edit, then redraws the bar. */
    fun act(block: Composer.() -> Unit) {
        val ic = currentInputConnection
        ic?.beginBatchEdit()
        try {
            composer.block()
        } finally {
            ic?.endBatchEdit()
        }
        refreshLook()
    }

    /** An emoji from the panel: typed, and moved to the front of the recent ones. */
    fun emoji(e: String) {
        act { insert(e) }
        val list = (listOf(e) + recentEmoji.value.filter { it != e }).take(32)
        recentEmoji.value = list
        getSharedPreferences(KeysPrefs.FILE, Context.MODE_PRIVATE).edit()
            .putString("recentEmoji", list.joinToString("\n")).apply()
    }

    /** Held a word in the bar and confirmed: it's forgotten. */
    fun forget(i: Int) {
        var gone: String? = null
        act { gone = forget(i) }
        gone?.let { android.widget.Toast.makeText(this, "Forgot “$it”", android.widget.Toast.LENGTH_SHORT).show() }
    }

    fun switchLanguage() {
        act { switchLanguage() }
        KeysPrefs.set(this, "lang", composer.lang)
    }

    fun swapHand() {
        KeysPrefs.set(this, "hand", if (prefs.value.hand == "right") "left" else "right")
    }

    fun nextKeyboard() {
        if (::composer.isInitialized) composer.finishAll()
        val switched = if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false) else false
        if (!switched) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
    }

    fun hide() {
        if (::composer.isInitialized) composer.finishAll()
        requestHideSelf(0)
    }

    fun openSetup() {
        startActivity(Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun refreshLook() {
        if (!::composer.isInitialized) return
        look.value = composer.look(loading = lexicons[composer.lang] == null)
    }

    // ---- Touch you can feel ------------------------------------------------------------

    enum class Buzz { KEY, NUB, SPACE, SMALL, HOLD }

    fun buzz(kind: Buzz) {
        if (!prefs.value.haptics) return
        val v = vibrator() ?: return
        val effect = when (kind) {
            Buzz.KEY -> VibrationEffect.createOneShot(14, 150)
            // The 5 has a bump on real keypads: it buzzes harder, so your thumb knows where it is.
            Buzz.NUB -> VibrationEffect.createOneShot(32, 255)
            Buzz.SPACE -> VibrationEffect.createWaveform(longArrayOf(0, 10, 45, 10), intArrayOf(0, 170, 0, 170), -1)
            Buzz.SMALL -> VibrationEffect.createOneShot(8, 100)
            Buzz.HOLD -> VibrationEffect.createOneShot(45, 220)
        }
        try {
            v.vibrate(effect)
        } catch (e: Exception) {
        }
    }

    private fun vibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
    } catch (e: Exception) {
        null
    }

    // ---- Words -------------------------------------------------------------------------

    private fun loadLexicon(lang: String) {
        try {
            val dict = assets.open("dict/$lang.txt").bufferedReader().useLines { Dictionary.parse(it) }
            val learnedText = learnedFile(lang).takeIf { it.exists() }?.readText().orEmpty()
            lexicons[lang] = Lexicon(dict, Learned.read(learnedText))
        } catch (e: Exception) {
        }
    }

    private fun learnedFile(lang: String) = File(filesDir, "learned_$lang.txt")

    private fun saveLearned(lang: String) {
        val text = lexicons[lang]?.learned?.write() ?: return
        thread(name = "keys-save") {
            try {
                learnedFile(lang).writeText(text)
            } catch (e: Exception) {
            }
        }
    }
}
