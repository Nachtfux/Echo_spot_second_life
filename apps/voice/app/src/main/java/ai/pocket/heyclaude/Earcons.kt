package ai.pocket.heyclaude

import ai.pocket.heyclaude.speech.EarconPlayer
import ai.pocket.heyclaude.speech.Pcm
import ai.pocket.heyclaude.speech.Tones
import android.content.Context

/**
 * Short tones of assistant conversations that tell you what the Spot does without looking at it,
 * from the same family as the voice command earcons ([Tones]):
 * - [listenOn]: rising pair, "I hear you" (wake word, continue, interrupt), the same sound as
 *   the command word's LISTEN
 * - [listenOff]: the same pair falling, "parked": the assistant's mic is off, say "Hey Claude" to go on
 * - [end]: three falling notes, the conversation is over
 *
 * Synthesized soft bell tones, played like the spoken answers (speech output mode and gain, so
 * they are audible at media volume 0). Switched off with `SET_THRESHOLD --ez earcons false`.
 */
object Earcons {
    private val on by lazy { Tones.listen() }
    private val off by lazy { Tones.pause() }
    private val bye by lazy { Tones.end() }

    fun listenOn(ctx: Context) = play(ctx, on)

    fun listenOff(ctx: Context) = play(ctx, off)

    fun end(ctx: Context) = play(ctx, bye)

    private fun play(ctx: Context, pcm: Pcm) {
        if (!Prefs.earcons(ctx)) return
        EarconPlayer.play(ctx, pcm)
    }
}
