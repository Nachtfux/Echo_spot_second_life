package ai.pocket.heyclaude

import android.media.AudioRecord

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
