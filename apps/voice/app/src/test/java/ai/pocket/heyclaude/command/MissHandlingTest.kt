package ai.pocket.heyclaude.command

import org.junit.Test

/**
 * [CommandParser.looksLikeCommand] (a miss says "not understood" only for command-like speech) and
 * [CommandParser.isIncomplete] (listen a little longer when the argument is missing).
 */
class MissHandlingTest {

    @Test
    fun germanLooksLikeCommand() = assertTable(
        listOf(
            "spiel queen" to true,
            "mach das licht an" to true,
            "stell den fernseher leiser" to true,
            "timer auf sieben uhr" to true,
            "wecker morgen" to true,
            "radio schlumpf" to true,
            "lautstärke" to true,
            "wie wird das wetter in paris" to true,
            "um wie viel uhr kommt der zug" to true,
            "spotify" to true,
            "das habe ich nicht verstanden" to false,
            "ich gehe jetzt einkaufen" to false,
            "hast du das gesehen" to false,
            "ja genau" to false,
            "wie geht es dir" to false,
            "erzähl mir einen witz" to false,
            "" to false,
            "alexa" to false,
        ),
        GermanParser::looksLikeCommand,
    )

    @Test
    fun germanIncomplete() = assertTable(
        listOf(
            "spiel" to true,
            "spiele" to true,
            "spiel mal" to true,
            "spiel das lied" to true,
            "spiel musik von" to true,
            "spiel lieder von" to true,
            "stell einen timer" to true,
            "stell einen timer auf" to true,
            "timer" to true,
            "timer auf" to true,
            "wecker" to true,
            "wecker stellen" to true,
            "stell den wecker auf" to true,
            "weck mich" to true,
            "weck mich um" to true,
            "radio" to true,
            "lautstärke" to true,
            "stell die lautstärke auf" to true,
            "schlaftimer" to true,
            "alexa spiel" to true,
            "spiel queen" to false,
            "timer fünf minuten" to false,
            "radio aus" to false,
            "wecker um sieben" to false,
            "lautstärke fünf" to false,
            "wie spät ist es" to false,
            "das habe ich nicht verstanden" to false,
            "ich weiß nicht" to false,
            "" to false,
        ),
        GermanParser::isIncomplete,
    )

    @Test
    fun englishLooksLikeCommand() = assertTable(
        listOf(
            "play queen" to true,
            "turn on the lights" to true,
            "set the thermostat" to true,
            "timer at seven" to true,
            "what time does the store open" to true,
            "volume" to true,
            "i didn't understand that" to false,
            "i'm going shopping" to false,
            "did you see that" to false,
            "how are you" to false,
            "tell me a joke" to false,
            "" to false,
        ),
        EnglishParser::looksLikeCommand,
    )

    @Test
    fun englishIncomplete() = assertTable(
        listOf(
            "play" to true,
            "play the song" to true,
            "play some music by" to true,
            "set a timer" to true,
            "set a timer for" to true,
            "set an alarm" to true,
            "set an alarm for" to true,
            "wake me up at" to true,
            "timer" to true,
            "alarm" to true,
            "volume" to true,
            "set the volume to" to true,
            "turn the radio" to true,
            "play queen" to false,
            "set a timer for five minutes" to false,
            "volume five" to false,
            "what time is it" to false,
            "i don't know" to false,
            "" to false,
        ),
        EnglishParser::isIncomplete,
    )

    @Test
    fun alternatives() = assertTable(
        listOf<Pair<String, ParsedHeard?>>(
            "best" to ParsedHeard(Action.TimerCancel, "timer aus"),
            "alt" to ParsedHeard(Action.Alarm(7, 0), "wecker um sieben"),
            "none" to null,
        ),
    ) { case ->
        val heard = when (case) {
            "best" -> Heard("timer aus", listOf("timer aus", "timer raus"))
            "alt" -> Heard("wecker um sie ben", listOf("wecker um sie ben", "wecker um sieben"))
            else -> Heard("ich gehe einkaufen", listOf("ich gehe einkaufen", "ich gehe ein kaufen"))
        }
        GermanParser.parseHeard(heard)
    }
}
