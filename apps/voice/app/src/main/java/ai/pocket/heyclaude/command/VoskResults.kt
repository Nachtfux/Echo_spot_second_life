package ai.pocket.heyclaude.command

/**
 * Pure helpers for [VoskRecognizer]: Vosk's result JSON, joining two results, and when to stop
 * listening. No Android or Vosk calls, so they are covered by JVM unit tests.
 */
internal object VoskResults {
    /** Hypotheses kept in [Heard.alternatives] (the best one included). */
    const val MAX_ALTERNATIVES = 3

    private val SPACES = Regex("\\s+")

    /**
     * A final result: `{"alternatives":[{"confidence":…,"text":"…"},…]}` (best first, with
     * setMaxAlternatives) or `{"text":"…"}`. Empty best text = nothing said.
     */
    fun heard(json: String): Heard {
        val texts = stringValues(json, "text").map { SPACES.replace(it, " ").trim() }
        val best = texts.firstOrNull().orEmpty()
        if (best.isEmpty()) return Heard("")
        val alts = texts.filter { it.isNotEmpty() }.distinct().take(MAX_ALTERNATIVES)
        return Heard(best, alts)
    }

    /** A partial result `{"partial":"…"}` -> its text. */
    fun partial(json: String): String = stringValues(json, "partial").firstOrNull()?.trim().orEmpty()

    /** "stell einen Timer auf" + "fünf Minuten" -> one [Heard], alternatives combined. */
    fun join(first: Heard, next: Heard): Heard {
        if (next.text.isEmpty()) return first
        if (first.text.isEmpty()) return next
        val text = first.text + " " + next.text
        val alts = LinkedHashSet<String>()
        alts.add(text)
        for (a in alternativesOf(first).drop(1)) alts.add(a + " " + next.text)
        for (a in alternativesOf(next).drop(1)) alts.add(first.text + " " + a)
        return Heard(text, alts.take(MAX_ALTERNATIVES))
    }

    private fun alternativesOf(h: Heard): List<String> = h.alternatives.ifEmpty { listOf(h.text) }

    /** All string values of [key], in order, unescaped. Enough for Vosk's flat result JSON. */
    internal fun stringValues(json: String, key: String): List<String> {
        val out = ArrayList<String>()
        val needle = "\"" + key + "\""
        var i = json.indexOf(needle)
        while (i >= 0) {
            var j = i + needle.length
            while (j < json.length && json[j].isWhitespace()) j++
            if (j < json.length && json[j] == ':') {
                j++
                while (j < json.length && json[j].isWhitespace()) j++
                if (j < json.length && json[j] == '"') {
                    val sb = StringBuilder()
                    j++
                    while (j < json.length && json[j] != '"') {
                        val c = json[j]
                        if (c == '\\' && j + 1 < json.length) {
                            j++
                            when (val e = json[j]) {
                                'n' -> sb.append('\n')
                                't' -> sb.append('\t')
                                'r' -> sb.append('\r')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000c')
                                'u' -> if (j + 4 < json.length) {
                                    json.substring(j + 1, j + 5).toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                    j += 4
                                }
                                else -> sb.append(e)
                            }
                        } else {
                            sb.append(c)
                        }
                        j++
                    }
                    out.add(sb.toString())
                }
            }
            i = json.indexOf(needle, j.coerceAtLeast(i + 1))
        }
        return out
    }
}

/**
 * When [VoskRecognizer] stops listening after the word: nothing said within [NOTHING_SAID_MS] -> "";
 * a final result that [isIncomplete] ("stell einen Timer auf") waits up to [EXTRA_MS] for more
 * speech and is joined with the next final result; [TOTAL_MS] in all. Times in ms, any clock.
 */
internal class CaptureWindow(private val isIncomplete: (String) -> Boolean, private val start: Long) {
    companion object {
        const val NOTHING_SAID_MS = 2_000L
        const val EXTRA_MS = 4_000L
        const val TOTAL_MS = 8_000L
    }

    private var spoke = false
    private var pending: Heard? = null
    private var pendingAt = 0L
    private var spokeAgain = false

    /** Partial results only matter until speech starts, or starts again after an incomplete part. */
    val wantsPartial: Boolean get() = !spoke || (pending != null && !spokeAgain)

    fun partial(text: String) {
        if (text.isEmpty()) return
        spoke = true
        if (pending != null) spokeAgain = true
    }

    /** A final result: the [Heard] to return, or null to keep listening. */
    fun final(h: Heard, now: Long): Heard? {
        if (h.text.isEmpty()) return null
        spoke = true
        val joined = pending?.let { VoskResults.join(it, h) } ?: h
        if (!isIncomplete(joined.text) || now - start >= TOTAL_MS) return joined
        pending = joined
        pendingAt = now
        spokeAgain = false
        return null
    }

    /** After every frame: the [Heard] to return when a wait is over, or null. */
    fun tick(now: Long): Heard? {
        if (!spoke && now - start > NOTHING_SAID_MS) return Heard("")
        val p = pending
        if (p != null && !spokeAgain && now - pendingAt > EXTRA_MS) return p
        return null
    }

    fun timedOut(now: Long): Boolean = now - start > TOTAL_MS

    /** At the cap or when the mic stops: what is pending, joined with Vosk's final result. */
    fun finish(last: Heard): Heard = pending?.let { VoskResults.join(it, last) } ?: last
}
