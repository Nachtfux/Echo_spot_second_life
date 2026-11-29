package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import android.content.Context
import android.os.SystemClock
import android.util.Log
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/** What Vosk heard after the word: the best text ("" = nothing said) and the hypotheses, best first. */
data class Heard(val text: String, val alternatives: List<String> = emptyList())

/**
 * Offline speech-to-text for the command after the wake word. The Vosk model of the command
 * language ([Prefs.commandLang]) is pushed via adb to getExternalFilesDir(null)/[modelDir]
 * ("vosk-de" = vosk-model-small-de, "vosk-en" = vosk-model-small-en-us).
 */
object VoskRecognizer {
    private const val SAMPLE_RATE = 16000f
    private const val RATE = 16000
    /** Samples per acceptWaveForm call in the grammar pass (0.25 s). */
    private const val CHUNK = 4000

    /** Guards [model] while [recognize] uses it, so a language switch never closes it mid-use. */
    private val modelLock = Any()
    @Volatile private var model: Model? = null
    @Volatile private var modelLang: String? = null
    @Volatile private var loading = false

    /** Vosk model folder of a command language, inside getExternalFilesDir(null). */
    fun modelDir(lang: String): String = "vosk-$lang"

    val ready: Boolean get() = model != null

    /** Loads the Vosk model of [Prefs.commandLang] in the background (a few seconds on the Spot). */
    fun preload(ctx: Context) {
        val app = ctx.applicationContext
        val lang = Prefs.commandLang(app)
        if ((model != null && modelLang == lang) || loading) return
        val dir = File(app.getExternalFilesDir(null), modelDir(lang))
        if (!File(dir, "am").isDirectory) {
            Log.i(Constants.TAG, "Voice commands off: no Vosk model in $dir")
            return
        }
        loading = true
        Thread({
            try {
                val t0 = SystemClock.elapsedRealtime()
                val loaded = Model(dir.absolutePath)
                val old = synchronized(modelLock) {
                    model.also {
                        model = loaded
                        modelLang = lang
                    }
                }
                old?.close()
                Log.i(Constants.TAG, "Vosk model ${modelDir(lang)} ready in ${SystemClock.elapsedRealtime() - t0} ms")
            } catch (e: Throwable) {
                Log.e(Constants.TAG, "Vosk model ${modelDir(lang)} failed to load", e)
            } finally {
                loading = false
            }
            // The language changed while we were loading: load the right model now.
            if (Prefs.commandLang(app) != lang) VoiceCommands.preload(app)
        }, "vosk-load").start()
    }

    /** Loads the model of [lang] (already saved in [Prefs]), dropping the old one first. */
    fun setLanguage(ctx: Context, lang: String) {
        val app = ctx.applicationContext
        if (modelLang == lang) {
            preload(app)
            return
        }
        Thread({
            // Drop the old model first: it would recognise the wrong language. Off the main
            // thread because this waits for a recognize() that is still running.
            val old = synchronized(modelLock) {
                model.also {
                    model = null
                    modelLang = null
                }
            }
            old?.close()
            preload(app)
        }, "vosk-switch").start()
    }

    /**
     * Listens for one short command after the wake word. [read] fills the frame and returns
     * false on mic errors. Text "" if nothing was said within 2 s (a plain "Alexa"). A command
     * that stops mid-way ([CommandParser.isIncomplete], "stell einen Timer auf") gets up to 4 s
     * more and is joined with what follows; 8 s in all ([CaptureWindow]).
     *
     * When the text is no command ("palma fünf minuten") or only a one-word station ("radio shop"),
     * the same audio (kept in memory, at most 8 s, cleared afterwards) is decoded once more with
     * the command words only ([grammarPass]): "timer fünf minuten", "radio stopp".
     */
    fun recognize(frame: ShortArray, read: (ShortArray) -> Boolean, stop: () -> Boolean): Heard {
        synchronized(modelLock) {
            val m = model ?: return Heard("")
            val parser = VoiceCommands.parser
            val pcm = PcmBuffer((CaptureWindow.TOTAL_MS * RATE / 1000).toInt())
            try {
                val first = listen(m, parser, pcm, frame, read, stop)
                return if (stop()) first else grammarPass(m, parser, first, pcm)
            } finally {
                pcm.clear()
            }
        }
    }

    /** The first pass with the full vocabulary; every frame also goes to [pcm]. */
    private fun listen(
        m: Model, parser: CommandParser, pcm: PcmBuffer,
        frame: ShortArray, read: (ShortArray) -> Boolean, stop: () -> Boolean,
    ): Heard {
        val rec = Recognizer(m, SAMPLE_RATE)
        try {
            try {
                rec.setMaxAlternatives(VoskResults.MAX_ALTERNATIVES)
            } catch (e: Throwable) {
                Log.w(Constants.TAG, "Vosk alternatives unavailable", e)
            }
            // Time in the window is audio time (samples heard), not wall-clock time: test audio fed
            // faster than real time and a busy CPU must not cut "nothing said" short.
            val win = CaptureWindow({ parser.isIncomplete(it) }, 0L)
            var samples = 0L
            while (!stop()) {
                if (!read(frame)) break
                pcm.append(frame)
                samples += frame.size
                val now = samples * 1000L / RATE
                if (rec.acceptWaveForm(frame, frame.size)) {
                    win.final(VoskResults.heard(rec.result), now)?.let { return it }
                } else if (win.wantsPartial) {
                    win.partial(VoskResults.partial(rec.partialResult))
                }
                win.tick(now)?.let { return it }
                if (win.timedOut(now)) break
            }
            return win.finish(VoskResults.heard(rec.finalResult))
        } finally {
            rec.close()
        }
    }

    /**
     * [first] parsed to no command ([GrammarPass.wanted]): decode [pcm] again with [CommandGrammar]
     * (command words + "[unk]") and take that text when [GrammarPass.judge] accepts it. Free-form
     * names (artists, stations) never come from here. Any failure keeps [first].
     */
    private fun grammarPass(m: Model, parser: CommandParser, first: Heard, pcm: PcmBuffer): Heard {
        if (first.text.isEmpty()) return first
        return try {
            val parsed = parser.parseHeard(first)
            if (!GrammarPass.wanted(parsed)) return first
            val audioMs = pcm.millis(RATE)
            GrammarPass.skipReason(first, audioMs, pcm.overflow)?.let { why ->
                Log.i(Constants.TAG, "Grammar pass: '${first.text}' skipped ($why)")
                return first
            }
            val t0 = SystemClock.elapsedRealtime()
            val second = decode(m, CommandGrammar.json(parser.lang), pcm)
            val verdict = GrammarPass.judge(parser, first, second, parsed?.action)
            Log.i(
                Constants.TAG,
                "Grammar pass: '${first.text}' -> '$second' ($verdict) " +
                    "${SystemClock.elapsedRealtime() - t0} ms for $audioMs ms of audio",
            )
            if (verdict.accepted) GrammarPass.heard(first, second) else first
        } catch (e: Throwable) {
            Log.w(Constants.TAG, "Grammar pass failed", e)
            first
        }
    }

    /** All of [pcm] through a recognizer limited to [grammar]; its results joined. */
    private fun decode(m: Model, grammar: String, pcm: PcmBuffer): String {
        val rec = Recognizer(m, SAMPLE_RATE, grammar)
        try {
            val parts = ArrayList<String>()
            pcm.forEachChunk(ShortArray(CHUNK)) { chunk, n ->
                if (rec.acceptWaveForm(chunk, n)) parts.add(VoskResults.heard(rec.result).text)
            }
            parts.add(VoskResults.heard(rec.finalResult).text)
            return parts.filter { it.isNotEmpty() }.joinToString(" ")
        } finally {
            rec.close()
        }
    }
}
