package ai.pocket.heyclaude.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The mic test counts "erkannt" like the listener: N consecutive frames at or above the threshold. */
class TriggerCounterTest {

    private fun detections(threshold: Float, frames: Int, scores: List<Float>): Int {
        val c = TriggerCounter(threshold, frames)
        return scores.count { c.feed(it) }
    }

    @Test
    fun needsConsecutiveFrames() {
        assertEquals(0, detections(0.5f, 3, listOf(0.6f, 0.6f, 0.1f, 0.6f, 0.6f)))
        assertEquals(1, detections(0.5f, 3, listOf(0.6f, 0.6f, 0.6f)))
        assertEquals(1, detections(0.5f, 3, listOf(0.5f, 0.5f, 0.5f)))   // at the threshold counts
    }

    @Test
    fun firesOnTheFrameThatCompletesIt() {
        val c = TriggerCounter(0.6f, 2)
        assertFalse(c.feed(0.9f))
        assertTrue(c.feed(0.9f))
    }

    @Test
    fun oneDetectionPerWordUntilTheScoreDrops() {
        val word = List(10) { 0.9f }
        assertEquals(1, detections(0.5f, 2, word))
        assertEquals(2, detections(0.5f, 2, word + 0.1f + word))
    }

    @Test
    fun zeroFramesActLikeOne() {
        assertEquals(1, detections(0.5f, 0, listOf(0.9f)))
    }
}
