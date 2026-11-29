package ai.pocket.heyclaude.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every key the composers can emit exists in the committed assets/prompts/<lang>/index.tsv
 * (generated from tools/voice-prompts/phrases.py), and every clip there is used.
 */
class PromptCoverageTest {

    private fun check(lang: String) {
        val index = PromptAssets.index(lang)
        val composer = Composer.forLang(lang)
        val used = HashSet<String>()
        val missing = sortedSetOf<String>()
        var n = 0
        for (u in PromptAssets.all()) {
            n++
            for (has in listOf(index::has, { _: String -> false })) {
                for (p in composer.compose(u, has)) {
                    if (p !is Part.Clip) continue
                    used += p.key
                    if (!index.has(p.key)) missing += "${p.key} ($u)"
                }
            }
        }
        assertTrue("$lang: keys without a clip: ${missing.take(20)}", missing.isEmpty())
        val orphans = index.keys - used
        assertTrue("$lang: clips no utterance uses: ${orphans.sorted().take(20)}", orphans.isEmpty())
        assertTrue("$lang: only $n utterances enumerated", n > 600_000)
    }

    @Test
    fun germanCoverage() = check("de")

    @Test
    fun englishCoverage() = check("en")

    @Test
    fun clipBudgetForTheFinalVoice() {
        assertTrue(PromptAssets.index("de").size <= 900)
        assertTrue(PromptAssets.index("en").size <= 700)
    }

    /** Both languages have the same keys, apart from how times and dates are built. */
    @Test
    fun languageParity() {
        val deOnly = Regex("""^(v\.hour|v\.ord|e\.month|e\.num)\..*|.*_dat$""")
        val enOnly = Regex("""^(v\.h12|e\.min_am|e\.min_pm|v\.month|e\.ord|e\.num)\..*""")
        val de = PromptAssets.index("de").keys.filterNot { deOnly.matches(it) }.toSortedSet()
        val en = PromptAssets.index("en").keys.filterNot { enOnly.matches(it) }.toSortedSet()
        assertEquals(de, en)
    }
}
