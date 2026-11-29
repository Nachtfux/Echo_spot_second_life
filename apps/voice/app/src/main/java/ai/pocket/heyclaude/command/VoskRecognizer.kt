package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import android.content.Context
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/** What Vosk heard after the word: the best text ("" = nothing said) and other hypotheses. */
data class Heard(val text: String, val alternatives: List<String> = emptyList())

/**
 * Offline speech-to-text for the command after the wake word. The Vosk model of the command
 * language ([Prefs.commandLang]) is pushed via adb to getExternalFilesDir(null)/[modelDir]
 * ("vosk-de" = vosk-model-small-de, "vosk-en" = vosk-model-small-en-us).
 */
object VoskRecognizer {
    private const val SAMPLE_RATE = 16000f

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
     * Listens for one short utterance after the wake word. [read] fills the frame and returns
     * false on mic errors. Text "" if nothing was said (a plain "Hey Claude").
     */
    fun recognize(frame: ShortArray, read: (ShortArray) -> Boolean, stop: () -> Boolean): Heard {
        synchronized(modelLock) {
            val m = model ?: return Heard("")
            val rec = Recognizer(m, SAMPLE_RATE)
            try {
                val start = SystemClock.elapsedRealtime()
                var spoke = false
                while (!stop()) {
                    if (!read(frame)) break
                    val now = SystemClock.elapsedRealtime()
                    if (rec.acceptWaveForm(frame, frame.size)) {
                        val text = textOf(rec.result, "text")
                        if (text.isNotEmpty()) return Heard(text)
                    } else if (!spoke && textOf(rec.partialResult, "partial").isNotEmpty()) {
                        spoke = true
                    }
                    if (!spoke && now - start > 2_000) return Heard("")   // nothing said after the wake word
                    if (now - start > 7_000) break                          // cap long utterances
                }
                return Heard(textOf(rec.finalResult, "text"))
            } finally {
                rec.close()
            }
        }
    }

    private fun textOf(json: String, key: String): String =
        try {
            JSONObject(json).optString(key, "").trim()
        } catch (_: Exception) {
            ""
        }
}
