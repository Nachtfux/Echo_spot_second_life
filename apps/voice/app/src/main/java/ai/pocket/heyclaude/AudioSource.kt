package ai.pocket.heyclaude

import android.media.AudioRecord
import kotlin.math.min

/** 16 kHz mono 16-bit PCM for the wake loop and the command capture: the mic, or a test file. */
interface AudioSource {
    /** Like AudioRecord.read: samples read into [buf] at [off], negative on error / end of data. */
    fun read(buf: ShortArray, off: Int, len: Int): Int

    /** Stops and releases the source. */
    fun close()
}

/** The microphone ([rec] already recording). */
class MicSource(private val rec: AudioRecord) : AudioSource {
    override fun read(buf: ShortArray, off: Int, len: Int): Int = rec.read(buf, off, len)

    override fun close() {
        try {
            rec.stop()
        } catch (_: Exception) {
        }
        rec.release()
    }
}

/**
 * Test audio (FEED_WAV): [lead] ms of silence, the [samples], [tail] ms of silence, then end of
 * data (-1). [realtime] paces the reads like a microphone (16 000 samples per second).
 */
class WavSource(
    private val samples: ShortArray,
    private val realtime: Boolean,
    lead: Int = 0,
    tail: Int = 0,
    private val clock: () -> Long = System::nanoTime,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
) : AudioSource {
    private val leadSamples = lead.coerceAtLeast(0) * Wav.SAMPLE_RATE / 1000
    private val total = leadSamples + samples.size + tail.coerceAtLeast(0) * Wav.SAMPLE_RATE / 1000
    private var pos = 0
    private var startNs = -1L
    @Volatile private var closed = false

    /** Length in ms, silence included. */
    val durationMs: Long get() = total * 1000L / Wav.SAMPLE_RATE

    override fun read(buf: ShortArray, off: Int, len: Int): Int {
        if (closed || pos >= total) return -1
        val n = min(len, total - pos)
        for (i in 0 until n) {
            val s = pos + i - leadSamples
            buf[off + i] = if (s in samples.indices) samples[s] else 0
        }
        pos += n
        if (realtime) pace()
        return n
    }

    /** Sleeps until the wall clock caught up with the samples handed out so far. */
    private fun pace() {
        val now = clock()
        if (startNs < 0) startNs = now
        val dueNs = startNs + pos * 1_000_000_000L / Wav.SAMPLE_RATE
        val waitMs = (dueNs - now) / 1_000_000L
        if (waitMs > 0) {
            try {
                sleep(waitMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    override fun close() {
        closed = true
    }
}

/**
 * The wake loop's source: [base] (the mic), unless a [feed] (FEED_WAV --ez wake true) is set;
 * that one is read until it ends, then [base] again and [onFeedEnd] runs.
 */
class FeedableSource(private val base: AudioSource, private val onFeedEnd: () -> Unit = {}) : AudioSource {
    @Volatile var feed: AudioSource? = null

    override fun read(buf: ShortArray, off: Int, len: Int): Int {
        val f = feed
        if (f != null) {
            val n = f.read(buf, off, len)
            if (n >= 0) return n
            feed = null
            f.close()
            onFeedEnd()
        }
        return base.read(buf, off, len)
    }

    override fun close() {
        feed?.close()
        feed = null
        base.close()
    }
}

/** 16 kHz mono 16-bit PCM WAV files for FEED_WAV (read from getExternalFilesDir("test")). */
object Wav {
    const val SAMPLE_RATE = 16_000
    const val MAX_SECONDS = 60
    /** Larger files are not read at all. */
    const val MAX_BYTES = MAX_SECONDS * SAMPLE_RATE * 2 + 4096

    private val SAFE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}\\.wav")

    /** A plain file name ("de-timer-5min.wav"): no path, no "..". */
    fun isSafeName(name: String): Boolean = SAFE_NAME.matches(name) && ".." !in name

    /** The samples of [bytes]; IllegalArgumentException (with the reason) for anything else than 16 kHz mono 16-bit PCM. */
    fun parse(bytes: ByteArray): ShortArray {
        require(bytes.size >= 12 && tag(bytes, 0) == "RIFF" && tag(bytes, 8) == "WAVE") { "not a RIFF/WAVE file" }
        var pos = 12
        var fmt = false
        while (pos + 8 <= bytes.size) {
            val id = tag(bytes, pos)
            val len = le32(bytes, pos + 4)
            val body = pos + 8
            when (id) {
                "fmt " -> {
                    require(len >= 16 && body + 16 <= bytes.size) { "short fmt chunk" }
                    val format = le16(bytes, body)
                    // WAVE_FORMAT_EXTENSIBLE: the sub-format GUID starts with the format code.
                    val code = if (format == 0xFFFE && len >= 26 && body + 26 <= bytes.size) le16(bytes, body + 24) else format
                    val channels = le16(bytes, body + 2)
                    val rate = le32(bytes, body + 4)
                    val bits = le16(bytes, body + 14)
                    require(code == 1) { "not PCM (format $format)" }
                    require(channels == 1) { "$channels channels, need mono" }
                    require(rate == SAMPLE_RATE.toLong()) { "$rate Hz, need $SAMPLE_RATE" }
                    require(bits == 16) { "$bits bit, need 16" }
                    fmt = true
                }
                "data" -> {
                    require(fmt) { "data before fmt" }
                    // Streamed files may carry a placeholder length: take what is there.
                    val n = (min(len, (bytes.size - body).toLong()) / 2).toInt()
                    require(n <= MAX_SECONDS * SAMPLE_RATE) { "longer than $MAX_SECONDS s" }
                    return ShortArray(n) { i ->
                        val p = body + 2 * i
                        ((bytes[p].toInt() and 0xFF) or (bytes[p + 1].toInt() shl 8)).toShort()
                    }
                }
            }
            if (len > bytes.size) break
            pos = body + len.toInt() + (len.toInt() and 1)
        }
        throw IllegalArgumentException(if (fmt) "no data chunk" else "no fmt chunk")
    }

    private fun tag(b: ByteArray, p: Int) = String(b, p, 4, Charsets.US_ASCII)

    private fun le16(b: ByteArray, p: Int) = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, p: Int): Long =
        (le16(b, p).toLong()) or (le16(b, p + 2).toLong() shl 16)
}
