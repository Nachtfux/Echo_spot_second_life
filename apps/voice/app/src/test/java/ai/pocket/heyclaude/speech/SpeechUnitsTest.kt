package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat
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
