package ai.pocket.heyclaude

/** What started a trigger: the wake / command word, or the middle button / TRIGGER_NOW. */
enum class TriggerSource { WAKE_WORD, BUTTON }

/** What [WakeWordService] does after a trigger. */
enum class WakeOutcome {
    /** The words after the trigger are a voice command: run it. */
    RUN_COMMAND,
    /** Talk that is no command: the word probably fired on room conversation (NACK tone). */
    FALSE_ALARM,
    /** Nothing (understood) after a command word: do nothing, no tone. */
    QUIET,
    /** Open the assistant. */
    LAUNCH,
}

/**
 * The decision after a trigger, per wake mode ([Prefs.wakeMode]). No Android calls (only the
 * mode constants and [Prefs.isCommandWord]), so it is covered by JVM unit tests.
 *
 * The rules, in order:
 * 1. the middle button always opens the assistant,
 * 2. a recognised voice command runs (every mode),
 * 3. command word ("alexa", "hey_jarvis"): never the assistant; silence / no Vosk model = QUIET,
 *    other talk = FALSE_ALARM,
 * 4. "off" (no wake word listens, so this should not happen): QUIET,
 * 5. assistant wake word: a real "Hey Claude" is followed by a pause (you wait for the tone);
 *    more than [falseAlarmWords] words without a command = FALSE_ALARM, else LAUNCH.
 */
object WakeDecision {
    /** More words than this after the assistant wake word, without a command = false alarm. */
    const val FALSE_ALARM_WORDS = 2

    /**
     * [cmd] = what was heard after the word ([WakeWordService] captureCommand): null without a
     * Vosk model or for a button trigger, "" when nothing was said. [hasAction] = [cmd] parsed
     * to a voice command.
     */
    fun decide(
        mode: String,
        source: TriggerSource,
        cmd: String?,
        hasAction: Boolean,
        falseAlarmWords: Int = FALSE_ALARM_WORDS,
    ): WakeOutcome = when {
        source == TriggerSource.BUTTON -> WakeOutcome.LAUNCH
        hasAction -> WakeOutcome.RUN_COMMAND
        Prefs.isCommandWord(mode) -> if (cmd.isNullOrBlank()) WakeOutcome.QUIET else WakeOutcome.FALSE_ALARM
        mode == Prefs.WAKE_OFF -> WakeOutcome.QUIET
        words(cmd) > falseAlarmWords -> WakeOutcome.FALSE_ALARM
        else -> WakeOutcome.LAUNCH
    }

    fun words(text: String?): Int = text?.split(Regex("\\s+"))?.count { it.isNotBlank() } ?: 0
}
