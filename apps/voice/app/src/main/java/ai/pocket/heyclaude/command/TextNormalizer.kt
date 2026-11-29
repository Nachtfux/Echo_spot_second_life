package ai.pocket.heyclaude.command

/** Text clean-up shared by the parsers: case, punctuation, word joins, filler words at the edges. */
internal object TextNormalizer {
    private val SPACES = Regex("\\s+")
    private val CLOCK_DOT = Regex("\\b(\\d{1,2})[.:](\\d{2})\\b")
    private val OTHER = Regex("[^\\p{L}\\p{N}':\\s]")
    private val LOOSE_COLON = Regex("(?<!\\d):|:(?!\\d)")
    private val LOOSE_QUOTE = Regex("(?<!\\p{L})'|'(?!\\p{L})")

    /**
     * Lower case, single spaces, no punctuation. Kept: ":" between digits ("7.30" -> "7:30") and
     * "'" inside words ("what's"). Hyphens become spaces ("Bayern-3" -> "bayern 3").
     */
    fun clean(raw: String): String {
        var t = raw.lowercase().replace('’', '\'').replace('‘', '\'')
        t = CLOCK_DOT.replace(t) { it.groupValues[1] + ":" + it.groupValues[2] }
        t = OTHER.replace(t, " ")
        t = LOOSE_COLON.replace(t, " ")
        t = LOOSE_QUOTE.replace(t, " ")
        return SPACES.replace(t, " ").trim()
    }

    /** Applies [joins] (pattern -> replacement) in order. */
    fun join(t: String, joins: List<Pair<Regex, String>>): String {
        var s = t
        for ((re, rep) in joins) s = re.replace(s, rep)
        return s
    }

    /**
     * Drops phrases of [lead] from the start and of [trail] from the end, as long as something
     * else is left ("hey claude spiel queen bitte" -> "spiel queen"; "bitte" alone stays).
     * Only the edges: "play hey jude" and "spiel cloud nine" keep their words.
     */
    fun trimEdges(t: String, lead: List<String>, trail: List<String>): String {
        val leadLongFirst = lead.sortedByDescending { it.length }
        val trailLongFirst = trail.sortedByDescending { it.length }
        var s = t
        var changed = true
        while (changed) {
            changed = false
            for (p in leadLongFirst) {
                if (s.length > p.length + 1 && s.startsWith("$p ")) {
                    s = s.substring(p.length + 1).trim()
                    changed = true
                    break
                }
            }
            for (p in trailLongFirst) {
                if (s.length > p.length + 1 && s.endsWith(" $p")) {
                    s = s.substring(0, s.length - p.length - 1).trim()
                    changed = true
                    break
                }
            }
        }
        return s
    }

    /**
     * Replaces whole words of [splits] ("spielmusik" -> "spiel musik"): compounds Vosk writes for
     * two command words. Other words, and words that merely contain a key, stay as they are.
     */
    fun splitWords(t: String, splits: Map<String, String>): String {
        if (t.isEmpty() || splits.keys.none { it in t }) return t
        return words(t).joinToString(" ") { splits[it] ?: it }
    }

    /** [t] without its first word when that is one of [first] and more words follow, else null. */
    fun dropFirstWord(t: String, first: Set<String>): String? {
        val i = t.indexOf(' ')
        if (i <= 0 || t.substring(0, i) !in first) return null
        return t.substring(i + 1).trim().ifEmpty { null }
    }

    fun words(t: String): List<String> = if (t.isEmpty()) emptyList() else t.split(' ')

    /** [t] with the words of [drop] removed from its start. */
    fun dropLeadingWords(t: String, drop: Set<String>): String {
        val w = words(t)
        var i = 0
        while (i < w.size && w[i] in drop) i++
        return w.drop(i).joinToString(" ")
    }
}
