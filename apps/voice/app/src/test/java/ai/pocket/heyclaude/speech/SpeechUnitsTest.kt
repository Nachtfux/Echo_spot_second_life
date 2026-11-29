package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** SAY syntax, prompt index, PCM cache, earcons, output gain. */
class SpeechUnitsTest {

    @Test
    fun utteranceSyntax() {
        assertEquals(Utterance.TimeNow(19, 30), UtteranceSyntax.parse("TimeNow:19:30"))
        assertEquals(Utterance.TimerSet(300), UtteranceSyntax.parse("timerset:300"))
        assertEquals(Utterance.AlarmSet(6, 30, Repeat.WEEKDAYS, 0), UtteranceSyntax.parse("AlarmSet:6:30:weekdays"))
        assertEquals(Utterance.AlarmSet(6, 30, 0x15, 1), UtteranceSyntax.parse("AlarmSet:6:30:0x15:1"))
        assertEquals(Utterance.AlarmNext(7, 0, Repeat.of(7), 0), UtteranceSyntax.parse("AlarmNext:7:0:sun"))
        assertEquals(Utterance.DateIs(0, 11, 29, 7), UtteranceSyntax.parse("DateIs:0:11:29:7"))
        assertEquals(
            Utterance.Weather(1, null, 9, 3, WeatherCondition.RAIN, true),
            UtteranceSyntax.parse("Weather:1:null:9:3:rain:true"),
        )
        assertEquals(Utterance.Error(ErrorKind.NO_INTERNET), UtteranceSyntax.parse("Error:no_internet"))
        assertEquals(Utterance.NotUnderstood, UtteranceSyntax.parse(" NotUnderstood "))
        assertEquals(Utterance.Snoozed(0), UtteranceSyntax.parse("Snoozed"))
        assertNull(UtteranceSyntax.parse("TimeNow:x"))
        assertNull(UtteranceSyntax.parse("Error:NOPE"))
        assertNull(UtteranceSyntax.parse("Bogus"))
    }

    @Test
    fun indexParsing() {
        val idx = PromptIndex.parse("# header\ns.ok\t404\t" + "a".repeat(64) + "\tOkay.\r\np.time\t439\tbb\n\nbroken\nx\tnan\tcc\n")
        assertEquals(setOf("s.ok", "p.time"), idx.keys)
        assertEquals("Okay.", idx["s.ok"]?.text)
        assertNull(idx["p.time"]?.text)
        assertEquals(843, idx.ms(listOf("s.ok", "p.time", "missing")))
        assertFalse(idx.has("broken"))
    }

    @Test
    fun cacheEvictsLeastRecentlyUsedButNotPinned() {
        val c = PcmCache(1000)
        fun pcm(bytes: Int) = Pcm(48_000, ShortArray(bytes / 2))
        c.put("pinned", pcm(400), pin = true)
        c.put("a", pcm(300))
        c.put("b", pcm(200))
        c["a"]                                  // a is now newer than b
        c.put("c", pcm(300))                    // 1200 > 1000: b goes
        assertTrue(c.contains("pinned") && c.contains("a") && c.contains("c"))
        assertFalse(c.contains("b"))
        assertEquals(1000, c.bytes)
        c.put("d", pcm(600))                    // a and c go, pinned stays
        assertTrue(c.contains("pinned") && c.contains("d"))
        assertEquals(2, c.size)
    }

    @Test
    fun earconsAreShortAndQuieterThanSpeech() {
        for (k in Earcon.entries) {
            val p = Tones.earcon(k)
            assertEquals(Tones.RATE, p.rate)
            assertTrue("$k ${p.ms} ms", p.ms in 50..400)
            val peak = p.samples.maxOf { abs(it.toInt()) }
            assertTrue("$k peak $peak", peak in 8000..12000)
            assertTrue("$k ends silent", abs(p.samples.last().toInt()) < 50)
        }
        assertTrue(Tones.sequence(listOf(660.0 to 110, 440.0 to 170)).ms in 300..400)
    }

    /** One family: the conversation tones share the synthesis and levels; listen up, ok up, error down, pause and end down. */
    @Test
    fun earconsAreOneFamily() {
        assertArrayEquals(
            "command LISTEN = conversation 'I hear you'",
            Tones.listen().samples, Tones.earcon(Earcon.LISTEN).samples,
        )
        for ((name, p) in listOf("pause" to Tones.pause(), "end" to Tones.end())) {
            assertEquals(Tones.RATE, p.rate)
            assertTrue("$name ${p.ms} ms", p.ms in 200..600)
            val peak = p.samples.maxOf { abs(it.toInt()) }
            assertTrue("$name peak $peak", peak in 8000..12000)
            assertTrue("$name ends silent", abs(p.samples.last().toInt()) < 50)
        }
        // First note -> last note of each sound.
        val b4 = 493.88
        val d5 = 587.33
        val a5 = 880.0
        val d6 = 1174.66
        val notes = listOf(b4, d5, 739.99, a5, d6)
        fun moves(p: Pcm) = dominant(p, 0, 55, notes) to dominant(p, p.ms - 100, p.ms, notes)
        assertEquals("listen rises", d5 to a5, moves(Tones.earcon(Earcon.LISTEN)))
        assertEquals("ok rises", a5 to d6, moves(Tones.earcon(Earcon.ACK)))
        assertEquals("error falls", d5 to b4, moves(Tones.earcon(Earcon.NACK)))
        assertEquals("pause = listen turned around", a5 to d5, moves(Tones.pause()))
        assertEquals("end falls to the root", a5 to d5, moves(Tones.end()))
        assertTrue("volume is a short tick", Tones.earcon(Earcon.VOLUME).ms <= 100)
        // A bell, not a plain sine: the octave partial is there at the strike.
        val ack = Tones.earcon(Earcon.ACK)
        assertTrue("overtones", goertzel(ack, 0, 30, 2 * a5) > 0.005 * goertzel(ack, 0, 30, a5))
    }

    private fun dominant(p: Pcm, fromMs: Int, toMs: Int, freqs: List<Double>) = freqs.maxBy { goertzel(p, fromMs, toMs, it) }

    /** Power of [freq] in [fromMs]..[toMs] of [p]. */
    private fun goertzel(p: Pcm, fromMs: Int, toMs: Int, freq: Double): Double {
        val k = 2 * Math.cos(2 * Math.PI * freq / p.rate)
        var s1 = 0.0
        var s2 = 0.0
        for (i in p.rate * fromMs / 1000 until minOf(p.samples.size, p.rate * toMs / 1000)) {
            val s0 = p.samples[i] + k * s1 - s2
            s2 = s1
            s1 = s0
        }
        return s1 * s1 + s2 * s2 - k * s1 * s2
    }

    @Test
    fun alarmModeFollowsMediaVolume() {
        assertEquals(0.8f, SpeechPrefs.effectiveGain(SpeechPrefs.MODE_A11Y, 0.8f, 0, 15), 1e-6f)
        assertEquals(0.3f, SpeechPrefs.effectiveGain(SpeechPrefs.MODE_ALARM, 1f, 0, 15), 1e-6f)
        assertEquals(0.5f, SpeechPrefs.effectiveGain(SpeechPrefs.MODE_ALARM, 1f, 5, 10), 1e-6f)
        assertEquals(0.8f, SpeechPrefs.effectiveGain(SpeechPrefs.MODE_ALARM, 0.8f, 15, 15), 1e-6f)
        assertEquals(1f, SpeechPrefs.effectiveGain(SpeechPrefs.MODE_ASSISTANT, 1f, 0, 15), 1e-6f)
    }

    @Test
    fun resampleKeepsLength() {
        val src = Pcm(24_000, ShortArray(2400) { (it % 100).toShort() })
        assertEquals(4800, SpeechPlayer.resample(src, 48_000).size)
    }
}
