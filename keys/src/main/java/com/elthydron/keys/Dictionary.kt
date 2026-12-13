package com.elthydron.keys

/** The old phone keypad: which key each letter lives on. Apostrophes and hyphens live on 1. */
object Keypad {
    fun keyOf(c: Char): Char? = when (c.lowercaseChar()) {
        'a', 'b', 'c', 'à', 'á', 'â', 'ã', 'ä', 'ç' -> '2'
        'd', 'e', 'f', 'é', 'ê', 'è', 'ë' -> '3'
        'g', 'h', 'i', 'í', 'ì', 'î', 'ï' -> '4'
        'j', 'k', 'l' -> '5'
        'm', 'n', 'o', 'ó', 'ò', 'ô', 'õ', 'ö', 'ñ' -> '6'
        'p', 'q', 'r', 's' -> '7'
        't', 'u', 'v', 'ú', 'ù', 'û', 'ü' -> '8'
        'w', 'x', 'y', 'z', 'ý' -> '9'
        '\'', '-' -> '1'
        else -> null
    }

    /** The keys you press to type [word], or null if it has a character the keypad can't make. */
    fun sequence(word: String): String? {
        val sb = StringBuilder(word.length)
        for (c in word) sb.append(keyOf(c) ?: return null)
        return sb.toString()
    }

    /** Letters for multi-tap, in the order each press goes through them. */
    fun letters(key: Char, lang: String): String {
        val pt = lang == "pt"
        return when (key) {
            '1' -> ".,?!'-@:;1"
            '2' -> if (pt) "abcáàâãç2" else "abc2"
            '3' -> if (pt) "deféê3" else "def3"
            '4' -> if (pt) "ghií4" else "ghi4"
            '5' -> "jkl5"
            '6' -> if (pt) "mnoóôõ6" else "mno6"
            '7' -> "pqrs7"
            '8' -> if (pt) "tuvú8" else "tuv8"
            '9' -> "wxyz9"
            '0' -> " 0"
            else -> ""
        }
    }

    /** What key 1 offers between words, in order. */
    val PUNCTUATION = listOf(".", ",", "?", "!", "'", "-", ":", ";", "@", "(", ")", "\"", "…", "/", "&", "€")
}

/**
 * One language's words, sorted by their key sequence so that a sequence's words (and the longer
 * words that start with it) sit next to each other and can be found by binary search.
 */
class Dictionary(entries: List<Pair<String, Long>>) {
    private val seqs: Array<String>
    private val words: Array<String>
    private val freqs: LongArray

    init {
        val rows = entries.mapNotNull { (w, f) -> Keypad.sequence(w)?.let { Triple(it, w, f) } }
            .sortedWith(compareBy<Triple<String, String, Long>> { it.first }.thenByDescending { it.third })
        seqs = Array(rows.size) { rows[it].first }
        words = Array(rows.size) { rows[it].second }
        freqs = LongArray(rows.size) { rows[it].third }
    }

    val size: Int get() = words.size

    private fun lowerBound(key: String): Int {
        var lo = 0
        var hi = seqs.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (seqs[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Words typed with exactly [seq], most common first. */
    fun exact(seq: String): List<Pair<String, Long>> {
        val out = ArrayList<Pair<String, Long>>()
        var i = lowerBound(seq)
        while (i < seqs.size && seqs[i] == seq) {
            out += words[i] to freqs[i]
            i++
        }
        return out
    }

    /** Longer words that start with [seq], most common first. */
    fun longer(seq: String, limit: Int): List<Pair<String, Long>> {
        if (seq.isEmpty()) return emptyList()
        val start = lowerBound(seq)
        val end = lowerBound(seq + ":") // ':' comes right after '9'
        val out = ArrayList<Pair<String, Long>>()
        for (i in start until end) if (seqs[i].length > seq.length) out += words[i] to freqs[i]
        return out.sortedByDescending { it.second }.take(limit)
    }

    /** True if any word, of any length, starts with [seq]. */
    fun hasPrefix(seq: String): Boolean {
        val i = lowerBound(seq)
        return i < seqs.size && seqs[i].startsWith(seq)
    }

    companion object {
        /** Reads "word<TAB>count" lines. */
        fun parse(lines: Sequence<String>): Dictionary {
            val list = ArrayList<Pair<String, Long>>(52_000)
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                list += line.substring(0, tab) to (line.substring(tab + 1).toLongOrNull() ?: 0L)
            }
            return Dictionary(list)
        }
    }
}

/**
 * What you've taught the keyboard, per language: words you spelled, how often you used each
 * word, and the word you last chose for each key sequence (that one comes first next time,
 * as it did on the old phones).
 */
class Learned {
    val counts = HashMap<String, Int>()
    val lastPick = HashMap<String, String>()

    /** Dictionary words you told it never to offer. */
    val hidden = HashSet<String>()

    fun use(seq: String, word: String) {
        counts[word] = (counts[word] ?: 0) + 1
        lastPick[seq] = word
        hidden.remove(word)
    }

    /**
     * Forgets a word: if you taught it, it's gone; if it's a dictionary word, it's hidden.
     * Spelling it again later brings it back.
     */
    fun forget(word: String, inDictionary: Boolean) {
        counts.remove(word)
        lastPick.entries.removeAll { it.value == word }
        if (inDictionary) hidden.add(word)
    }

    fun clear() {
        counts.clear()
        lastPick.clear()
        hidden.clear()
    }

    fun write(): String {
        val sb = StringBuilder()
        for ((w, n) in counts) sb.append("w\t").append(w).append('\t').append(n).append('\n')
        for ((s, w) in lastPick) sb.append("p\t").append(s).append('\t').append(w).append('\n')
        for (w in hidden) sb.append("h\t").append(w).append("\t-\n")
        return sb.toString()
    }

    companion object {
        fun read(text: String): Learned {
            val l = Learned()
            for (line in text.lineSequence()) {
                val parts = line.split('\t')
                if (parts.size != 3) continue
                when (parts[0]) {
                    "w" -> l.counts[parts[1]] = parts[2].toIntOrNull() ?: 1
                    "p" -> l.lastPick[parts[1]] = parts[2]
                    "h" -> l.hidden.add(parts[1])
                }
            }
            return l
        }
    }
}

/** Looks words up in a language's dictionary plus what you've taught it. */
class Lexicon(val dict: Dictionary, val learned: Learned) {

    /** Every word for [seq], best first: your last pick, then words you use, then the most common. */
    fun candidates(seq: String, more: Int = 6): Pair<List<String>, Boolean> {
        val exact = LinkedHashMap<String, Long>()
        for ((w, f) in dict.exact(seq)) if (w !in learned.hidden) exact[w] = f
        for ((w, _) in learned.counts) if (Keypad.sequence(w) == seq && w !in exact) exact[w] = 0L
        val ranked = exact.keys.sortedWith(
            compareByDescending<String> { if (learned.lastPick[seq] == it) 1 else 0 }
                .thenByDescending { learned.counts[it] ?: 0 }
                .thenByDescending { exact[it] ?: 0L }
        )
        val longer = LinkedHashMap<String, Long>()
        for ((w, f) in dict.longer(seq, more + learned.hidden.size.coerceAtMost(20))) {
            if (w !in learned.hidden) longer[w] = f
        }
        for ((w, _) in learned.counts) {
            val s = Keypad.sequence(w) ?: continue
            if (s.length > seq.length && s.startsWith(seq) && w !in longer) longer[w] = Long.MAX_VALUE / 2
        }
        val longerRanked = longer.keys
            .sortedWith(compareByDescending<String> { learned.counts[it] ?: 0 }.thenByDescending { longer[it] ?: 0L })
            .take(more)
        return Pair(ranked + longerRanked.filter { it !in exact }, ranked.isNotEmpty())
    }

    /** True if [word] is in the dictionary itself (not only something you taught it). */
    fun isDictionaryWord(word: String): Boolean {
        val s = Keypad.sequence(word) ?: return false
        return dict.exact(s).any { it.first == word }
    }

    /** True if typing [seq] can still lead to a word. */
    fun reachable(seq: String): Boolean =
        dict.hasPrefix(seq) || learned.counts.keys.any { Keypad.sequence(it)?.startsWith(seq) == true }
}
