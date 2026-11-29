package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.util.Log

/**
 * Short tones on their own thread (static AudioTracks), with the output mode and gain of the
 * spoken answers, so they are audible at media volume 0 too. Never takes audio focus.
 */
internal object EarconPlayer {
    private val handler by lazy { Handler(HandlerThread("spot-earcon").apply { start() }.looper) }

    /** [onFail] runs on the tone thread when no AudioTrack could play [pcm]. */
    fun play(ctx: Context, pcm: Pcm, onFail: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        handler.post {
            var track: AudioTrack? = null
            try {
                val mode = SpeechPrefs.mode(app)
                SpeechOutput.ensureAudible(app, mode)
                val gain = SpeechPrefs.effectiveGain(app)
                val data = if (gain == 1f) pcm.samples else ShortArray(pcm.samples.size) {
                    (pcm.samples[it] * gain).toInt().coerceIn(-32768, 32767).toShort()
                }
                val t = AudioTrack.Builder()
                    .setAudioAttributes(SpeechPrefs.attributes(mode, speech = false))
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(pcm.rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(data.size * 2)
                    .build()
                track = t
                t.write(data, 0, data.size)
                t.play()
                handler.postDelayed({ t.release() }, pcm.ms + RELEASE_SLACK_MS)
            } catch (e: Exception) {
                Log.w(Constants.TAG, "Earcon failed", e)
                track?.release()
                onFail?.invoke()
            }
        }
    }

    private const val RELEASE_SLACK_MS = 150L
}
