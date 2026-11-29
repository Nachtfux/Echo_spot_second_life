package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which status the start screen shows (headline, second line, ring, icon, tap action). */
class StatusModelTest {

    private fun input(
        state: ServiceState = ServiceState.LISTENING,
        mode: String = Prefs.WAKE_ALEXA,
        hasMic: Boolean = true,
        running: Boolean = true,
        silenced: Boolean = false,
        error: ErrorKind = ErrorKind.NONE,
        installed: Boolean = true,
    ) = StatusInput(hasMic, running, state, mode, silenced, error, installed)

    private fun select(i: StatusInput) = StatusModel.select(i)

    @Test
    fun listeningForACommandWordBreathesAndPointsToTheButton() {
        for (mode in listOf(Prefs.WAKE_ALEXA, Prefs.WAKE_JARVIS)) {
            val s = select(input(mode = mode))
            assertEquals(Headline.LISTENING_FOR, s.headline)
            assertEquals(Detail.ASSISTANT_BUTTON, s.detail)
            assertEquals(Ring.BREATHING, s.ring)
            assertEquals(SpotIcon.MIC, s.icon)
            assertEquals(StatusTap.NONE, s.tap)
            assertFalse(s.isError)
        }
    }

    @Test
    fun listeningForTheAssistantWord() {
        val s = select(input(mode = Prefs.WAKE_ASSISTANT))
        assertEquals(Headline.LISTENING_FOR, s.headline)
        assertEquals(Detail.ASSISTANT_AND_COMMANDS, s.detail)
        assertEquals(Ring.BREATHING, s.ring)
    }

    @Test
    fun wakeWordOffHasNoRing() {
        val s = select(input(mode = Prefs.WAKE_OFF))
        assertEquals(Headline.WAKE_OFF, s.headline)
        assertEquals(Detail.ASSISTANT_BUTTON, s.detail)
        assertEquals(Ring.NONE, s.ring)
        assertEquals(SpotIcon.MIC_OFF, s.icon)
    }

    @Test
    fun pausedWhileTheAssistantTalks() {
        for (mode in Prefs.WAKE_MODES) {
            val s = select(input(state = ServiceState.PAUSED, mode = mode))
            assertEquals(Headline.PAUSED, s.headline)
            assertEquals(Detail.RESUMES_AFTER, s.detail)
            assertEquals(Ring.STEADY, s.ring)
            assertEquals(SpotIcon.PAUSE, s.icon)
        }
    }

    @Test
    fun startingShowsNoRing() {
        for (state in listOf(ServiceState.STARTING, ServiceState.STOPPED)) {
            val s = select(input(state = state))
            assertEquals(Headline.STARTING, s.headline)
            assertEquals(Detail.NONE, s.detail)
            assertEquals(Ring.NONE, s.ring)
        }
    }

    @Test
    fun stoppedByTheUserCanBeStartedByTapping() {
        val s = select(input(running = false, state = ServiceState.STOPPED))
        assertEquals(Headline.STOPPED, s.headline)
        assertEquals(Detail.TAP_TO_START, s.detail)
        assertEquals(StatusTap.START, s.tap)
        assertFalse(s.isError)
    }

    @Test
    fun missingMicrophoneWinsAndOpensTheSetup() {
        for (running in listOf(true, false)) {
            val s = select(input(hasMic = false, running = running, state = ServiceState.ERROR, error = ErrorKind.OTHER))
            assertEquals(Headline.NO_MIC, s.headline)
            assertEquals(Detail.TAP_TO_SET_UP, s.detail)
            assertEquals(StatusTap.SET_UP, s.tap)
            assertTrue(s.isError)
        }
    }

    @Test
    fun errorsInPlainWordsWithARestart() {
        val table = mapOf(
            ErrorKind.MIC_PERMISSION to Headline.NO_MIC,
            ErrorKind.MIC to Headline.MIC_FAILED,
            ErrorKind.MODEL to Headline.MODEL_FAILED,
            ErrorKind.OTHER to Headline.FAILED,
            ErrorKind.NONE to Headline.FAILED,
        )
        for ((kind, headline) in table) {
            val s = select(input(state = ServiceState.ERROR, error = kind))
            assertEquals("$kind", headline, s.headline)
            assertEquals(Ring.ERROR, s.ring)
            assertTrue(s.isError)
            val tap = if (kind == ErrorKind.MIC_PERMISSION) StatusTap.SET_UP else StatusTap.RESTART
            assertEquals("$kind", tap, s.tap)
        }
    }

    @Test
    fun silencedMicrophoneOffersARestart() {
        val s = select(input(silenced = true))
        assertEquals(Headline.MIC_SILENT, s.headline)
        assertEquals(StatusTap.RESTART, s.tap)
        assertTrue(s.isError)
    }

    @Test
    fun missingAssistantAppIsTheSecondLineInRed() {
        for (mode in Prefs.WAKE_MODES) {
            val s = select(input(mode = mode, installed = false))
            assertEquals(mode, Detail.ASSISTANT_MISSING, s.detail)
            assertTrue(s.detailIsError)
            assertFalse("the listener itself is fine", s.isError)
        }
    }

    @Test
    fun classifyErrorTexts() {
        val perm = "Das Mikrofon ist nicht erlaubt"
        val mic = listOf("Das Mikrofon ließ sich nicht öffnen", "Das Mikrofon liefert keinen Ton mehr")
        val model = listOf("Das Aktivierungswort ließ sich nicht laden")
        fun kind(msg: String?) = StatusModel.classifyError(msg, perm, mic, model)
        assertEquals(ErrorKind.NONE, kind(null))
        assertEquals(ErrorKind.NONE, kind(" "))
        assertEquals(ErrorKind.MIC_PERMISSION, kind(perm))
        assertEquals(ErrorKind.MIC, kind(mic[0]))
        assertEquals(ErrorKind.MIC, kind(mic[1]))
        assertEquals(ErrorKind.MIC, kind("AudioRecord.getMinBufferSize = -2"))
        assertEquals(ErrorKind.MODEL, kind(model[0]))
        assertEquals(ErrorKind.OTHER, kind("Das Zuhören konnte nicht starten"))
    }

    @Test
    fun setupAsksForTheFirstMissingStep() {
        val all = SetupStep.entries.associateWith { true }
        assertNull(SetupStep.current(all))
        assertEquals(SetupStep.MIC, SetupStep.current(emptyMap()))
        assertEquals(SetupStep.A11Y, SetupStep.current(all + (SetupStep.A11Y to false) + (SetupStep.OVERLAY to false)))
        assertEquals(SetupStep.OVERLAY, SetupStep.current(all + (SetupStep.OVERLAY to false)))
        assertEquals(SetupStep.MIC, SetupStep.current(all + (SetupStep.MIC to false)))
    }
}
