package ai.pocket.heyclaude

import ai.pocket.heyclaude.command.CommandParser
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import ai.pocket.heyclaude.speech.WeatherCondition
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The pure parts of the command session: music after the answer, HEARD routing, test audio, SAY specs. */
class SessionFlowTest {

    // ---- ResumeRule ----

    @Test
    fun resumeRestoresWhatWePausedOrDucked() {
        assertEquals(ResumeSteps(unduck = false, play = true), ResumeRule.after(ResumePolicy.RESUME, pausedByKey = true, ducked = false))
        assertEquals(ResumeSteps(unduck = true, play = false), ResumeRule.after(ResumePolicy.RESUME, pausedByKey = false, ducked = true))
        // Nothing was playing: nothing to do.
        assertEquals(ResumeSteps(unduck = false, play = false), ResumeRule.after(ResumePolicy.RESUME, pausedByKey = false, ducked = false))
    }

    @Test
    fun keepPausedNeverPlaysButUndoesTheDucking() {
        assertEquals(ResumeSteps(unduck = false, play = false), ResumeRule.after(ResumePolicy.KEEP_PAUSED, pausedByKey = true, ducked = false))
        assertEquals(ResumeSteps(unduck = true, play = false), ResumeRule.after(ResumePolicy.KEEP_PAUSED, pausedByKey = false, ducked = true))
    }

    @Test
    fun newPlaybackOnlyUndoesTheDucking() {
        assertEquals(ResumeSteps(unduck = false, play = false), ResumeRule.after(ResumePolicy.NEW_PLAYBACK, pausedByKey = true, ducked = false))
        assertEquals(ResumeSteps(unduck = true, play = false), ResumeRule.after(ResumePolicy.NEW_PLAYBACK, pausedByKey = false, ducked = true))
    }

    @Test
    fun neverPauseAfterACommand() {
        for (p in ResumePolicy.entries) {
            for (paused in listOf(false, true)) {
                for (ducked in listOf(false, true)) {
                    assertFalse("$p/$paused/$ducked", ResumeRule.after(p, paused, ducked).pause)
                    assertEquals("$p/$paused/$ducked", ducked, ResumeRule.after(p, paused, ducked).unduck)
                }
            }
        }
    }

    @Test
    fun launchKeepsTheMusicPausedForTheConversation() {
        assertEquals(ResumeSteps(unduck = false, play = false, pause = false), ResumeRule.forLaunch(pausedByKey = true, ducked = false))
        // Ducked radio would play on under the assistant: pause it, then give it its volume back.
        assertEquals(ResumeSteps(unduck = true, play = false, pause = true), ResumeRule.forLaunch(pausedByKey = false, ducked = true))
        assertEquals(ResumeSteps(unduck = false, play = false, pause = false), ResumeRule.forLaunch(pausedByKey = false, ducked = false))
    }

    // ---- HEARD routing with the real parsers ----

    private fun routeHeard(lang: String, mode: String, text: String): WakeOutcome {
        val p = CommandParser.forLang(lang)
        val action = if (text.isBlank()) null else p.parse(text)
        val looks = action == null && text.isNotBlank() && p.looksLikeCommand(text)
        return WakeDecision.decideHeard(mode, text, action != null, looks)
    }

    @Test
    fun heardRunsCommandsInEveryModeAndNeverLaunches() {
        for (mode in Prefs.WAKE_MODES) {
            assertEquals(mode, WakeOutcome.RUN_COMMAND, routeHeard("de", mode, "timer zehn minuten"))
            assertEquals(mode, WakeOutcome.RUN_COMMAND, routeHeard("en", mode, "set a timer for ten minutes"))
            assertEquals(mode, WakeOutcome.QUIET, routeHeard("de", mode, ""))
            for (text in listOf("hallo", "und dann hat sie gesagt", "hey claude")) {
                val got = routeHeard("de", mode, text)
                assertTrue("$mode/'$text' -> $got", got == WakeOutcome.FALSE_ALARM || got == WakeOutcome.NOT_UNDERSTOOD)
            }
        }
    }

    // ---- Test audio ----

    /** A minimal RIFF/WAVE file; [extra] chunks go between "fmt " and "data". */
    private fun wav(
        samples: ShortArray,
        rate: Int = 16_000,
        channels: Int = 1,
        bits: Int = 16,
        format: Int = 1,
        extra: ByteArray = ByteArray(0),
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        fun s(v: String) = out.write(v.toByteArray(Charsets.US_ASCII))
        fun u16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        fun u32(v: Int) { u16(v and 0xFFFF); u16((v ushr 16) and 0xFFFF) }
        val data = samples.size * 2
        s("RIFF"); u32(4 + 24 + extra.size + 8 + data); s("WAVE")
        s("fmt "); u32(16); u16(format); u16(channels); u32(rate); u32(rate * channels * bits / 8); u16(channels * bits / 8); u16(bits)
        out.write(extra)
        s("data"); u32(data)
        for (v in samples) u16(v.toInt())
        return out.toByteArray()
    }

    @Test
    fun parsesPcmWav() {
        val samples = shortArrayOf(0, 1, -1, Short.MAX_VALUE, Short.MIN_VALUE, 1234)
        assertArrayEquals(samples, Wav.parse(wav(samples)))
        // Unknown chunks (macOS writes "FLLR" / "LIST") are skipped, odd sizes padded.
        val list = byteArrayOf('L'.code.toByte(), 'I'.code.toByte(), 'S'.code.toByte(), 'T'.code.toByte(), 3, 0, 0, 0, 1, 2, 3, 0)
        assertArrayEquals(samples, Wav.parse(wav(samples, extra = list)))
    }

    @Test
    fun rejectsOtherWavFormats() {
        val s = ShortArray(10)
        for ((bytes, why) in listOf(
            wav(s, rate = 44_100) to "44100 Hz",
            wav(s, channels = 2) to "2 channels",
            wav(s, bits = 8) to "8 bit",
            wav(s, format = 3) to "not PCM",
            "not a wav file at all".toByteArray() to "RIFF",
        )) {
            try {
                Wav.parse(bytes)
                fail("accepted: $why")
            } catch (e: IllegalArgumentException) {
                assertTrue("${e.message} should mention $why", e.message.orEmpty().contains(why))
            }
        }
    }

    @Test
    fun safeFileNamesOnly() {
        assertTrue(Wav.isSafeName("de-timer-5min.wav"))
        assertTrue(Wav.isSafeName("en_001.wav"))
        for (bad in listOf("", "x.mp3", "../x.wav", "a/b.wav", ".hidden.wav", "a..b.wav", "/sdcard/x.wav")) {
            assertFalse(bad, Wav.isSafeName(bad))
        }
    }

    @Test
    fun wavSourcePadsWithSilenceAndEnds() {
        val src = WavSource(shortArrayOf(5, 6, 7), realtime = false, lead = 1, tail = 1)   // 16 samples each side
        assertEquals(35L * 1000 / 16_000, src.durationMs)
        val buf = ShortArray(64)
        assertEquals(35, src.read(buf, 0, 64))
        assertEquals(0, buf[15].toInt())
        assertEquals(5, buf[16].toInt())
        assertEquals(7, buf[18].toInt())
        assertEquals(0, buf[19].toInt())
        assertEquals(-1, src.read(buf, 0, 64))
    }

    @Test
    fun wavSourcePacesLikeAMicrophone() {
        var now = 0L
        val slept = mutableListOf<Long>()
        val src = WavSource(ShortArray(16_000), realtime = true, clock = { now }, sleep = { slept += it; now += it * 1_000_000 })
        val buf = ShortArray(1280)
        repeat(5) { src.read(buf, 0, buf.size) }
        // 5 x 80 ms handed out -> 400 ms waited in total.
        assertEquals(400L, slept.sum())
    }

    @Test
    fun feedReplacesTheMicUntilItEnds() {
        class Const(val v: Short) : AudioSource {
            var closed = false
            override fun read(buf: ShortArray, off: Int, len: Int): Int {
                for (i in 0 until len) buf[off + i] = v
                return len
            }
            override fun close() { closed = true }
        }
        val mic = Const(9)
        var ended = 0
        val src = FeedableSource(mic) { ended++ }
        val buf = ShortArray(4)
        src.read(buf, 0, 4)
        assertEquals(9, buf[0].toInt())
        src.feed = WavSource(shortArrayOf(1, 2, 3, 4, 5, 6), realtime = false)
        assertEquals(4, src.read(buf, 0, 4))
        assertEquals(1, buf[0].toInt())
        assertEquals(2, src.read(buf, 0, 4))                 // the rest of the file
        assertEquals(6, buf[1].toInt())
        assertEquals(4, src.read(buf, 0, 4))                 // end of file: the mic again
        assertEquals(9, buf[0].toInt())
        assertEquals(1, ended)
        assertNull(src.feed)
        src.close()
        assertTrue(mic.closed)
    }

    // ---- SAY --es utter ----

    @Test
    fun utterSpecs() {
        assertEquals(Utterance.Okay, UtterSpec.parse("Okay"))
        assertEquals(Utterance.NotUnderstood, UtterSpec.parse(" NotUnderstood "))
        assertEquals(Utterance.TimeNow(7, 30), UtterSpec.parse("TimeNow:7:30"))
        assertEquals(Utterance.TimerSet(300), UtterSpec.parse("TimerSet:300"))
        assertEquals(Utterance.AlarmSet(7, 30, 0x1f, 1), UtterSpec.parse("AlarmSet:7:30:0x1f:1"))
        assertEquals(Utterance.DateIs(0, 11, 29, 7), UtterSpec.parse("DateIs:0:11:29:7"))
        assertEquals(Utterance.Snoozed(9), UtterSpec.parse("Snoozed"))
        assertEquals(
            Utterance.Weather(1, null, 15, 8, WeatherCondition.RAIN, true),
            UtterSpec.parse("Weather:1:-:15:8:RAIN:1"),
        )
        assertEquals(Utterance.Error(ErrorKind.NO_INTERNET), UtterSpec.parse("Error:NO_INTERNET"))
        for (bad in listOf("", "Bogus", "TimerSet", "TimerSet:x", "Error:NOPE", "Weather:0:1:2:3:SUNNY:0")) {
            assertNull(bad, UtterSpec.parse(bad))
        }
    }
}
