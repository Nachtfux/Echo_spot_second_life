package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Prefs

/** Ring of the start screen's status circle ([StatusOrb]). */
enum class Ring {
    /** Clay, breathing: the activation word listens. */
    BREATHING,
    /** Clay, still: a conversation runs (the listener is paused). */
    STEADY,
    /** Red: something needs attention. */
    ERROR,
    /** No ring: nothing listens. */
    NONE,
}

/** The listener's state as the start screen sees it (mirrors WakeWordService.State). */
enum class ServiceState { STOPPED, STARTING, LISTENING, PAUSED, ERROR }

/** What went wrong, from the listener's last error text ([StatusModel.classifyError]). */
enum class ErrorKind { NONE, MIC_PERMISSION, MIC, MODEL, OTHER }

/** Big serif line of the status block. */
enum class Headline {
    /** "Hört auf „Alexa“" (the word as argument). */
    LISTENING_FOR,
    /** "Aktivierungswort aus". */
    WAKE_OFF,
    /** "Pausiert – Claude ist dran". */
    PAUSED,
    STARTING,
    /** "Zuhören ist aus" (the user turned it off). */
    STOPPED,
    NO_MIC,
    MIC_SILENT,
    MIC_FAILED,
    MODEL_FAILED,
    FAILED,
}

/** Small second line of the status block. */
enum class Detail {
    NONE,
    /** "Claude: mittlere Taste". */
    ASSISTANT_BUTTON,
    /** "Für Claude und Sprachbefehle". */
    ASSISTANT_AND_COMMANDS,
    /** "Danach hört Spot Voice wieder zu". */
    RESUMES_AFTER,
    TAP_TO_START,
    TAP_TO_SET_UP,
    TAP_TO_RESTART,
    /** "Die Claude-App ist nicht installiert" (shown in red). */
    ASSISTANT_MISSING,
}

/** What tapping the status block does. */
enum class StatusTap { NONE, START, SET_UP, RESTART }

/** The three things Spot Voice needs, in the order the setup (SetupActivity) asks for them. */
enum class SetupStep {
    MIC,
    A11Y,
    OVERLAY;

    companion object {
        /** The first step that is not done (MIC, A11Y, OVERLAY), null when nothing is missing. */
        fun current(done: Map<SetupStep, Boolean>): SetupStep? = entries.firstOrNull { done[it] != true }
    }
}

data class StatusInput(
    val hasMic: Boolean,
    /** The listener service runs. */
    val running: Boolean,
    val state: ServiceState,
    /** One of [Prefs.WAKE_MODES]. */
    val wakeMode: String,
    /** The OS delivers only silence to the running listener. */
    val micSilenced: Boolean = false,
    val error: ErrorKind = ErrorKind.NONE,
    /** The app of the chosen assistant is installed. */
    val assistantInstalled: Boolean = true,
)

data class Status(
    val headline: Headline,
    val detail: Detail,
    val ring: Ring,
    val icon: SpotIcon,
    val tap: StatusTap,
) {
    /** Headline in red (errors only). */
    val isError: Boolean get() = ring == Ring.ERROR

    /** Second line in red. */
    val detailIsError: Boolean get() = detail == Detail.ASSISTANT_MISSING
}

/** Picks the status block of the start screen; plain Kotlin, see StatusModelTest. */
object StatusModel {

    fun select(i: StatusInput): Status = when {
        !i.hasMic -> Status(Headline.NO_MIC, Detail.TAP_TO_SET_UP, Ring.ERROR, SpotIcon.MIC_OFF, StatusTap.SET_UP)
        !i.running -> Status(Headline.STOPPED, Detail.TAP_TO_START, Ring.NONE, SpotIcon.MIC_OFF, StatusTap.START)
        i.state == ServiceState.ERROR -> error(i.error)
        i.micSilenced -> Status(Headline.MIC_SILENT, Detail.TAP_TO_RESTART, Ring.ERROR, SpotIcon.ALERT, StatusTap.RESTART)
        i.state == ServiceState.PAUSED -> Status(Headline.PAUSED, Detail.RESUMES_AFTER, Ring.STEADY, SpotIcon.PAUSE, StatusTap.NONE)
        i.state == ServiceState.LISTENING -> listening(i)
        else -> Status(Headline.STARTING, Detail.NONE, Ring.NONE, SpotIcon.MIC, StatusTap.NONE)
    }

    private fun error(kind: ErrorKind): Status = when (kind) {
        ErrorKind.MIC_PERMISSION ->
            Status(Headline.NO_MIC, Detail.TAP_TO_SET_UP, Ring.ERROR, SpotIcon.MIC_OFF, StatusTap.SET_UP)
        ErrorKind.MIC -> Status(Headline.MIC_FAILED, Detail.TAP_TO_RESTART, Ring.ERROR, SpotIcon.ALERT, StatusTap.RESTART)
        ErrorKind.MODEL -> Status(Headline.MODEL_FAILED, Detail.TAP_TO_RESTART, Ring.ERROR, SpotIcon.ALERT, StatusTap.RESTART)
        else -> Status(Headline.FAILED, Detail.TAP_TO_RESTART, Ring.ERROR, SpotIcon.ALERT, StatusTap.RESTART)
    }

    private fun listening(i: StatusInput): Status {
        val missing = !i.assistantInstalled
        return when {
            i.wakeMode == Prefs.WAKE_OFF -> Status(
                Headline.WAKE_OFF,
                if (missing) Detail.ASSISTANT_MISSING else Detail.ASSISTANT_BUTTON,
                Ring.NONE, SpotIcon.MIC_OFF, StatusTap.NONE,
            )
            Prefs.isCommandWord(i.wakeMode) -> Status(
                Headline.LISTENING_FOR,
                if (missing) Detail.ASSISTANT_MISSING else Detail.ASSISTANT_BUTTON,
                Ring.BREATHING, SpotIcon.MIC, StatusTap.NONE,
            )
            else -> Status(
                Headline.LISTENING_FOR,
                if (missing) Detail.ASSISTANT_MISSING else Detail.ASSISTANT_AND_COMMANDS,
                Ring.BREATHING, SpotIcon.MIC, StatusTap.NONE,
            )
        }
    }

    /**
     * Sorts the listener's last error text (WakeWordService.lastError, already in plain words) by
     * comparing it with the app's own error strings: [micPermission], the [mic] texts and the
     * [model] texts. The listener's raw "AudioRecord…" text counts as a microphone error.
     */
    fun classifyError(
        msg: String?,
        micPermission: String,
        mic: Collection<String>,
        model: Collection<String>,
    ): ErrorKind = when {
        msg.isNullOrBlank() -> ErrorKind.NONE
        msg == micPermission -> ErrorKind.MIC_PERMISSION
        msg in mic || msg.startsWith("AudioRecord") -> ErrorKind.MIC
        msg in model -> ErrorKind.MODEL
        else -> ErrorKind.OTHER
    }
}
