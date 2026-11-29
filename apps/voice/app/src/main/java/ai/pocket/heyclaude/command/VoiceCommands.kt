package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Prefs
import android.content.Context

/**
 * Short commands right after the wake word, recognised OFFLINE on the Spot: [VoskRecognizer]
 * turns speech into text, the [CommandParser] of the command language ([Prefs.commandLang])
 * turns it into an [Action], [CommandExecutor] runs it. This object keeps the language state:
 *   music  – "spiel Queen" / "play Queen", "Pause", "weiter" / "resume", "nächstes Lied" / "next"
 *   radio  – "spiel SWR3", "Radio Bayern drei" / "radio BBC one", "Radio aus" / "radio off"
 *   timer  – "Timer zehn Minuten" / "set a timer for ten minutes"; alarm – "Wecker um halb sieben" /
 *            "wake me up at half past six"
 */
object VoiceCommands {
    /** Parser of the current command language (set by [preload] / [setLanguage]). */
    @Volatile var parser: CommandParser = GermanParser
        private set

    /** Vosk model folder of a command language, inside getExternalFilesDir(null). */
    fun modelDir(lang: String): String = VoskRecognizer.modelDir(lang)

    /** Picks the parser of [Prefs.commandLang] and loads its Vosk model in the background. */
    fun preload(ctx: Context) {
        parser = CommandParser.forLang(Prefs.commandLang(ctx.applicationContext))
        VoskRecognizer.preload(ctx)
    }

    /** Switches the command language (Prefs + parser) and loads that language's Vosk model. */
    fun setLanguage(ctx: Context, lang: String) {
        val app = ctx.applicationContext
        Prefs.setCommandLang(app, lang)
        parser = CommandParser.forLang(lang)
        VoskRecognizer.setLanguage(app, lang)
    }

    val ready: Boolean get() = VoskRecognizer.ready

    /** Parses with the current command language's [CommandParser]. */
    fun parse(raw: String): Action? = parser.parse(raw)

    /** Best text first, then the alternatives (see [parseHeard]). */
    fun parseHeard(h: Heard): ParsedHeard? = parser.parseHeard(h)

    fun looksLikeCommand(text: String): Boolean = parser.looksLikeCommand(text)

    fun isIncomplete(text: String): Boolean = parser.isIncomplete(text)
}
