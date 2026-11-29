package ai.pocket.heyclaude

import ai.pocket.heyclaude.speech.EarconPlayer
import ai.pocket.heyclaude.speech.Pcm
import ai.pocket.heyclaude.speech.Tones
import android.content.Context

/**
 * Short tones of assistant conversations that tell you what the Spot does without looking at it:
 * - [listenOn]: high tone, "I hear you" (wake word, continue, interrupt)
 * - [listenOff]: low tone, "parked": the assistant's mic is off, say "Hey Claude" to go on
 * - [end]: falling pair, the conversation is over
 *
 * Synthesized soft bell tones, played like the spoken answers (speech output mode and gain, so
 * they are audible at media volume 0). Switched off with `SET_THRESHOLD --ez earcons false`.
 */
object Earcons {
    private val on by lazy { Tones.sequence(listOf(880.0 to 110)) }
    private val off by lazy { Tones.sequence(listOf(440.0 to 170)) }
    private val bye by lazy { Tones.sequence(listOf(660.0 to 110, 440.0 to 170)) }

    fun listenOn(ctx: Context) = play(ctx, on)

    fun listenOff(ctx: Context) = play(ctx, off)

    fun end(ctx: Context) = play(ctx, bye)

    private fun play(ctx: Context, pcm: Pcm) {
        if (!Prefs.earcons(ctx)) return
        EarconPlayer.play(ctx, pcm)
    }
}
