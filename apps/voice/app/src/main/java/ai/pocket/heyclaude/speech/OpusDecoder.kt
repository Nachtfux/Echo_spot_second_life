package ai.pocket.heyclaude.speech

import android.content.res.AssetFileDescriptor
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder

/** Decodes an Ogg Opus clip to mono 16-bit PCM with the platform codec (MediaExtractor + MediaCodec). */
internal object OpusDecoder {
    private const val TIMEOUT_US = 5_000L
    /** Gives up after this many empty polls once all input is queued (~1 s). */
    private const val MAX_IDLE_POLLS = 200

    fun decode(afd: AssetFileDescriptor): Pcm {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IllegalStateException("no audio track")
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val out = ShortList()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var idle = 0
            while (true) {
                if (!inputDone) {
                    val i = c.dequeueInputBuffer(TIMEOUT_US)
                    if (i >= 0) {
                        val n = ex.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, TIMEOUT_US)
                if (o >= 0) {
                    idle = 0
                    if (info.size > 0) {
                        val b = c.getOutputBuffer(o)!!
                        b.position(info.offset)
                        b.limit(info.offset + info.size)
                        out.addInterleaved(b.order(ByteOrder.nativeOrder()).asShortBuffer(), channels)
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = c.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = c.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (inputDone && ++idle > MAX_IDLE_POLLS) {
                    break
                }
            }
            return Pcm(rate, out.toArray())
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            codec?.release()
            ex.release()
            afd.close()
        }
    }

    /** Growable short buffer; multi-channel input is mixed down to mono. */
    private class ShortList {
        private var a = ShortArray(48_000)
        private var n = 0

        fun addInterleaved(src: java.nio.ShortBuffer, channels: Int) {
            val ch = channels.coerceAtLeast(1)
            val frames = src.remaining() / ch
            if (n + frames > a.size) a = a.copyOf(maxOf(a.size * 2, n + frames))
            if (ch == 1) {
                src.get(a, n, frames)
            } else {
                for (f in 0 until frames) {
                    var sum = 0
                    for (k in 0 until ch) sum += src.get()
                    a[n + f] = (sum / ch).toShort()
                }
            }
            n += frames
        }

        fun toArray(): ShortArray = a.copyOf(n)
    }
}
