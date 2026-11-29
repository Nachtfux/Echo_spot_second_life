package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.command.Action.Alarm
import ai.pocket.heyclaude.command.Action.Pause
import ai.pocket.heyclaude.command.Action.Play
import ai.pocket.heyclaude.command.Action.PlaySearch
import ai.pocket.heyclaude.command.Action.RadioResume
import ai.pocket.heyclaude.command.Action.TimerCancel
import org.junit.Test

/** The cheap text fixes for what Vosk mishears: split compounds, stray leading article, "weg mich". */
class TextNormalizerTest {

    private val splits = mapOf("spielmusik" to "spiel musik", "spielradio" to "spiel radio")

    @Test
    fun splitWords() = assertTable(
        listOf(
            "spielmusik von den toten hosen" to "spiel musik von den toten hosen",
            "bitte spielradio" to "bitte spiel radio",
            "spielmusik" to "spiel musik",
            "spiel musik" to "spiel musik",
            "spielmusiken" to "spielmusiken",
            "kinderspielmusik" to "kinderspielmusik",
            "" to "",
        ),
    ) { TextNormalizer.splitWords(it, splits) }

    @Test
    fun dropFirstWord() = assertTable(
        listOf<Pair<String, String?>>(
            "die pause" to "pause",
            "der timer aus" to "timer aus",
            "die" to null,
            "dieser timer" to null,
            "pause" to null,
            "" to null,
        ),
    ) { TextNormalizer.dropFirstWord(it, setOf("die", "der")) }

    @Test
    fun germanParserUsesThem() = assertTable(
        listOf(
            "spielmusik von den toten hosen" to PlaySearch("toten hosen", SearchKind.ARTIST),
            "Spielmusik von Queen" to PlaySearch("queen", SearchKind.ARTIST),
            "spielmusik" to Play,
            "spielradio" to RadioResume,
            // a leading "die"/"der" only goes when the rest is a command without a name
            "die pause" to Pause,
            "alexa die pause" to Pause,
            "der stopp" to Pause,
            "die weiter" to Play,
            "der timer stoppen" to TimerCancel,
            "die beatles" to null,
            "der sender ist gut" to null,
            "die toten hosen" to null,
            // "weck mich" heard as "weg mich"
            "weg mich morgen um halb sieben" to Alarm(6, 30),
            "weg mich um sieben" to Alarm(7, 0),
        ),
    ) { GermanParser.parse(it) }
}
