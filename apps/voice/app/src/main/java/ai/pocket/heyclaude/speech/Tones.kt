package ai.pocket.heyclaude.speech

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Synthesized earcons: soft bell tones (sine + weak overtones, quick attack, smooth decay). */
object Tones {
    const val RATE = 48_000

    /** Peak level of the earcons, a bit below speech (prompts peak at -1 dBFS). */
    private const val LEVEL = 0.32

    fun earcon(kind: Earcon): Pcm = when (kind) {
        // Rising two-note chime: "I'm listening". Short, the mic opens right after it.
        Earcon.LISTEN -> bells(listOf(Note(587.3, 0, 150), Note(880.0, 65, 170)), 240)
        Earcon.ACK -> bells(listOf(Note(784.0, 0, 160), Note(1046.5, 45, 200)), 230)
        // Falling, darker pair: "did not work".
        Earcon.NACK -> bells(listOf(Note(493.9, 0, 200), Note(370.0, 140, 260)), 380)
        Earcon.VOLUME -> bells(listOf(Note(1174.7, 0, 60)), 70)
    }

    /** Plain notes one after the other (frequency Hz to length ms), [gapMs] apart. */
    fun sequence(notes: List<Pair<Double, Int>>, gapMs: Int = 40): Pcm {
        var t = 0
        val list = notes.map { (f, ms) -> Note(f, t, ms).also { t += ms + gapMs } }
        return bells(list, t - gapMs + 20)
    }

    /** [startMs] after the beginning, ringing out over [decayMs]. */
    data class Note(val freq: Double, val startMs: Int, val decayMs: Int)

    fun bells(notes: List<Note>, totalMs: Int, rate: Int = RATE): Pcm {
        val n = rate * totalMs / 1000
        val mix = DoubleArray(n)
        val attack = rate * 0.006
        for (note in notes) {
            val start = rate * note.startMs / 1000
            val len = min(n - start, rate * note.decayMs / 1000 + rate / 50)
            val tau = rate * note.decayMs / 1000.0 / 3.0
            val w = 2 * PI * note.freq / rate
            val release = rate * 0.005
            for (j in 0 until max(0, len)) {
                val env = min(1.0, min(j / attack, (len - j) / release)) * exp(-j / tau)
                val v = sin(w * j) + 0.22 * sin(2 * w * j) + 0.06 * sin(3 * w * j)
                mix[start + j] += v * env
            }
        }
        // Fade the last 5 ms so a cut tail never clicks.
        val fade = rate / 200
        for (j in 0 until min(fade, n)) mix[n - 1 - j] *= j.toDouble() / fade
        val peak = mix.maxOfOrNull { kotlin.math.abs(it) }?.takeIf { it > 0 } ?: 1.0
        val g = LEVEL * Short.MAX_VALUE / peak
        return Pcm(rate, ShortArray(n) { (mix[it] * g).roundToInt().coerceIn(-32768, 32767).toShort() })
    }
}
