package ai.pocket.heyclaude.command

/**
 * English number words as Vosk (vosk-model-small-en-us) writes them: "ten", "twenty five",
 * "one hundred", "a hundred and twenty" (0..999).
 */
object EnglishNumbers {
    private val UNITS = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
    )
    private val TEENS = mapOf(
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
    )
    private val TENS = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
        "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )

    private val COMPOUND = Regex(
        "\\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)[ -](one|two|three|four|five|six|seven|eight|nine)\\b",
    )
    private val HUNDRED = Regex(
        "\\b(?:(a|one|two|three|four|five|six|seven|eight|nine) )?hundred(?:(?: and)? ([a-z]+(?:-[a-z]+)?|\\d{1,2}))?\\b",
    )

    /**
     * "twenty five" -> "twenty-five", so every number below 100 is a single token; hundreds
     * become digits ("a hundred and twenty" -> "120", "one hundred" -> "100").
     */
    fun joinCompounds(text: String): String {
        val t = COMPOUND.replace(text) { it.groupValues[1] + "-" + it.groupValues[2] }
        if (!t.contains("hundred")) return t
        return HUNDRED.replace(t) { m ->
            val factor = when (val f = m.groupValues[1]) {
                "", "a" -> 1
                else -> UNITS[f] ?: 1
            }
            val restWord = m.groupValues[2]
            val rest = if (restWord.isEmpty()) null else below100(restWord)?.takeIf { it > 0 }
            when {
                rest != null -> (factor * 100 + rest).toString()
                // "hundred and" + a word that is no number: keep that word.
                restWord.isNotEmpty() -> (factor * 100).toString() + m.value.substring(m.value.indexOf("hundred") + 7)
                else -> (factor * 100).toString()
            }
        }
    }

    /** "7", "seven", "twenty-five", "hundred", "120" -> Int; anything else -> null. */
    fun parse(word: String): Int? {
        val w = word.lowercase().trim()
        w.toIntOrNull()?.let { return it.takeIf { n -> n >= 0 } }
        if (w == "hundred") return 100
        return below100(w)
    }

    private fun below100(w: String): Int? {
        w.toIntOrNull()?.let { return it.takeIf { n -> n in 0..99 } }
        UNITS[w]?.let { return it }
        TEENS[w]?.let { return it }
        TENS[w]?.let { return it }
        val dash = w.indexOf('-')
        if (dash > 0) {
            val t = TENS[w.substring(0, dash)]
            val u = UNITS[w.substring(dash + 1)]
            if (t != null && u != null && u > 0) return t + u
        }
        return null
    }

    /** "b b c radio one" -> "bbc radio 1", "k e x p" -> "kexp". */
    fun digitsAndLetters(text: String): String {
        val words = joinCompounds(text.lowercase()).split(Regex("\\s+")).filter { it.isNotEmpty() }
            .map { w -> parse(w)?.toString() ?: w }
        return squashSpelled(words)
    }
}
