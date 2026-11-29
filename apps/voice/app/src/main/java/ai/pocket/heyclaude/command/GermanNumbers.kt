package ai.pocket.heyclaude.command

/**
 * German number words as Vosk writes them: "zehn", "zwo", "fünfundzwanzig", "fünf und zwanzig",
 * "hundertzwanzig", "zwei hundert fünfzig" (0..999), plus the fractions of durations
 * ("eineinhalb", "anderthalb", "dreiviertel").
 */
object GermanNumbers {
    private val UNITS = mapOf(
        "null" to 0, "ein" to 1, "eins" to 1, "eine" to 1, "einen" to 1, "einer" to 1, "einem" to 1,
        "zwei" to 2, "zwo" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6, "sieben" to 7,
        "acht" to 8, "neun" to 9,
    )
    /** Units that start a compound ("einundzwanzig", "zweihundert"). */
    private val STEMS = mapOf(
        "ein" to 1, "zwei" to 2, "zwo" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6,
        "sieben" to 7, "acht" to 8, "neun" to 9,
    )
    private val TEENS = mapOf(
        "zehn" to 10, "elf" to 11, "zwölf" to 12, "dreizehn" to 13, "vierzehn" to 14, "fünfzehn" to 15,
        "sechzehn" to 16, "siebzehn" to 17, "achtzehn" to 18, "neunzehn" to 19,
    )
    private val TENS = mapOf(
        "zwanzig" to 20, "dreißig" to 30, "vierzig" to 40, "fünfzig" to 50, "sechzig" to 60,
        "siebzig" to 70, "achtzig" to 80, "neunzig" to 90,
    )

    private val STEM = STEMS.keys.joinToString("|")
    private val TEN = TENS.keys.joinToString("|")
    private val UNIT_AND_TEN = Regex("\\b($STEM) und ($TEN)\\b")
    private val HALF = Regex("\\b($STEM|zehn|elf|zwölf) einhalb\\b")
    private val THREE_QUARTER = Regex("\\bdrei viertel\\b")
    private val QUARTER_HOUR = Regex("\\b(dreiviertel|viertel) stunde\\b")

    /**
     * One token per number: "fünf und zwanzig" -> "fünfundzwanzig", "zwei hundert fünfzig" ->
     * "zweihundertfünfzig", "zwei einhalb" -> "zweieinhalb", "viertel stunde" -> "viertelstunde".
     */
    fun joinCompounds(text: String): String {
        var t = UNIT_AND_TEN.replace(text) { it.groupValues[1] + "und" + it.groupValues[2] }
        t = HALF.replace(t) { it.groupValues[1] + "einhalb" }
        t = THREE_QUARTER.replace(t, "dreiviertel")
        t = QUARTER_HOUR.replace(t) { it.groupValues[1] + "stunde" }
        return joinHundreds(t)
    }

    /** "zwei hundert und fünfzig" -> "zweihundertfünfzig", "hundert zwanzig" -> "hundertzwanzig". */
    private fun joinHundreds(t: String): String {
        if (!t.contains("hundert")) return t
        val w = TextNormalizer.words(t)
        val out = ArrayList<String>(w.size)
        var i = 0
        while (i < w.size) {
            var tok = w[i]
            if (tok in STEMS && w.getOrNull(i + 1) == "hundert") {
                tok += "hundert"
                i++
            }
            if (tok.endsWith("hundert") && parse(tok) != null) {
                var j = i + 1
                if (w.getOrNull(j) == "und") j++
                val rest = w.getOrNull(j)
                if (rest != null && below100(rest) != null) {
                    tok += rest
                    i = j
                }
            }
            out.add(tok)
            i++
        }
        return out.joinToString(" ")
    }

    /** "7", "sieben", "zwo", "fünfundzwanzig", "hundertzwanzig", "neunhundertneunundneunzig" -> Int. */
    fun parse(word: String): Int? {
        val w = word.lowercase().trim()
        w.toIntOrNull()?.let { return it.takeIf { n -> n >= 0 } }
        below100(w)?.let { return it }
        val h = w.indexOf("hundert")
        if (h < 0) return null
        val head = w.substring(0, h)
        val factor = if (head.isEmpty()) 1 else STEMS[head] ?: return null
        var tail = w.substring(h + "hundert".length)
        if (tail.startsWith("und")) tail = tail.substring(3)
        val rest = if (tail.isEmpty()) 0 else below100(tail)?.takeIf { it > 0 } ?: return null
        return factor * 100 + rest
    }

    private fun below100(w: String): Int? {
        UNITS[w]?.let { return it }
        TEENS[w]?.let { return it }
        TENS[w]?.let { return it }
        val i = w.indexOf("und")
        if (i > 0) {
            val u = STEMS[w.substring(0, i)]
            val t = TENS[w.substring(i + 3)]
            if (u != null && t != null) return u + t
        }
        return null
    }

    /**
     * An amount in a duration: a number, or "halb"/"halbe" 0.5, "viertel" 0.25, "dreiviertel" 0.75,
     * "anderthalb"/"eineinhalb" 1.5, "zweieinhalb" 2.5.
     */
    fun parseAmount(word: String): Double? {
        val w = word.lowercase().trim()
        when (w) {
            "halb", "halbe", "halben", "halber", "einhalb" -> return 0.5
            "viertel" -> return 0.25
            "dreiviertel" -> return 0.75
            "anderthalb", "eineinhalb" -> return 1.5
        }
        if (w.endsWith("einhalb")) parse(w.removeSuffix("einhalb"))?.let { return it + 0.5 }
        return parse(w)?.toDouble()
    }

    /** "s w r drei" -> "swr3", "bayern drei" -> "bayern 3", "eins live" -> "1 live". */
    fun digitsAndLetters(text: String): String {
        val words = joinCompounds(text.lowercase()).split(Regex("\\s+")).filter { it.isNotEmpty() }
            .map { w -> parse(w)?.toString() ?: w }
        return squashSpelled(words)
    }
}
