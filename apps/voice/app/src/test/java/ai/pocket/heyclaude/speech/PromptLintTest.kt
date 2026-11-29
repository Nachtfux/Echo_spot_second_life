package ai.pocket.heyclaude.speech

import org.junit.Assert.assertTrue
import org.junit.Test

/** The committed prompt texts never say a wake word and stay speakable (same rules as phrases.py). */
class PromptLintTest {
    private val banned = listOf("alexa", "alex", "jarvis", "claude", "chatgpt", "alles klar")

    @Test
    fun noWakeWordsAndNoDigits() {
        val problems = mutableListOf<String>()
        for (lang in PromptAssets.LANGS) {
            val index = PromptAssets.index(lang)
            for (k in index.keys) {
                val e = index[k]!!
                val text = e.text
                if (text.isNullOrBlank()) {
                    problems += "$lang/$k: no text"
                    continue
                }
                val low = text.lowercase()
                banned.filter { it in low }.forEach { problems += "$lang/$k: '$it' in '$text'" }
                if (text.any { it.isDigit() }) problems += "$lang/$k: digits in '$text'"
                val final = k[0] in "swe"
                if (final != (text.endsWith(".") || text.endsWith("?") || text.endsWith("!")) &&
                    !text.endsWith("a.m.") && !text.endsWith("p.m.")
                ) {
                    problems += "$lang/$k: sentence end does not match the key kind: '$text'"
                }
                if (e.ms <= 0 || e.ms > 10_000) problems += "$lang/$k: length ${e.ms} ms"
                if (!Regex("^[0-9a-f]{64}$").matches(e.sha256)) problems += "$lang/$k: bad sha256"
            }
        }
        assertTrue(problems.take(20).joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun germanUmlautsAreWritten() {
        val index = PromptAssets.index("de")
        val texts = index.keys.mapNotNull { index[it]?.text }
        assertTrue(texts.any { "ü" in it } && texts.any { "ä" in it } && texts.any { "ß" in it })
        assertTrue(texts.none { Regex("""(?i)\b(fuer|ueber|laeuft|schoen|dreissig)""").containsMatchIn(it) })
    }
}
