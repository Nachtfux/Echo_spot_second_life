package ai.pocket.heyclaude.speech

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The one family of Spot sounds, synthesized: warm bell notes (soft mallet, a fundamental with
 * quickly fading overtones) in D major, two notes each, like the light ring on the clock:
 * - [listen] (LISTEN, and "I hear you" in a conversation): D5 rising to A5, the ring breathes
 * - ACK: A5 gently up to D6, "done"
 * - NACK: D5 softly down to B4, "did not work"
 * - VOLUME: one short A5 tick
 * - [pause]: A5 falling to D5, [listen] turned around: the conversation's mic is off
 * - [end]: A5, F#5, D5 falling: the conversation is over
 * All peak about 10 dB below the spoken prompts (they peak at -1 dBFS); the tick and the pause
 * a bit softer still.
 */
object Tones {
    const val RATE = 48_000

    /** Peak level of the earcons, below speech. */
    private const val LEVEL = 0.32
    /** The quieter ones: the volume tick, the error, the pause. */
    private const val SOFT = 0.27

    private const val B4 = 493.88
    private const val D5 = 587.33
    private const val FS5 = 739.99
    private const val A5 = 880.0
    private const val D6 = 1174.66

    fun earcon(kind: Earcon): Pcm = when (kind) {
        // Short: the mic opens right after it.
        Earcon.LISTEN -> listen()
        Earcon.ACK -> bells(listOf(Note(A5, 0, 170, 0.9), Note(D6, 60, 200, 0.7)), 280)
        Earcon.NACK -> bells(listOf(Note(D5, 0, 190), Note(B4, 130, 250)), 400, level = SOFT)
        Earcon.VOLUME -> bells(listOf(Note(A5, 0, 55)), 80, level = SOFT)
    }

    /** Rising D5 to A5: Spot listens (command word, wake word, continuing a conversation). */
    fun listen(): Pcm = bells(listOf(Note(D5, 0, 160), Note(A5, 70, 170)), 260)

    /** [listen] turned around: the assistant's mic is off ("parked"). */
    fun pause(): Pcm = bells(listOf(Note(A5, 0, 150, 0.85), Note(D5, 90, 230)), 340, level = SOFT)

    /** Falling A5, F#5, D5: the conversation is over. */
    fun end(): Pcm = bells(listOf(Note(A5, 0, 140, 0.8), Note(FS5, 110, 150, 0.85), Note(D5, 220, 300)), 540)

    /** Notes one after the other (frequency Hz to length ms), [gapMs] apart, in the same voice. */
    fun sequence(notes: List<Pair<Double, Int>>, gapMs: Int = 40): Pcm {
        var t = 0
        val list = notes.map { (f, ms) -> Note(f, t, ms).also { t += ms + gapMs } }
        return bells(list, t - gapMs + 20)
    }

    /** [startMs] after the beginning, ringing out over [decayMs], at [gain] of the loudest. */
    data class Note(val freq: Double, val startMs: Int, val decayMs: Int, val gain: Double = 1.0)

    /**
     * The bell voice: frequency ratio, level and decay (relative to the fundamental's) of each
     * partial. The overtones fade much faster than the fundamental, so the strike is clear and
     * the tail warm; the faint 4.2 partial gives the bell its short shimmer.
     */
    private val PARTIALS = arrayOf(
        doubleArrayOf(1.0, 1.0, 1.0),
        doubleArrayOf(2.0, 0.18, 0.5),
        doubleArrayOf(3.0, 0.05, 0.3),
        doubleArrayOf(4.2, 0.025, 0.12),
    )
    private const val ATTACK_MS = 4.0
    private const val RELEASE_MS = 5.0

    /** Mixes [notes] into [totalMs] of mono PCM, peak normalized to [level]. */
    fun bells(notes: List<Note>, totalMs: Int, rate: Int = RATE, level: Double = LEVEL): Pcm {
        val n = rate * totalMs / 1000
        val mix = DoubleArray(n)
        val attack = rate * ATTACK_MS / 1000
        val release = rate * RELEASE_MS / 1000
        for (note in notes) {
            val start = rate * note.startMs / 1000
            val len = min(n - start, rate * note.decayMs / 1000 + rate / 50)
            if (len <= 0) continue
            // e^-3 (-26 dB) after decayMs.
            val tau = rate * note.decayMs / 1000.0 / 3.0
            for (p in PARTIALS) {
                val f = note.freq * p[0]
                if (f >= rate / 2.0) continue
                // Rotating phasor instead of sin() per sample; the envelope by multiplication.
                val w = 2 * PI * f / rate
                val c = cos(w)
                val s = sin(w)
                val fade = exp(-1.0 / (tau * p[2]))
                var x = 1.0
                var y = 0.0
                var amp = note.gain * p[1]
                for (j in 0 until len) {
                    val edge = when {
                        j < attack -> 0.5 - 0.5 * cos(PI * j / attack)
                        len - j < release -> (len - j) / release
                        else -> 1.0
                    }
                    mix[start + j] += y * amp * edge
                    val nx = x * c - y * s
                    y = x * s + y * c
                    x = nx
                    amp *= fade
                }
            }
        }
        // Fade the last 5 ms so a cut tail never clicks.
        val fade = rate / 200
        for (j in 0 until min(fade, n)) mix[n - 1 - j] *= j.toDouble() / fade
        var peak = 0.0
        for (v in mix) peak = max(peak, abs(v))
        if (peak <= 0) peak = 1.0
        val g = level * Short.MAX_VALUE / peak
        return Pcm(rate, ShortArray(n) { (mix[it] * g).roundToInt().coerceIn(-32768, 32767).toShort() })
    }
}
