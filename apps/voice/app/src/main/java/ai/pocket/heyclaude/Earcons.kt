package ai.pocket.heyclaude

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Short tones that tell you what the Spot does without looking at it:
 * - [listenOn]: high beep, "I hear you" (wake word, continue, interrupt)
 * - [listenOff]: low beep, "parked": the assistant's mic is off, say "Hey Claude" to go on
 * - [end]: falling double beep, the conversation is over
 *
 * Generated as sine tones (no audio files). Switched off with `SET_THRESHOLD --ez earcons false`.
 */
object Earcons {
    private const val SR = 16_000
    private const val GAP_MS = 40
    private const val LEVEL = 0.25          // of full scale; the Spot's speaker is loud

    fun listenOn(ctx: Context) = play(ctx, listOf(880.0 to 110))

    fun listenOff(ctx: Context) = play(ctx, listOf(440.0 to 170))

    fun end(ctx: Context) = play(ctx, listOf(660.0 to 110, 440.0 to 170))

    private fun play(ctx: Context, notes: List<Pair<Double, Int>>) {
        if (!Prefs.earcons(ctx)) return
        Thread({
            var track: AudioTrack? = null
            try {
                val gap = SR * GAP_MS / 1000
                val total = notes.sumOf { SR * it.second / 1000 } + gap * (notes.size - 1)
                val pcm = ShortArray(total)
                var i = 0
                val ramp = SR * 0.008                  // 8 ms fade in/out, no clicks
                notes.forEachIndexed { k, (freq, ms) ->
                    val n = SR * ms / 1000
                    for (j in 0 until n) {
                        val env = min(1.0, min(j, n - j) / ramp)
                        pcm[i++] = (sin(2 * PI * freq * j / SR) * env * LEVEL * Short.MAX_VALUE).toInt().toShort()
                    }
                    if (k < notes.size - 1) i += gap
                }
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SR)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(total * 1000L / SR + 100)
            } catch (e: Exception) {
                Log.w(Constants.TAG, "Earcon failed", e)
            } finally {
                try {
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }, "heyclaude-earcon").start()
    }
}
