package ai.pocket.heyclaude.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vosk JSON parsing, joining two results, and the listening window after the word. */
class VoskResultsTest {

    @Test
    fun alternativesJson() {
        val json = """
            {
              "alternatives" : [{
                  "confidence" : 284.155273,
                  "text" : "spiel zurück zum glück"
                }, {
                  "confidence" : 280.008606,
                  "text" : "spiel zurück zum blick"
                }, {
                  "confidence" : 279.1,
                  "text" : "spiel zurück zum glück"
                }]
            }
        """.trimIndent()
        val h = VoskResults.heard(json)
        assertEquals("spiel zurück zum glück", h.text)
        assertEquals(listOf("spiel zurück zum glück", "spiel zurück zum blick"), h.alternatives)
    }

    @Test
    fun plainJson() {
        assertEquals(Heard("timer fünf minuten", listOf("timer fünf minuten")), VoskResults.heard("{\"text\" : \"timer fünf minuten\"}"))
        assertEquals(Heard(""), VoskResults.heard("{\"text\" : \"\"}"))
        assertEquals(Heard(""), VoskResults.heard("{\"alternatives\" : [{\"confidence\" : 1.0, \"text\" : \"\"}, {\"text\" : \"äh\"}]}"))
        assertEquals(Heard(""), VoskResults.heard(""))
        assertEquals(Heard(""), VoskResults.heard("not json"))
    }

    @Test
    fun escapesAndSpaces() {
        assertEquals("a \"b\" c", VoskResults.stringValues("{\"text\":\"a \\\"b\\\" c\"}", "text").single())
        assertEquals("ä", VoskResults.stringValues("{\"text\":\"\\u00e4\"}", "text").single())
        assertEquals("spiel queen", VoskResults.heard("{\"text\":\"  spiel   queen \"}").text)
    }

    @Test
    fun partialJson() {
        assertEquals("stell einen", VoskResults.partial("{\n  \"partial\" : \"stell einen\"\n}"))
        assertEquals("", VoskResults.partial("{\"partial\" : \"\"}"))
        assertEquals("", VoskResults.partial("{}"))
    }

    @Test
    fun join() {
        val first = Heard("stell einen timer auf", listOf("stell einen timer auf", "stell einen timer aus"))
        val next = Heard("fünf minuten", listOf("fünf minuten", "fünf mieten"))
        val j = VoskResults.join(first, next)
        assertEquals("stell einen timer auf fünf minuten", j.text)
        assertEquals(
            listOf("stell einen timer auf fünf minuten", "stell einen timer aus fünf minuten", "stell einen timer auf fünf mieten"),
            j.alternatives,
        )
        assertEquals(first, VoskResults.join(first, Heard("")))
        assertEquals(next, VoskResults.join(Heard(""), next))
        assertEquals(Heard("spiel queen", listOf("spiel queen")), VoskResults.join(Heard("spiel"), Heard("queen")))
    }

    private val incomplete: (String) -> Boolean = { GermanParser.isIncomplete(it) }

    @Test
    fun nothingSaid() {
        val w = CaptureWindow(incomplete, 0)
        assertNull(w.tick(1_000))
        assertTrue(w.wantsPartial)
        assertEquals(Heard(""), w.tick(2_100))
    }

    @Test
    fun completeCommandReturnsAtOnce() {
        val w = CaptureWindow(incomplete, 0)
        w.partial("timer")
        assertFalse(w.wantsPartial)
        assertNull(w.tick(2_500))                         // speaking, so no 2 s timeout
        assertEquals("timer fünf minuten", w.final(Heard("timer fünf minuten"), 2_600)?.text)
    }

    @Test
    fun incompleteWaitsAndJoins() {
        val w = CaptureWindow(incomplete, 0)
        w.partial("stell")
        assertNull(w.final(Heard("stell einen timer auf"), 1_500))
        assertTrue(w.wantsPartial)
        assertNull(w.tick(4_000))
        w.partial("fünf")
        assertFalse(w.wantsPartial)
        assertNull(w.tick(6_000))                         // speaking again: wait for the final result
        assertEquals("stell einen timer auf fünf minuten", w.final(Heard("fünf minuten"), 6_200)?.text)
    }

    @Test
    fun incompleteGivesUpAfterFourSeconds() {
        val w = CaptureWindow(incomplete, 0)
        w.partial("spiel")
        assertNull(w.final(Heard("spiel"), 1_000))
        assertNull(w.tick(4_900))
        assertEquals(Heard("spiel"), w.tick(5_100))
    }

    @Test
    fun capAtEightSeconds() {
        val w = CaptureWindow(incomplete, 0)
        w.partial("stell")
        assertNull(w.final(Heard("stell einen timer"), 3_000))
        w.partial("auf")
        assertFalse(w.timedOut(7_900))
        assertTrue(w.timedOut(8_100))
        assertEquals("stell einen timer auf zehn", w.finish(Heard("auf zehn")).text)
        assertEquals("stell einen timer", w.finish(Heard("")).text)
        // A final result after the cap is returned even when still incomplete.
        assertEquals("stell einen timer auf", w.final(Heard("auf"), 8_100)?.text)
    }

    @Test
    fun emptyFinalKeepsListening() {
        val w = CaptureWindow(incomplete, 0)
        assertNull(w.final(Heard(""), 500))
        assertEquals(Heard(""), w.tick(2_100))
    }

    @Test
    fun pcmBufferKeepsTheUtterance() {
        val pcm = PcmBuffer(100_000)
        val frame = ShortArray(1280)
        var next = 0
        repeat(40) {                                      // 51 200 samples: grows past the first 2 s
            for (i in frame.indices) frame[i] = (next++ % 30_000).toShort()
            pcm.append(frame)
        }
        assertEquals(51_200, pcm.size)
        assertEquals(3_200L, pcm.millis(16_000))
        assertFalse(pcm.overflow)
        val got = ArrayList<Short>()
        val sizes = ArrayList<Int>()
        pcm.forEachChunk(ShortArray(4000)) { chunk, n ->
            sizes.add(n)
            for (i in 0 until n) got.add(chunk[i])
        }
        assertEquals(List(12) { 4000 } + 3200, sizes)
        assertEquals(List(51_200) { (it % 30_000).toShort() }, got)
        pcm.clear()
        assertEquals(0, pcm.size)
        var calls = 0
        pcm.forEachChunk(ShortArray(4000)) { _, _ -> calls++ }
        assertEquals(0, calls)
    }

    @Test
    fun pcmBufferStopsAtItsCapacity() {
        val pcm = PcmBuffer(3000)
        pcm.append(ShortArray(1280) { 1 })
        pcm.append(ShortArray(1280) { 2 })
        assertFalse(pcm.overflow)
        pcm.append(ShortArray(1280) { 3 })
        assertTrue(pcm.overflow)
        assertEquals(3000, pcm.size)
        val got = ArrayList<Short>()
        pcm.forEachChunk(ShortArray(1000)) { chunk, n -> for (i in 0 until n) got.add(chunk[i]) }
        assertEquals(List(1280) { 1.toShort() } + List(1280) { 2.toShort() } + List(440) { 3.toShort() }, got)
        pcm.append(ShortArray(10), 5)
        assertEquals(3000, pcm.size)
        pcm.clear()
        assertFalse(pcm.overflow)
        pcm.append(ShortArray(100), 40)
        assertEquals(40, pcm.size)
    }
}
