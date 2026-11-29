package ai.pocket.heyclaude

import ai.pocket.heyclaude.command.ResumePolicy
import kotlin.math.min

/** What started a trigger: the wake / command word, or the middle button / TRIGGER_NOW. */
enum class TriggerSource { WAKE_WORD, BUTTON }

/** What [WakeWordService] does after a trigger. */
enum class WakeOutcome {
    /** The words after the trigger are a voice command: run it. */
    RUN_COMMAND,
    /** Meant as a command ([ai.pocket.heyclaude.command.CommandParser.looksLikeCommand]) but not understood: say so. */
    NOT_UNDERSTOOD,
    /** Talk that is no command: the word probably fired on room conversation (silent). */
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
 *    talk that looks like a command = NOT_UNDERSTOOD, other talk = FALSE_ALARM,
 * 4. "off" (no wake word listens, so this should not happen): QUIET,
 * 5. assistant wake word: a real "Hey Claude" is followed by a pause (you wait for the tone);
 *    more than [falseAlarmWords] words without a command = NOT_UNDERSTOOD / FALSE_ALARM as in 3,
 *    else LAUNCH.
 */
object WakeDecision {
    /** More words than this after the assistant wake word, without a command = no assistant. */
    const val FALSE_ALARM_WORDS = 2

    /** Added to the wake threshold while Spot Voice speaks, and [SPEAKING_TAIL_MS] after it. */
    const val SPEAKING_BOOST = 0.15f
    const val SPEAKING_TAIL_MS = 300L
    private const val MAX_THRESHOLD = 0.99f

    /**
     * [cmd] = what was heard after the word ([CommandSession.capture]): null without a Vosk
     * model or for a button trigger, "" when nothing was said. [hasAction] = [cmd] parsed to a
     * voice command, [looksLikeCommand] = the parser thinks the unparsed [cmd] was meant as one.
     */
    fun decide(
        mode: String,
        source: TriggerSource,
        cmd: String?,
        hasAction: Boolean,
        looksLikeCommand: Boolean = false,
        falseAlarmWords: Int = FALSE_ALARM_WORDS,
    ): WakeOutcome = when {
        source == TriggerSource.BUTTON -> WakeOutcome.LAUNCH
        hasAction -> WakeOutcome.RUN_COMMAND
        Prefs.isCommandWord(mode) -> when {
            cmd.isNullOrBlank() -> WakeOutcome.QUIET
            looksLikeCommand -> WakeOutcome.NOT_UNDERSTOOD
            else -> WakeOutcome.FALSE_ALARM
        }
        mode == Prefs.WAKE_OFF -> WakeOutcome.QUIET
        words(cmd) > falseAlarmWords -> if (looksLikeCommand) WakeOutcome.NOT_UNDERSTOOD else WakeOutcome.FALSE_ALARM
        else -> WakeOutcome.LAUNCH
    }

    /** HEARD / FEED_WAV: the command-word rules of [mode] (or "alexa"), never the assistant. */
    fun decideHeard(mode: String, cmd: String?, hasAction: Boolean, looksLikeCommand: Boolean): WakeOutcome =
        decide(commandWordMode(mode), TriggerSource.WAKE_WORD, cmd, hasAction, looksLikeCommand)

    /**
     * After a trigger of the wake loop: [fed] = the word was found in a FEED_WAV test file
     * (`--ez wake true`), which follows [decideHeard] like every test source; else [decide].
     */
    fun decideTrigger(mode: String, source: TriggerSource, fed: Boolean, cmd: String?, hasAction: Boolean, looksLikeCommand: Boolean): WakeOutcome =
        if (fed && source == TriggerSource.WAKE_WORD) decideHeard(mode, cmd, hasAction, looksLikeCommand)
        else decide(mode, source, cmd, hasAction, looksLikeCommand)

    /** [mode] if it is a command word, else "alexa". */
    fun commandWordMode(mode: String): String = if (Prefs.isCommandWord(mode)) mode else Prefs.WAKE_ALEXA

    /** True while we speak and for [SPEAKING_TAIL_MS] after the last frame we saw us speaking. */
    fun speakingRecently(speaking: Boolean, nowMs: Long, lastSpeakingMs: Long): Boolean =
        speaking || (lastSpeakingMs > 0 && nowMs - lastSpeakingMs < SPEAKING_TAIL_MS)

    /** The wake threshold, raised by [SPEAKING_BOOST] while our own speech could trigger it. */
    fun wakeThreshold(base: Float, speakingRecently: Boolean): Float =
        if (speakingRecently) min(base + SPEAKING_BOOST, MAX_THRESHOLD) else base

    fun words(text: String?): Int = text?.split(Regex("\\s+"))?.count { it.isNotBlank() } ?: 0
}

/** What to do with the music after a command session; see [ResumeRule]. */
data class ResumeSteps(
    /** Undo [Hooks.duckForCapture] (our radio plays at full volume again). */
    val unduck: Boolean,
    /** Media key PLAY: we paused the music with a media key and the command wants it back. */
    val play: Boolean,
    /** Media key PAUSE: ducked music must not play on under the assistant. */
    val pause: Boolean = false,
)

/**
 * Music held by a capture: paused with a media key ([pausedByKey]) or ducked by
 * [Hooks.duckForCapture] ([ducked]); the answer decides what happens next ([ResumePolicy]):
 * - RESUME: restore what we paused or ducked,
 * - KEEP_PAUSED: no play; ducking is still undone (the command paused the player itself),
 * - NEW_PLAYBACK: the command started playback; only ducking is undone.
 */
object ResumeRule {
    fun after(policy: ResumePolicy, pausedByKey: Boolean, ducked: Boolean) =
        ResumeSteps(unduck = ducked, play = pausedByKey && policy == ResumePolicy.RESUME)

    /** The assistant opens: music stays paused for the conversation (ducked music is paused now). */
    fun forLaunch(pausedByKey: Boolean, ducked: Boolean) =
        ResumeSteps(unduck = ducked, play = false, pause = ducked && !pausedByKey)
}
