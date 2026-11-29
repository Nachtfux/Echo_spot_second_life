package ai.pocket.heyclaude

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.OverlayKind
import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandContext
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.Heard
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.command.VoskRecognizer
import ai.pocket.heyclaude.media.MediaKeys
import ai.pocket.heyclaude.speech.Earcon
import ai.pocket.heyclaude.speech.Speech
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent

/**
 * What follows a trigger of [WakeWordService], up to the answer: pause our music, beep, hear the
 * command ([VoskRecognizer]), decide ([WakeDecision]), run it ([CommandExecutor]), answer
 * ([Speech.feedback]) and resume the music per [ResumePolicy]. LAUNCH stays with the service.
 *
 * [read] fills a frame from the open [AudioSource] (false on errors), [stopped] = service stopping,
 * [clockActive] makes the clock pulse while we listen.
 */
internal class CommandSession(
    private val ctx: Context,
    private val read: (AudioSource, ShortArray) -> Boolean,
    private val stopped: () -> Boolean,
    private val clockActive: () -> Unit,
) {
    companion object {
        @Volatile var falseAlarms = 0
            private set
        private const val RESUME_AFTER_COMMAND_MS = 400L
        private const val RESUME_AFTER_IGNORE_MS = 300L
    }

    private val main = Handler(Looper.getMainLooper())
    /** Set by [capture] when it paused our music. */
    @Volatile private var musicWasPlaying = false

    /**
     * Right after the word, with the mic still open: what was said? null when voice commands
     * are off (no Vosk model), text "" when nothing was said. Runs on the worker thread.
     */
    fun capture(src: AudioSource, frame: ShortArray, mode: String): Heard? {
        musicWasPlaying = false                            // only set when we pause it below
        if (!VoiceCommands.ready) {
            // "Heard you" before the assistant opens. A command word without Vosk can do nothing
            // (QUIET), so it stays silent instead of chiming on every false wake.
            if (!Prefs.isCommandWord(mode)) Earcons.listenOn(ctx)
            return null
        }
        val audio = MediaKeys.audio(ctx)
        musicWasPlaying = audio.isMusicActive
        // Pause our own music so the command is understood (resumed per the command's ResumePolicy).
        if (musicWasPlaying) MediaKeys.send(audio, KeyEvent.KEYCODE_MEDIA_PAUSE)
        clockActive()
        Speech.feedback.earcon(Earcon.LISTEN)
        Clock.client.overlay("…", OverlayKind.LISTENING)
        Evt.log("capture_start", "mode" to mode, "music" to musicWasPlaying)
        val heard = try {
            VoskRecognizer.recognize(frame, { read(src, it) }, stopped)
        } catch (e: Throwable) {
            Log.e(Constants.TAG, "Command recognition failed", e)
            Heard("")
        }
        Log.i(Constants.TAG, "Command heard: '${heard.text}'")
        Evt.log("heard", "text" to heard.text, "alts" to heard.alternatives.size)
        if (heard.text.isNotEmpty()) Clock.client.overlay(heard.text, OverlayKind.HEARD)
        return heard
    }

    /** Decides and acts on what [capture] heard (null for a button trigger). Worker thread. */
    fun handle(mode: String, source: TriggerSource, heard: Heard?): WakeOutcome {
        val cmd = heard?.text
        val action = cmd?.let { VoiceCommands.parse(it) }
        val outcome = WakeDecision.decide(mode, source, cmd, action != null)
        Evt.log("decision", "outcome" to outcome.name, "action" to action?.toString())
        when (outcome) {
            WakeOutcome.RUN_COMMAND -> run(heard!!, action!!)
            // Talk that is no command: the word fired on room conversation.
            WakeOutcome.FALSE_ALARM -> ignoreFalseAlarm(cmd.orEmpty())
            WakeOutcome.QUIET -> ignoreQuiet(mode)
            WakeOutcome.LAUNCH -> if (!cmd.isNullOrEmpty()) Log.i(Constants.TAG, "Short reply '$cmd' -> assistant")
        }
        return outcome
    }

    /** COMMAND hook (main thread): run [text] like a voice command, without touching the music. */
    fun runTest(text: String) {
        val action = VoiceCommands.parse(text)
        Log.i(Constants.TAG, "Test command '$text' (${VoiceCommands.parser.lang}) -> $action")
        if (action != null) {
            CommandExecutor.run(ctx, action, CommandContext(text, source = "command")) { answer(it, paused = false) }
        }
    }

    private fun run(heard: Heard, action: Action) {
        Log.i(Constants.TAG, "Voice command '${heard.text}' -> $action")
        val paused = musicWasPlaying
        main.post {
            CommandExecutor.run(ctx, action, CommandContext(heard.text, heard.alternatives)) { answer(it, paused) }
        }
    }

    /** Main thread: overlay, then speech or earcon; music we [paused] resumes after the answer. */
    private fun answer(r: CommandResult, paused: Boolean) {
        r.overlay?.let { Clock.client.overlay(it, r.overlayKind) }
        val then = {
            if (paused && r.resume == ResumePolicy.RESUME) resumeMusic(RESUME_AFTER_COMMAND_MS)
        }
        val say = r.say
        if (say != null) {
            Evt.log("speak", "say" to say.toString())
            Speech.feedback.speak(say) {
                Evt.log("speak_done", "say" to say.toString())
                then()
            }
        } else {
            r.earcon?.let { Speech.feedback.earcon(it) }
            then()
        }
    }

    private fun ignoreFalseAlarm(text: String) {
        Log.i(Constants.TAG, "No command in '$text' -> probably a false alarm, not opening the assistant")
        falseAlarms++
        Speech.feedback.earcon(Earcon.NACK)
        if (musicWasPlaying) resumeMusic(RESUME_AFTER_IGNORE_MS)
    }

    /** Command word with nothing after it (or no Vosk model): no tone, the music plays on. */
    private fun ignoreQuiet(word: String) {
        Log.i(Constants.TAG, "$word without a command -> nothing to do")
        if (musicWasPlaying) resumeMusic(RESUME_AFTER_IGNORE_MS)
    }

    /** Plays the music again that [capture] paused. */
    private fun resumeMusic(delayMs: Long) {
        Evt.log("resume", "delay_ms" to delayMs)
        main.postDelayed({ MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PLAY) }, delayMs)
    }
}
