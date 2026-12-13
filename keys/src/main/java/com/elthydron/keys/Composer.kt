package com.elthydron.keys

/** What the keyboard writes into: the text box of whatever app is open. */
interface Editor {
    fun commit(text: String)
    fun compose(text: String)
    fun finishComposing()
    fun deleteBefore(count: Int)
    fun textBefore(count: Int): String
    fun enter()
}

enum class Mode { T9, ABC, NUM }

/** Abc: a capital to start each sentence. abc: all small. ABC: all capitals. */
enum class Case { AUTO, LOWER, UPPER }

/** What the screen should show right now. */
data class Look(
    val lang: String,
    val mode: Mode,
    val case: Case,
    val shownCase: Case,
    val candidates: List<String>,
    val index: Int,
    val punctuation: Boolean,
    val stuck: Boolean,
    val spelling: Boolean,
    val loading: Boolean,
)

/**
 * The T9 keyboard's brain, kept apart from Android so it can be tested on its own.
 *
 * T9: 2–9 type a word one key per letter; * shows the next word for the same keys; 0 is a space;
 * 1 is punctuation between words (press again for the next mark) and an apostrophe or hyphen inside one.
 * Abc: the old multi-tap, pressing a key again for its next letter. 123: numbers.
 * Holding any number key types that number.
 */
class Composer(
    private val editor: Editor,
    private val lexicon: (String) -> Lexicon?,
    private val onLearn: (String) -> Unit,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    var lang = "pt"
        private set
    var mode = Mode.T9
        private set
    var case = Case.AUTO
        private set

    /** False in password fields and incognito: nothing typed there is remembered. */
    var learning = true

    /** False in e-mail and web-address fields: no capital to start them. */
    var autoCapitals = true

    private val seq = StringBuilder()

    /** Whether the word (or letter) being typed starts a sentence; decided before it's shown. */
    private var capWord = false

    /** True when the words on offer came from the dictionary (not a guess while it loads). */
    private var real = false
    private var candidates: List<String> = emptyList()
    private var exactCount = 0
    private var index = 0
    private var stuck = false
    private var lastGood = ""

    private var punctuation = false
    private var punctIndex = 0

    private var tapKey: Char? = null
    private var tapIndex = 0
    private var tapTime = 0L
    private var spelling = false
    private val spelled = StringBuilder()

    // ---- Settings --------------------------------------------------------------------

    fun start(lang: String, mode: Mode) {
        reset()
        this.lang = lang
        this.mode = mode
        case = Case.AUTO
    }

    fun switchLanguage() {
        lang = if (lang == "pt") "en" else "pt"
        if (seq.isNotEmpty()) refresh()
    }

    fun cycleCase() {
        case = when (case) {
            Case.AUTO -> Case.LOWER
            Case.LOWER -> Case.UPPER
            Case.UPPER -> Case.AUTO
        }
        if (seq.isNotEmpty()) refresh()
    }

    fun cycleMode() {
        finishAll()
        spelling = false
        mode = when (mode) {
            Mode.T9 -> Mode.ABC
            Mode.ABC -> Mode.NUM
            Mode.NUM -> Mode.T9
        }
    }

    /** Leaves T9 to spell a word it doesn't know; the word is learnt when you finish it with 0. */
    fun spell() {
        seq.setLength(0)
        candidates = emptyList()
        stuck = false
        editor.compose("")
        editor.finishComposing()
        mode = Mode.ABC
        spelling = true
        spelled.setLength(0)
    }

    // ---- Keys ------------------------------------------------------------------------

    fun digit(d: Char) {
        when (mode) {
            Mode.NUM -> editor.commit(d.toString())
            Mode.ABC -> multiTap(d)
            Mode.T9 -> when (d) {
                '0' -> space()
                '1' -> one()
                else -> {
                    if (punctuation) endPunctuation()
                    if (seq.isEmpty()) capWord = shouldCap()
                    seq.append(d)
                    refresh()
                }
            }
        }
    }

    /** Holding a key types its number, whatever the mode. */
    fun holdDigit(d: Char) {
        finishAll()
        editor.commit(d.toString())
    }

    private fun one() {
        when {
            punctuation -> {
                punctIndex = (punctIndex + 1) % Keypad.PUNCTUATION.size
                showPunctuation()
            }
            seq.isNotEmpty() && lexicon(lang)?.reachable(seq.toString() + "1") == true -> {
                seq.append('1')
                refresh()
            }
            else -> {
                commitWord()
                punctuation = true
                punctIndex = 0
                showPunctuation()
            }
        }
    }

    private fun space() {
        when {
            seq.isNotEmpty() -> commitWord()
            punctuation -> endPunctuation()
        }
        editor.commit(" ")
    }

    /** *: the next word for the same keys, or the next mark. */
    fun star() {
        when {
            mode == Mode.T9 && seq.isNotEmpty() && candidates.isNotEmpty() -> {
                // Same keys, next word; only the longer words when no word is exactly this long.
                val n = if (exactCount > 0) exactCount else candidates.size
                index = (index + 1) % n
                show()
            }
            punctuation -> {
                punctIndex = (punctIndex + 1) % Keypad.PUNCTUATION.size
                showPunctuation()
            }
            else -> {
                finishAll()
                punctuation = true
                punctIndex = 0
                showPunctuation()
            }
        }
    }

    fun pick(i: Int) {
        if (punctuation) {
            punctIndex = i.coerceIn(0, Keypad.PUNCTUATION.size - 1)
            showPunctuation()
            endPunctuation()
            return
        }
        if (i !in candidates.indices) return
        index = i
        show()
        commitWord()
        editor.commit(" ")
    }

    fun backspace() {
        when {
            mode == Mode.T9 && seq.isNotEmpty() -> {
                seq.setLength(seq.length - 1)
                if (seq.isEmpty()) {
                    editor.compose("")
                    editor.finishComposing()
                    candidates = emptyList()
                    stuck = false
                } else {
                    refresh()
                }
            }
            punctuation -> {
                punctuation = false
                editor.compose("")
                editor.finishComposing()
            }
            tapKey != null -> {
                tapKey = null
                editor.compose("")
                editor.finishComposing()
            }
            else -> {
                if (spelling && spelled.isNotEmpty()) spelled.setLength(spelled.length - 1)
                editor.deleteBefore(1)
            }
        }
    }

    /** Holding ⌫ clears the word before the cursor, as holding C did. */
    fun holdBackspace() {
        if (mode == Mode.T9 && seq.isNotEmpty() || punctuation || tapKey != null) {
            reset()
            editor.compose("")
            editor.finishComposing()
            return
        }
        val before = editor.textBefore(64)
        var n = 0
        var i = before.length - 1
        while (i >= 0 && before[i].isWhitespace()) { n++; i-- }
        while (i >= 0 && !before[i].isWhitespace()) { n++; i-- }
        if (n > 0) editor.deleteBefore(n)
        spelled.setLength(0)
    }

    /** The quick keys (. , ! ? : ' - @): finish the word and add the mark right after it. */
    fun symbol(mark: String) {
        finishAll()
        editor.commit(mark)
    }

    fun enter() {
        finishAll()
        editor.enter()
    }

    /** The cursor moved by itself (a tap in the text): forget the word in progress. */
    fun cursorMoved() {
        if (seq.isNotEmpty() || punctuation || tapKey != null) {
            editor.finishComposing()
        }
        reset()
    }

    /** Commits whatever is half-typed, e.g. before leaving the text box. */
    fun finishAll() {
        when {
            seq.isNotEmpty() -> commitWord()
            punctuation -> endPunctuation()
            tapKey != null -> {
                editor.finishComposing()
                tapKey = null
            }
        }
    }

    // ---- T9 ---------------------------------------------------------------------------

    private fun refresh() {
        val lex = lexicon(lang)
        val s = seq.toString()
        if (lex == null) {
            candidates = listOf(fallback(s))
            exactCount = 1
            index = 0
            stuck = false
            real = false
            show()
            return
        }
        real = true
        val (list, hasExact) = lex.candidates(s)
        exactCount = if (hasExact) list.count { Keypad.sequence(it)?.length == s.length } else 0
        when {
            list.isEmpty() -> {
                candidates = emptyList()
                stuck = true
                index = 0
                editor.compose(cased(lastGood + fallback(s.substring(minOf(lastGood.length, s.length)))))
            }
            hasExact -> {
                candidates = list
                stuck = false
                index = 0
                show()
            }
            else -> {
                // Only longer words: show the start of the likeliest one, as the old phones did.
                candidates = list
                stuck = false
                index = 0
                editor.compose(cased(list[0].take(s.length)))
                lastGood = list[0].take(s.length)
            }
        }
    }

    private fun show() {
        if (candidates.isEmpty()) return
        val word = candidates[index]
        lastGood = word.take(seq.length)
        editor.compose(cased(word))
    }

    private fun commitWord() {
        if (seq.isEmpty()) return
        val s = seq.toString()
        val word = when {
            candidates.isNotEmpty() -> candidates[index]
            else -> lastGood + fallback(s.substring(minOf(lastGood.length, s.length)))
        }
        val typed = cased(word)
        editor.compose(typed)
        editor.finishComposing()
        val wordSeq = Keypad.sequence(word)
        if (learning && real && wordSeq != null && candidates.isNotEmpty()) {
            lexicon(lang)?.learned?.use(wordSeq, word)
            onLearn(lang)
        }
        seq.setLength(0)
        candidates = emptyList()
        stuck = false
        lastGood = ""
    }

    /** The first letter of each key, for keys no word fits. */
    private fun fallback(s: String): String = s.map { Keypad.letters(it, lang).firstOrNull() ?: it }.joinToString("")

    // ---- Punctuation -----------------------------------------------------------------

    private fun showPunctuation() {
        editor.compose(Keypad.PUNCTUATION[punctIndex])
    }

    private fun endPunctuation() {
        editor.finishComposing()
        punctuation = false
    }

    // ---- Multi-tap -------------------------------------------------------------------

    private fun multiTap(d: Char) {
        val now = clock()
        val letters = Keypad.letters(d, lang)
        if (letters.isEmpty()) return
        if (d == '0') {
            if (tapKey != null) {
                editor.finishComposing()
                tapKey = null
            }
            if (spelling) {
                val word = spelled.toString()
                if (learning && word.isNotBlank()) {
                    val ws = Keypad.sequence(word.lowercase())
                    if (ws != null) {
                        lexicon(lang)?.learned?.use(ws, word.lowercase())
                        onLearn(lang)
                    }
                }
                spelled.setLength(0)
                spelling = false
                mode = Mode.T9
            }
            editor.commit(" ")
            return
        }
        if (tapKey == d && now - tapTime < TAP_WINDOW) {
            tapIndex = (tapIndex + 1) % letters.length
            if (spelling && spelled.isNotEmpty()) spelled.setLength(spelled.length - 1)
        } else {
            if (tapKey != null) editor.finishComposing()
            tapKey = d
            tapIndex = 0
            capWord = shouldCap()
        }
        tapTime = now
        val letter = cased(letters[tapIndex].toString())
        if (spelling) spelled.append(letters[tapIndex])
        editor.compose(letter)
    }

    // ---- Capitals --------------------------------------------------------------------

    /** The capitals the next word gets: a capital after . ! ? or at the start, in Abc. */
    fun shownCase(): Case = when (case) {
        Case.AUTO -> {
            val busy = seq.isNotEmpty() || tapKey != null || punctuation
            if (if (busy) capWord else shouldCap()) Case.UPPER else Case.LOWER
        }
        else -> case
    }

    private fun shouldCap(): Boolean = autoCapitals && atSentenceStart()

    private fun atSentenceStart(): Boolean {
        val before = editor.textBefore(4)
        val trimmed = before.trimEnd()
        if (trimmed.isEmpty()) return true
        if (before.endsWith("\n")) return true
        return trimmed.last() in ".!?" && before.length > trimmed.length
    }

    private fun cased(word: String): String = when (case) {
        Case.UPPER -> word.uppercase()
        Case.LOWER -> word
        Case.AUTO -> if (capWord && word.isNotEmpty()) word.replaceFirstChar { it.uppercaseChar() } else word
    }

    // ---- State -----------------------------------------------------------------------

    private fun reset() {
        seq.setLength(0)
        candidates = emptyList()
        index = 0
        stuck = false
        lastGood = ""
        punctuation = false
        tapKey = null
    }

    fun look(loading: Boolean): Look = Look(
        lang = lang,
        mode = mode,
        case = case,
        shownCase = shownCase(),
        candidates = if (punctuation) Keypad.PUNCTUATION else candidates.map { cased(it) },
        index = if (punctuation) punctIndex else index,
        punctuation = punctuation,
        stuck = stuck,
        spelling = spelling,
        loading = loading,
    )

    companion object {
        /** Press the same key again within this time for its next letter. */
        const val TAP_WINDOW = 900L
    }
}
