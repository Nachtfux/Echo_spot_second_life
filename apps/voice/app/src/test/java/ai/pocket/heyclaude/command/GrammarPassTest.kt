package ai.pocket.heyclaude.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [GrammarPass]: when the grammar pass runs and whether its text replaces the first pass.
 * Most rows are real first-pass / grammar-pass pairs of vosk-model-small-de-0.15 on synthetic
 * speech (macOS voices), commands and room talk.
 */
class GrammarPassTest {

    private fun verdict(parser: CommandParser, first: String, second: String): String {
        val v = GrammarPass.judge(parser, Heard(first, listOf(first)), second)
        return if (v.accepted) "accepted" else v.reason
    }

    @Test
    fun germanAccepted() = assertTable(
        listOf(
            "palma fünf minuten|timer fünf minuten",
            "heimat zwei minuten|timer zwei minuten",
            "heime eineinhalb minuten|timer eineinhalb minuten",
            "palma stoppen|timer stoppen",
            "shop|stopp",
            "hause|pause",
            "droge|ruhe",
            "runge|ruhe",
            "schon an|ton an",
            "radio shop|radio stopp",
            "gelöscht den wecker|lösch den wecker",
            "löscht den wecker|lösch den wecker",
            "die bricht den timer ab|brich den timer ab",
            "bricht den timer ab|brich den timer ab",
            "die warm ist es draußen|wie warm ist es draußen",
            "wie waren ist es draußen|wie warm ist es draußen",
            "stell einen palma auf zehn minuten|stell einen timer auf zehn minuten",
        ).map { it to "accepted" },
    ) { row -> row.split('|').let { verdict(GermanParser, it[0], it[1]) } }

    @Test
    fun germanRejected() = assertTable(
        listOf(
            // Room talk: the grammar text is no command, or shares too little with what was said.
            "und dann hat sie gesagt dass wir morgen kommen|dann sagt morgen" to "no command",
            "und dann hat sie gesagt dass wir morgen kommen|wie wird es morgen" to "shares 1 of 9 words",
            "ich glaube der timer ist kaputt gegangen heute|der timer ist aus" to "shares 3 of 8 words",
            "ja klar|jacke na" to "no key word in common",
            "mit schneiden|mit schneit" to "no key word in common",
            "jetzt aufrufen|jetzt ruhe" to "no key word in common",
            "mama kommt gleich|nochmal kommt nein" to "no key word in common",
            "hypothesen super gut|mute höchste stoppe gut" to "no key word in common",
            "timer wir leider werden|timer wir leiser mir" to "key words leiser not in first pass",
            "da du weg warst|timer weg warst" to "key words timer/weg not in first pass",
            "hast du das gesehen|hast du das wetter" to "no shared content word",
            "kannst du mal das fenster aufmachen|kannst du mal das radio ausmachen" to "no shared content word",
            "hm|stell den wecker auf sieben uhr" to "6 words for 1",
            // Part of it was no command word.
            "timer blabla minuten|timer [unk] minuten" to "unknown word",
            "spiel musik von den ton hoch|[unk]" to "unknown word",
            "eh|" to "nothing",
            // Names need the first pass.
            "radio bayern drei|radio bei ja drei" to "free-form Radio(bei ja drei)",
            "spielt wem|spiel musik von den ton hoch" to "free-form PlaySearch(artist:ton hoch)",
        ),
    ) { row -> row.split('|').let { verdict(GermanParser, it[0], it[1]) } }

    @Test
    fun english() = assertTable(
        listOf(
            "pours|pause" to "accepted",
            "set a time for five minutes|set a timer for five minutes" to "accepted",
            "cancel the time her|cancel the timer" to "accepted",
            "and then she said we will come tomorrow|what's the weather tomorrow" to "shares 1 of 8 words",
            "can you do it for me|can you stop it for me" to "no shared content word",
            "play some|play something by [unk]" to "unknown word",
        ),
    ) { row -> row.split('|').let { verdict(EnglishParser, it[0], it[1]) } }

    @Test
    fun oneWordStation() = assertTable(
        listOf(
            "radio shop|radio stopp" to "accepted",
            "radio staub|radio stopp" to "accepted",
            "radio los|radio aus" to "accepted",
            "radio antenne|radio an" to "first pass has Radio(antenne)",
            "radio bob|radio lauter" to "first pass has Radio(bob)",
            "radio fritz|radio früh" to "free-form Radio(früh)",
        ),
    ) { row ->
        val (first, second) = row.split('|')
        val parsed = GermanParser.parseHeard(Heard(first))
        val v = GrammarPass.judge(GermanParser, Heard(first), second, parsed?.action)
        if (v.accepted) "accepted" else v.reason
    }

    @Test
    fun wanted() = assertTable(
        listOf(
            "palma fünf minuten" to true,
            "radio shop" to true,
            "radio bayern drei" to false,
            "radio eins" to false,
            "spiel queen" to false,
            "timer fünf minuten" to false,
            "stopp" to false,
        ),
    ) { GrammarPass.wanted(GermanParser.parseHeard(Heard(it))) }

    @Test
    fun skip() = assertTable(
        listOf<Pair<String, String?>>(
            "palma fünf minuten|2500|false" to null,
            "|1000|false" to "nothing heard",
            "palma fünf minuten|6000|false" to null,
            "palma fünf minuten|6001|false" to "6001 ms of audio",
            "palma fünf minuten|3000|true" to "3000 ms of audio",
            "eins zwei drei vier fünf sechs sieben acht neun zehn|3000|false" to null,
            "eins zwei drei vier fünf sechs sieben acht neun zehn elf|3000|false" to "11 words",
        ),
    ) { row -> row.split('|').let { GrammarPass.skipReason(Heard(it[0]), it[1].toLong(), it[2].toBoolean()) } }

    @Test
    fun keyWords() = assertTable(
        listOf(
            "timer fünf minuten" to setOf("fünf"),
            "brich den timer ab" to setOf("brich", "timer", "ab"),
            "wie warm ist es draußen" to setOf("wie", "warm"),
            "mit schneit" to setOf("schneit"),
            "ton an" to setOf("ton", "an"),
        ),
    ) { text -> GrammarPass.keyWords(GermanParser, text.split(' '), GermanParser.parse(text)!!) }

    @Test
    fun acceptedTextReplacesTheFirstPass() {
        val first = Heard("palma fünf minuten", listOf("palma fünf minuten", "palme fünf minuten", "palma fünf mieten"))
        val h = GrammarPass.heard(first, "timer fünf minuten")
        assertEquals(Heard("timer fünf minuten", listOf("timer fünf minuten", "palma fünf minuten", "palme fünf minuten")), h)
        assertEquals(ParsedHeard(Action.Timer(300), "timer fünf minuten"), GermanParser.parseHeard(h))
        assertNull(GermanParser.parseHeard(first))
        assertEquals(Heard("stopp", listOf("stopp", "shop")), GrammarPass.heard(Heard("shop"), "stopp"))
    }
}
