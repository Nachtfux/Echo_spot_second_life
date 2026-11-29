package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Spoken answers from recorded prompt clips (assets/prompts/<lang>/) in the command language,
 * plus synthesized earcons, all through [SpeechPrefs]' output mode. When speech is off or a
 * clip is missing it answers like [ToneFeedback] (ACK, NACK for errors) with our own tones.
 */
internal class PromptFeedback(private val app: Context) : Feedback {
    private val player = SpeechPlayer(app)
    private val stores = ConcurrentHashMap<String, PromptStore>()
    private val tones = ConcurrentHashMap<Earcon, Pcm>()
    private val main = Handler(Looper.getMainLooper())

    override val isSpeaking: Boolean get() = player.isSpeaking

    fun store(lang: String): PromptStore = stores.getOrPut(lang) { PromptStore(app.assets, lang) }

    /** Synthesizes the earcons and decodes the most common clips of the command language ahead. */
    fun warmUp() {
        Thread({
            Earcon.entries.forEach { tone(it) }
            player.predecode(store(Prefs.commandLang(app)), COMMON_KEYS)
        }, "spot-speech-warmup").start()
    }

    override fun speak(u: Utterance, done: (() -> Unit)?) = speak(u, Prefs.commandLang(app)) { done?.invoke() }

    /** [speak] in [lang]; [done] gets the playback stats (null when nothing was spoken). */
    fun speak(u: Utterance, lang: String, done: (SpeechPlayer.Stats?) -> Unit) {
        val store = store(lang)
        if (!SpeechPrefs.on(app)) return fallback(u, done)
        val parts = Composer.forLang(lang).compose(u, store::has)
        val missing = parts.filterIsInstance<Part.Clip>().map { it.key }.filterNot(store::has)
        if (missing.isNotEmpty()) {
            Log.w(Constants.TAG, "Speech: no clips $missing for $u ($lang)")
            return fallback(u, done)
        }
        play(store, parts, u.toString()) { s ->
            // No AudioTrack, no clip decoded: at least the tone.
            if (s != null && s.audioMs == 0 && !s.stopped) earcon(toneFor(u))
            done(s)
        }
    }

    override fun speakKeys(keys: List<String>, done: (() -> Unit)?) =
        speakKeys(keys, Prefs.commandLang(app)) { done?.invoke() }

    /** Raw keys in [lang]; "~300" is a 300 ms pause. Unknown keys are skipped. */
    fun speakKeys(keys: List<String>, lang: String, done: (SpeechPlayer.Stats?) -> Unit) {
        val store = store(lang)
        val parts = keys.mapNotNull { k ->
            if (k.startsWith("~")) {
                k.drop(1).toIntOrNull()?.let { Part.Pause(it.coerceIn(0, 5000)) }
            } else if (store.has(k)) {
                Part.Clip(k)
            } else {
                Log.w(Constants.TAG, "Speech: unknown key '$k' ($lang)")
                null
            }
        }
        if (parts.none { it is Part.Clip }) {
            main.post { done(null) }
            return
        }
        play(store, parts, "keys", done)
    }

    override fun earcon(kind: Earcon) {
        if (!Prefs.earcons(app)) return
        EarconPlayer.play(app, tone(kind)) { ToneFeedback.earcon(kind) }
    }

    override fun stop() = player.stop()

    private fun play(store: PromptStore, parts: List<Part>, label: String, done: (SpeechPlayer.Stats?) -> Unit) {
        player.speak(store, parts) { s ->
            Log.i(
                Constants.TAG,
                "Speech $label [${parts.joinToString(" ")}] (${store.lang}) first=${s.firstMs}ms total=${s.totalMs}ms " +
                    "audio=${s.audioMs}ms underruns=${s.underruns}" + (if (s.stopped) " stopped" else "") +
                    if (s.failed) " failed" else "",
            )
            done(s)
        }
    }

    private fun fallback(u: Utterance, done: (SpeechPlayer.Stats?) -> Unit) {
        earcon(toneFor(u))
        main.post { done(null) }
    }

    private fun toneFor(u: Utterance) =
        if (u is Utterance.Error || u === Utterance.NotUnderstood) Earcon.NACK else Earcon.ACK

    private fun tone(kind: Earcon): Pcm = tones.getOrPut(kind) { Tones.earcon(kind) }

    companion object {
        /** Decoded at start: the lead-ins and short answers heard most. */
        val COMMON_KEYS = listOf(
            "s.ok", "s.not_understood", "p.timer_set", "p.time", "p.timer_left", "s.timer_cancelled",
            "p.alarm_set.tomorrow", "s.alarm_cancelled", "s.err.generic", "s.err.spotify_failed",
        )
    }
}
