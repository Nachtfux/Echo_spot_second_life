package ai.pocket.heyclaude

import ai.pocket.heyclaude.WakeOutcome.FALSE_ALARM
import ai.pocket.heyclaude.WakeOutcome.LAUNCH
import ai.pocket.heyclaude.WakeOutcome.NOT_UNDERSTOOD
import ai.pocket.heyclaude.WakeOutcome.QUIET
import ai.pocket.heyclaude.WakeOutcome.RUN_COMMAND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What happens after a trigger, for every wake mode × trigger source × heard text. */
class WakeDecisionTest {

    /**
     * Heard after the word: label, text (null = no Vosk model / button), parsed to a command?,
     * does the parser think the unparsed text was meant as a command?
     */
    private data class Heard(val label: String, val cmd: String?, val hasAction: Boolean, val looks: Boolean = false)

    private val command = Heard("command", "spiel queen", true)
    private val nothing = Heard("nothing said", "", false)
    private val blank = Heard("blank", "  ", false)
    private val noVosk = Heard("no Vosk model", null, false)
    private val chatter = Heard("chatter", "und dann hat sie gesagt dass wir morgen", false)
    private val oneWord = Heard("one word", "hallo", false)
    private val twoWords = Heard("two words", "wie spät", false)
    private val threeWords = Heard("three words", "wie spät ist", false)
    private val missed = Heard("missed command", "stell einen wecker auf irgendwann", false, looks = true)
    private val missedShort = Heard("missed short command", "wecker stellen", false, looks = true)
    private val all = listOf(command, nothing, blank, noVosk, chatter, oneWord, twoWords, threeWords, missed, missedShort)

    private fun decide(mode: String, source: TriggerSource, h: Heard) =
        WakeDecision.decide(mode, source, h.cmd, h.hasAction, h.looks)

    private fun assertTable(mode: String, source: TriggerSource, expected: Map<Heard, WakeOutcome>) {
        assertEquals("table for $mode/$source must cover every case", all.toSet(), expected.keys)
        val wrong = expected.filter { (h, want) -> decide(mode, source, h) != want }
            .map { (h, want) -> "${h.label}: want $want, got ${decide(mode, source, h)}" }
        assertTrue("$mode/$source: $wrong", wrong.isEmpty())
    }

    @Test
    fun buttonAlwaysOpensTheAssistant() {
        for (mode in Prefs.WAKE_MODES + listOf("bogus", "")) {
            for (h in all) {
                assertEquals("$mode/${h.label}", LAUNCH, decide(mode, TriggerSource.BUTTON, h))
            }
        }
    }

    @Test
    fun commandWordNeverOpensTheAssistant() {
        for (mode in listOf(Prefs.WAKE_ALEXA, Prefs.WAKE_JARVIS)) {
            assertTable(
                mode, TriggerSource.WAKE_WORD,
                mapOf(
                    command to RUN_COMMAND,
                    nothing to QUIET,
                    blank to QUIET,
                    noVosk to QUIET,
                    chatter to FALSE_ALARM,
                    oneWord to FALSE_ALARM,
                    twoWords to FALSE_ALARM,
                    threeWords to FALSE_ALARM,
                    missed to NOT_UNDERSTOOD,
                    missedShort to NOT_UNDERSTOOD,
                ),
            )
        }
    }

    @Test
    fun assistantWakeWordKeepsTheOldBehaviour() {
        assertTable(
            Prefs.WAKE_ASSISTANT, TriggerSource.WAKE_WORD,
            mapOf(
                command to RUN_COMMAND,
                nothing to LAUNCH,
                blank to LAUNCH,
                noVosk to LAUNCH,
                chatter to FALSE_ALARM,
                oneWord to LAUNCH,                  // short reply -> assistant
                twoWords to LAUNCH,
                threeWords to FALSE_ALARM,          // > FALSE_ALARM_WORDS without a command
                missed to NOT_UNDERSTOOD,           // long, and meant as a command
                missedShort to LAUNCH,              // short: the assistant may know it
            ),
        )
    }

    @Test
    fun unknownModeActsLikeAssistant() {
        for (h in all) {
            assertEquals(
                h.label,
                decide(Prefs.WAKE_ASSISTANT, TriggerSource.WAKE_WORD, h),
                decide("bogus", TriggerSource.WAKE_WORD, h),
            )
        }
    }

    @Test
    fun offWithoutButtonDoesNothing() {
        // No word listens with "off"; should a trigger come anyway, only a command runs.
        assertTable(
            Prefs.WAKE_OFF, TriggerSource.WAKE_WORD,
            mapOf(
                command to RUN_COMMAND,
                nothing to QUIET,
                blank to QUIET,
                noVosk to QUIET,
                chatter to QUIET,
                oneWord to QUIET,
                twoWords to QUIET,
                threeWords to QUIET,
                missed to QUIET,
                missedShort to QUIET,
            ),
        )
    }

    @Test
    fun heardHookUsesCommandWordRulesInEveryMode() {
        for (mode in Prefs.WAKE_MODES + listOf("bogus", "")) {
            for (h in all) {
                val got = WakeDecision.decideHeard(mode, h.cmd, h.hasAction, h.looks)
                assertNotEquals("$mode/${h.label} must never open the assistant", LAUNCH, got)
                // Same answer as the command word itself.
                val ref = WakeDecision.commandWordMode(mode)
                assertEquals("$mode/${h.label}", decide(ref, TriggerSource.WAKE_WORD, h), got)
            }
        }
        assertEquals(Prefs.WAKE_ALEXA, WakeDecision.commandWordMode(Prefs.WAKE_ASSISTANT))
        assertEquals(Prefs.WAKE_ALEXA, WakeDecision.commandWordMode(Prefs.WAKE_OFF))
        assertEquals(Prefs.WAKE_JARVIS, WakeDecision.commandWordMode(Prefs.WAKE_JARVIS))
        assertEquals(RUN_COMMAND, WakeDecision.decideHeard(Prefs.WAKE_ASSISTANT, "timer fünf minuten", true, false))
        assertEquals(NOT_UNDERSTOOD, WakeDecision.decideHeard(Prefs.WAKE_OFF, "timer bla", false, true))
        assertEquals(FALSE_ALARM, WakeDecision.decideHeard(Prefs.WAKE_ASSISTANT, "hallo", false, false))
        assertEquals(QUIET, WakeDecision.decideHeard(Prefs.WAKE_ASSISTANT, "", false, true))
    }

    @Test
    fun fedWakeWordNeverOpensTheAssistant() {
        // FEED_WAV --ez wake true: "Hey Claude" (+ up to 2 words) from a test file in wake mode "assistant".
        for (mode in Prefs.WAKE_MODES + listOf("bogus", "")) {
            for (h in all) {
                val got = WakeDecision.decideTrigger(mode, TriggerSource.WAKE_WORD, true, h.cmd, h.hasAction, h.looks)
                assertNotEquals("$mode/${h.label}", LAUNCH, got)
                assertEquals("$mode/${h.label}", WakeDecision.decideHeard(mode, h.cmd, h.hasAction, h.looks), got)
                // A real word keeps the normal rules.
                assertEquals(decide(mode, TriggerSource.WAKE_WORD, h),
                    WakeDecision.decideTrigger(mode, TriggerSource.WAKE_WORD, false, h.cmd, h.hasAction, h.looks))
            }
        }
        assertEquals(QUIET, WakeDecision.decideTrigger(Prefs.WAKE_ASSISTANT, TriggerSource.WAKE_WORD, true, "", false, false))
        assertEquals(LAUNCH, WakeDecision.decideTrigger(Prefs.WAKE_ASSISTANT, TriggerSource.WAKE_WORD, false, "", false, false))
        assertEquals("the button still opens it", LAUNCH,
            WakeDecision.decideTrigger(Prefs.WAKE_ASSISTANT, TriggerSource.BUTTON, true, null, false, false))
    }

    @Test
    fun falseAlarmWordsIsConfigurable() {
        val words = "eins zwei drei vier"
        assertEquals(LAUNCH, WakeDecision.decide(Prefs.WAKE_ASSISTANT, TriggerSource.WAKE_WORD, words, false, falseAlarmWords = 4))
        assertEquals(FALSE_ALARM, WakeDecision.decide(Prefs.WAKE_ASSISTANT, TriggerSource.WAKE_WORD, words, false, falseAlarmWords = 3))
        assertEquals(2, WakeDecision.FALSE_ALARM_WORDS)
    }

    @Test
    fun thresholdIsRaisedWhileSpeaking() {
        assertEquals(0.5f, WakeDecision.wakeThreshold(0.5f, false), 1e-6f)
        assertEquals(0.65f, WakeDecision.wakeThreshold(0.5f, true), 1e-6f)
        assertEquals(0.99f, WakeDecision.wakeThreshold(0.9f, true), 1e-6f)    // capped
        assertEquals(0.15f, WakeDecision.SPEAKING_BOOST, 1e-6f)

        val tail = WakeDecision.SPEAKING_TAIL_MS
        assertTrue(WakeDecision.speakingRecently(true, 10_000, 0))
        assertFalse(WakeDecision.speakingRecently(false, 10_000, 0))              // never spoke
        assertTrue(WakeDecision.speakingRecently(false, 10_000 + tail - 1, 10_000))
        assertFalse(WakeDecision.speakingRecently(false, 10_000 + tail, 10_000))
    }

    @Test
    fun wordCount() {
        assertEquals(0, WakeDecision.words(null))
        assertEquals(0, WakeDecision.words(""))
        assertEquals(0, WakeDecision.words("   "))
        assertEquals(2, WakeDecision.words("  wie   spät "))
    }

    @Test
    fun commandWordModes() {
        assertTrue(Prefs.isCommandWord(Prefs.WAKE_ALEXA))
        assertTrue(Prefs.isCommandWord(Prefs.WAKE_JARVIS))
        assertFalse(Prefs.isCommandWord(Prefs.WAKE_ASSISTANT))
        assertFalse(Prefs.isCommandWord(Prefs.WAKE_OFF))
        assertFalse(Prefs.isCommandWord(null))
        assertEquals("alexa_v0.1.onnx", Prefs.commandWordModel(Prefs.WAKE_ALEXA))
        assertEquals("hey_jarvis_v0.1.onnx", Prefs.commandWordModel(Prefs.WAKE_JARVIS))
        assertNull(Prefs.commandWordModel(Prefs.WAKE_ASSISTANT))
        assertNull(Prefs.commandWordModel(Prefs.WAKE_OFF))
        assertEquals(listOf("alexa", "hey_jarvis", "assistant", "off"), Prefs.WAKE_MODES)
        assertEquals(listOf("a11y", "alarm", "assistant"), Prefs.SPEECH_MODES)
    }
}
