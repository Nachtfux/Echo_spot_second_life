package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Plays prompt clips and pauses as one AudioTrack stream on its own thread. Playback starts as
 * soon as [BUFFER_MS] of audio is ready; later clips are decoded while the buffer plays.
 * Decoded clips stay in a small LRU cache; the most common ones are decoded ahead ([predecode]).
 * A new [speak] stops the current answer; [stop] is the barge-in.
 */
internal class SpeechPlayer(private val app: Context) {

    /** [firstMs]: request to first sound (-1 = none), [totalMs]: request to done, [failed]: playback error. */
    data class Stats(
        val firstMs: Long,
        val totalMs: Long,
        val audioMs: Int,
        val underruns: Int,
        val stopped: Boolean,
        val failed: Boolean = false,
    )

    private class Job(val store: PromptStore, val parts: List<Part>, val done: (Stats) -> Unit) {
        val t0 = SystemClock.elapsedRealtime()
        val cancelled = AtomicBoolean(false)
        private var track: AudioTrack? = null

        fun cancel() {
            cancelled.set(true)
            synchronized(this) {
                try {
                    track?.pause()                       // silent at once; the thread releases it
                } catch (_: Exception) {
                }
            }
        }

        fun attach(t: AudioTrack?) = synchronized(this) { track = t }
    }

    /** A clip or a pause queued for writing; [data] null = silence. */
    private class Piece(val data: ShortArray?, val frames: Int) {
        var pos = 0
    }

    private val thread = HandlerThread("spot-speech", Process.THREAD_PRIORITY_AUDIO).apply { start() }
    private val handler = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cache = PcmCache(CACHE_BYTES)
    private val scratch = ShortArray(2048)
    private val pending = AtomicInteger(0)
    private val current = AtomicReference<Job?>(null)

    val isSpeaking: Boolean get() = pending.get() > 0

    fun speak(store: PromptStore, parts: List<Part>, done: (Stats) -> Unit) {
        val job = Job(store, parts, done)
        pending.incrementAndGet()
        current.getAndSet(job)?.cancel()
        handler.post { run(job) }
    }

    fun stop() {
        current.get()?.cancel()
    }

    /** Decodes [keys] into the cache and keeps them there (up to [PINNED_BYTES]). */
    fun predecode(store: PromptStore, keys: List<String>) {
        handler.post {
            var pinned = 0
            for (k in keys) {
                if (!store.has(k) || cache.contains(cacheKey(store, k))) continue
                val pcm = decode(store, k) ?: continue
                if (pinned + pcm.bytes > PINNED_BYTES) break
                pinned += pcm.bytes
                cache.put(cacheKey(store, k), pcm, pin = true)
            }
            Log.i(Constants.TAG, "Speech: ${cache.size} clips decoded ahead (${cache.bytes / 1024} KB, ${store.lang})")
        }
    }

    private fun run(job: Job) {
        var track: AudioTrack? = null
        var focus: AudioFocusRequest? = null
        var first = -1L
        var written = 0L
        var underruns = 0
        var failed = false
        try {
            if (job.cancelled.get()) return
            val mode = SpeechPrefs.mode(app)
            val attrs = SpeechPrefs.attributes(mode, speech = true)
            val gain = SpeechPrefs.effectiveGain(app)
            SpeechOutput.ensureAudible(app, mode)

            val pieces = ArrayDeque<Piece>()
            var queued = 0L
            var next = 0
            // Queues the next part; false when all parts are queued.
            fun prepareOne(): Boolean {
                while (next < job.parts.size) {
                    when (val p = job.parts[next++]) {
                        is Part.Pause -> {
                            val n = RATE * p.ms / 1000
                            if (n > 0) {
                                pieces.addLast(Piece(null, n))
                                queued += n
                            }
                            return true
                        }
                        is Part.Clip -> {
                            val pcm = load(job.store, p.key) ?: continue
                            val data = if (pcm.rate == RATE) pcm.samples else resample(pcm, RATE)
                            pieces.addLast(Piece(data, data.size))
                            queued += data.size
                            return true
                        }
                    }
                }
                return false
            }

            val bufFrames = RATE * BUFFER_MS / 1000
            while (queued < bufFrames && !job.cancelled.get() && prepareOne()) Unit
            if (job.cancelled.get() || queued == 0L) return

            focus = requestFocus(attrs, job)
            val t = buildTrack(attrs, bufFrames)
            track = t
            job.attach(t)
            if (job.cancelled.get()) return
            t.play()

            var stalled = 0L
            while (!job.cancelled.get()) {
                val w = writeSome(t, pieces, gain)
                written += w
                queued -= w
                if (first < 0 && t.playbackHeadPosition > 0) first = SystemClock.elapsedRealtime() - job.t0
                if (pieces.isEmpty()) {
                    if (!prepareOne()) break
                    continue
                }
                if (w == 0) {
                    // Buffer full: decode ahead while it plays.
                    if (queued < bufFrames && prepareOne()) continue
                    stalled = if (stalled == 0L) SystemClock.elapsedRealtime() else stalled
                    if (SystemClock.elapsedRealtime() - stalled > STALL_MS) throw IllegalStateException("track stalled")
                    SystemClock.sleep(POLL_MS)
                } else {
                    stalled = 0L
                }
            }
            // Silence after the end pushes the last clip through the start threshold.
            pieces.clear()
            pieces.addLast(Piece(null, t.bufferSizeInFrames.coerceAtLeast(bufFrames)))
            val deadline = SystemClock.elapsedRealtime() + written * 1000 / RATE + DRAIN_SLACK_MS
            while (!job.cancelled.get() && SystemClock.elapsedRealtime() < deadline) {
                if (pieces.isNotEmpty()) writeSome(t, pieces, 1f)
                val head = t.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                if (first < 0 && head > 0) first = SystemClock.elapsedRealtime() - job.t0
                if (head >= written) break
                SystemClock.sleep(POLL_MS)
            }
            underruns = t.underrunCount
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Speech playback failed", e)
            failed = true
        } finally {
            job.attach(null)
            track?.let {
                try {
                    it.pause()
                    it.flush()
                } catch (_: Exception) {
                }
                it.release()
            }
            focus?.let { audio.abandonAudioFocusRequest(it) }
            val stats = Stats(
                first, SystemClock.elapsedRealtime() - job.t0, (written * 1000 / RATE).toInt(), underruns,
                job.cancelled.get(), failed,
            )
            current.compareAndSet(job, null)
            main.post {
                pending.decrementAndGet()
                job.done(stats)
            }
        }
    }

    /** Writes queued pieces without blocking; returns the frames written. */
    private fun writeSome(t: AudioTrack, pieces: ArrayDeque<Piece>, gain: Float): Int {
        var total = 0
        while (pieces.isNotEmpty()) {
            val p = pieces.first()
            val n = minOf(p.frames - p.pos, scratch.size)
            val src = p.data
            if (src == null) {
                scratch.fill(0, 0, n)
            } else if (gain == 1f) {
                System.arraycopy(src, p.pos, scratch, 0, n)
            } else {
                for (i in 0 until n) {
                    scratch[i] = (src[p.pos + i] * gain).toInt().coerceIn(-32768, 32767).toShort()
                }
            }
            val w = t.write(scratch, 0, n, AudioTrack.WRITE_NON_BLOCKING)
            if (w < 0) throw IllegalStateException("AudioTrack.write $w")
            p.pos += w
            total += w
            if (p.pos >= p.frames) pieces.removeFirst()
            if (w < n) break
        }
        return total
    }

    private fun load(store: PromptStore, key: String): Pcm? {
        val ck = cacheKey(store, key)
        cache[ck]?.let { return it }
        val pcm = decode(store, key) ?: return null
        cache.put(ck, pcm)
        return pcm
    }

    private fun decode(store: PromptStore, key: String): Pcm? {
        val afd = store.open(key)
        if (afd == null) {
            Log.w(Constants.TAG, "Speech: clip '$key' missing (${store.lang})")
            return null
        }
        return try {
            OpusDecoder.decode(afd)
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Speech: cannot decode '$key' (${store.lang})", e)
            null
        }
    }

    private fun cacheKey(store: PromptStore, key: String) = store.lang + "/" + key

    private fun buildTrack(attrs: AudioAttributes, frames: Int): AudioTrack {
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(min, frames * 2))
            .build()
    }

    private fun requestFocus(attrs: AudioAttributes, job: Job): AudioFocusRequest? = try {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener({ change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) job.cancel()
            }, main)
            .build()
        audio.requestAudioFocus(req)
        req
    } catch (e: Exception) {
        Log.w(Constants.TAG, "Speech: audio focus failed", e)
        null
    }

    companion object {
        /** The platform Opus decoder's output rate; other rates are resampled. */
        const val RATE = 48_000
        const val BUFFER_MS = 300
        const val CACHE_BYTES = 3 * 1024 * 1024
        const val PINNED_BYTES = 3 * 1024 * 1024 / 2
        private const val POLL_MS = 5L
        private const val STALL_MS = 2_000L
        private const val DRAIN_SLACK_MS = 1_500L

        /** Linear resampling, only for clips that are not at [RATE]. */
        fun resample(pcm: Pcm, rate: Int): ShortArray {
            val src = pcm.samples
            if (src.isEmpty() || pcm.rate <= 0) return ShortArray(0)
            val n = (src.size.toLong() * rate / pcm.rate).toInt()
            val step = pcm.rate.toDouble() / rate
            return ShortArray(n) { i ->
                val x = i * step
                val j = x.toInt().coerceAtMost(src.size - 1)
                val k = (j + 1).coerceAtMost(src.size - 1)
                val f = x - j
                (src[j] * (1 - f) + src[k] * f).toInt().toShort()
            }
        }
    }
}
