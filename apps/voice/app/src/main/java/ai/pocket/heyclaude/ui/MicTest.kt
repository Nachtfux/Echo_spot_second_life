package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.wake.OpenWakeWordDetector
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import kotlin.math.sqrt

/**
 * Counts like the listener: the word counts as detected when the score stays at or above
 * [threshold] for [frames] consecutive frames. After a detection the score has to drop below the
 * threshold again before the next one counts. Plain Kotlin (see MicTestTest).
 */
class TriggerCounter(private val threshold: Float, private val frames: Int) {
    private var above = 0
    private var armed = true

    /** Feeds one frame's score; true exactly on the frame that completes a detection. */
    fun feed(score: Float): Boolean {
        if (score < threshold) {
            above = 0
            armed = true
            return false
        }
        if (!armed) return false
        above++
        if (above >= frames.coerceAtLeast(1)) {
            above = 0
            armed = false
            return true
        }
        return false
    }
}

/**
 * The microphone test: its own AudioRecord and wake word detector, so it only works while the
 * listener is stopped (both would need the microphone). Results are polled by the screen.
 */
class MicTest(private val appCtx: Context) {
    enum class Failure { NONE, MIC, OTHER }

    @Volatile var running = false
        private set
    /** RMS level of the last frame, 0..1. */
    @Volatile var level = 0f
        private set
    @Volatile var score = 0f
        private set
    @Volatile var detections = 0
        private set
    /** elapsedRealtime of the last detection, 0 = none yet. */
    @Volatile var lastDetectionAt = 0L
        private set
    @Volatile var failure = Failure.NONE
        private set

    private var thread: Thread? = null

    /**
     * Starts listening for the word of [wakeModelFile], or for the command word [commandModel] when
     * set (like the listener in command-word modes), counting with [threshold] / [frames].
     */
    @SuppressLint("MissingPermission")
    fun start(wakeModelFile: String, commandModel: String?, threshold: Float, frames: Int) {
        if (running) return
        failure = Failure.NONE
        detections = 0
        lastDetectionAt = 0L
        running = true
        thread = Thread({ loop(wakeModelFile, commandModel, TriggerCounter(threshold, frames)) }, "HeyClaude-mictest")
            .apply { start() }
    }

    fun stop() {
        running = false
        thread?.let {
            try {
                it.join(1_000)
            } catch (_: InterruptedException) {
            }
        }
        thread = null
    }

    @SuppressLint("MissingPermission")
    private fun loop(wakeModelFile: String, commandModel: String?, counter: TriggerCounter) {
        var rec: AudioRecord? = null
        var det: OpenWakeWordDetector? = null
        try {
            det = OpenWakeWordDetector(appCtx, wakeModelFile)
            val cmd = if (commandModel != null && det.attachExtra(appCtx, commandModel)) commandModel else null
            val rate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val buf = maxOf(minBuf, rate * 2)
            rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buf)
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buf)
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                failure = Failure.MIC
                return
            }
            rec.startRecording()
            val frame = ShortArray(det.frameSamples)
            while (running) {
                var off = 0
                while (off < frame.size && running) {
                    val n = rec.read(frame, off, frame.size - off)
                    if (n < 0) {
                        failure = Failure.MIC
                        return
                    }
                    off += n
                }
                if (!running) break
                var sumSq = 0.0
                for (s in frame) sumSq += (s * s).toDouble()
                level = (sqrt(sumSq / frame.size) / 32768.0).toFloat()
                val main = det.process(frame)
                val s = if (cmd != null) det.extraScore(cmd) else main
                score = s
                if (counter.feed(s)) {
                    detections++
                    lastDetectionAt = SystemClock.elapsedRealtime()
                }
            }
        } catch (e: Throwable) {
            Log.e(Constants.TAG, "Mic test failed", e)
            failure = Failure.OTHER
        } finally {
            try {
                rec?.stop()
            } catch (_: Exception) {
            }
            rec?.release()
            try {
                det?.close()
            } catch (_: Throwable) {
            }
            running = false
            level = 0f
            score = 0f
        }
    }
}
