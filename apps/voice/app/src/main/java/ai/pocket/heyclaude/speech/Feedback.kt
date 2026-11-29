package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Short non-speech cues. */
enum class Earcon { LISTEN, ACK, NACK, VOLUME }

/** How Spot Voice answers: spoken [Utterance]s and [Earcon]s. */
interface Feedback {
    val isSpeaking: Boolean

    /** Async. [done] is always called once, on the main thread (also when speech is off or missing). */
    fun speak(u: Utterance, done: (() -> Unit)? = null)

    /** Raw prompt keys, for auditions and QA (SAY hook). Same [done] rule as [speak]. */
    fun speakKeys(keys: List<String>, done: (() -> Unit)? = null)

    fun earcon(kind: Earcon)

    fun stop()
}

/** The active [Feedback]; [init] installs the real speech output. */
object Speech {
    @Volatile var feedback: Feedback = ToneFeedback

    fun init(ctx: Context) {
        // Prompt clips + synthesized earcons (PromptFeedback); ToneFeedback stays if that fails.
        SpeechDebug.register()
        try {
            val fb = feedback as? PromptFeedback ?: PromptFeedback(ctx.applicationContext)
            feedback = fb
            fb.warmUp()
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Speech output unavailable, using tones", e)
            feedback = ToneFeedback
        }
    }
}

/**
 * Interim feedback with the v1.0 ToneGenerator tones: LISTEN = beep, ACK, NACK, VOLUME = ACK.
 * [speak] plays NACK for [Utterance.Error] / [Utterance.NotUnderstood], else ACK.
 */
object ToneFeedback : Feedback {
    private val main by lazy { Handler(Looper.getMainLooper()) }

    override val isSpeaking: Boolean get() = false

    override fun speak(u: Utterance, done: (() -> Unit)?) {
        earcon(if (u is Utterance.Error || u === Utterance.NotUnderstood) Earcon.NACK else Earcon.ACK)
        done?.let { main.post(it) }
    }

    override fun speakKeys(keys: List<String>, done: (() -> Unit)?) {
        earcon(Earcon.ACK)
        done?.let { main.post(it) }
    }

    override fun earcon(kind: Earcon) = tone(
        when (kind) {
            Earcon.LISTEN -> ToneGenerator.TONE_PROP_BEEP
            Earcon.NACK -> ToneGenerator.TONE_PROP_NACK
            Earcon.ACK, Earcon.VOLUME -> ToneGenerator.TONE_PROP_ACK
        },
    )

    override fun stop() {}

    private fun tone(type: Int, ms: Int = 120) {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            tg.startTone(type, ms)
            main.postDelayed({ tg.release() }, ms + 200L)
        } catch (e: Exception) {
            Log.w(Constants.TAG, "tone failed", e)
        }
    }
}
