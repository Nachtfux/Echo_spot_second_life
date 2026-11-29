package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.Prefs.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "Niedrig / Normal / Hoch" map to the same values as scripts/lib.sh (sensitivity_frames, command_word_frames). */
class SensitivityTest {

    @Test
    fun presetsMatchTheInstaller() {
        // lib.sh: command_word_frames low 4 / normal 3 / high 2 at threshold 0.5,
        // sensitivity_frames low 5 / normal 4 / high 3 at assistant threshold 0.6.
        assertEquals(4, Sensitivity.LOW.commandWordFrames)
        assertEquals(3, Sensitivity.NORMAL.commandWordFrames)
        assertEquals(2, Sensitivity.HIGH.commandWordFrames)
        assertEquals(5, Sensitivity.LOW.assistantFrames)
        assertEquals(4, Sensitivity.NORMAL.assistantFrames)
        assertEquals(3, Sensitivity.HIGH.assistantFrames)
        assertEquals(0.5f, Prefs.PRESET_COMMAND_WORD_THRESHOLD, 0f)
        assertEquals(0.6f, Prefs.PRESET_ASSISTANT_THRESHOLD, 0f)
    }

    @Test
    fun higherSensitivityNeedsFewerFrames() {
        val order = listOf(Sensitivity.LOW, Sensitivity.NORMAL, Sensitivity.HIGH)
        for (commandWord in listOf(true, false)) {
            val frames = order.map { it.frames(commandWord) }
            assertEquals("strictly falling for commandWord=$commandWord", frames.sortedDescending().distinct(), frames)
        }
    }

    @Test
    fun framesOfTheActiveWord() {
        assertEquals(3, Sensitivity.NORMAL.frames(commandWord = true))
        assertEquals(4, Sensitivity.NORMAL.frames(commandWord = false))
    }

    @Test
    fun matchFindsThePresetOfTheActiveWord() {
        assertEquals(Sensitivity.LOW, Sensitivity.match(commandWord = true, frames = 4))
        assertEquals(Sensitivity.NORMAL, Sensitivity.match(commandWord = true, frames = 3))
        assertEquals(Sensitivity.HIGH, Sensitivity.match(commandWord = true, frames = 2))
        assertEquals(Sensitivity.LOW, Sensitivity.match(commandWord = false, frames = 5))
        assertEquals(Sensitivity.NORMAL, Sensitivity.match(commandWord = false, frames = 4))
        assertEquals(Sensitivity.HIGH, Sensitivity.match(commandWord = false, frames = 3))
    }

    @Test
    fun appDefaultsShowNormal() {
        // Prefs defaults: command_word_frames 3, trigger_frames 4 (DEFAULT_TRIGGER_FRAMES).
        assertEquals(Sensitivity.NORMAL, Sensitivity.match(commandWord = true, frames = 3))
        assertEquals(Sensitivity.NORMAL, Sensitivity.match(commandWord = false, frames = Prefs.DEFAULT_TRIGGER_FRAMES))
    }

    @Test
    fun ownValuesMatchNoPreset() {
        assertNull(Sensitivity.match(commandWord = true, frames = 1))
        assertNull(Sensitivity.match(commandWord = true, frames = 5))
        assertNull(Sensitivity.match(commandWord = false, frames = 2))
        assertNull(Sensitivity.match(commandWord = false, frames = 10))
    }

    @Test
    fun idsRoundTrip() {
        for (s in Sensitivity.entries) assertEquals(s, Sensitivity.fromId(s.id))
        assertEquals(listOf("low", "normal", "high"), Sensitivity.entries.map { it.id })
        assertNull(Sensitivity.fromId("medium"))
        assertNull(Sensitivity.fromId(null))
    }
}
