package ai.pocket.heyclaude

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockEnv
import ai.pocket.heyclaude.clock.ClockMath
import ai.pocket.heyclaude.clock.OverlayKind
import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandContext
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.Heard
import ai.pocket.heyclaude.command.parseHeard
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.command.VoskRecognizer
import ai.pocket.heyclaude.media.MediaKeys
import ai.pocket.heyclaude.speech.Earcon
import ai.pocket.heyclaude.speech.Speech
import ai.pocket.heyclaude.speech.Utterance
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import java.util.concurrent.atomic.AtomicBoolean

/** What [CommandSession.capture] heard, with the session number of its EVT lines. */
internal data class Capture(val sid: Int, val heard: Heard)

/**
 * What follows a trigger of [WakeWordService], up to the answer: quiet our music (duck our radio
 * via [Hooks.duckForCapture], else pause with a media key), beep, hear the command
 * ([VoskRecognizer]), decide ([WakeDecision]), run it ([CommandExecutor]), answer
 * ([Speech.feedback]) and, after the answer, restore the music per [ResumePolicy] ([ResumeRule]).
 * LAUNCH stays with the service.
 *
 * The adb hooks HEARD and FEED_WAV take the same path with the command-word rules, so they never
 * open the assistant. Every step logs an EVT line with the session number "sid".
 *
 * [read] fills a frame from an [AudioSource] (false on errors / end of data), [stopped] = service
 * stopping, [clockActive] / [clockIdle] make the clock pulse while a session runs.
 */
internal class CommandSession(
    private val ctx: Context,
    private val read: (AudioSource, ShortArray) -> Boolean,
    private val stopped: () -> Boolean,
    private val clockActive: () -> Unit,
    private val clockIdle: () -> Unit,
) {
    companion object {
        @Volatile var falseAlarms = 0
            private set
        /** Music comes back a moment after the answer (lets the tone end). */
        private const val RESUME_DELAY_MS = 300L
        /** Safety net: the answer counts as finished even if speech never calls back. */
        private const val SPEECH_TIMEOUT_MS = 20_000L
        /** 80 ms at 16 kHz, the wake loop's frame. */
        private const val FEED_FRAME = 1280
        private const val FEED_TAIL_MS = 1000
    }

    private val main = Handler(Looper.getMainLooper())

    /**
     * Guards [sid], [pausedByKey] and [ducked]. A newer capture takes over the music held by an
     * older session whose answer is still running; only the newest session restores it.
     */
    private val lock = Any()
    private var sid = 0
    /** The newest session has not finished yet. */
    private var open = false
    private var pausedByKey = false
    private var ducked = false

    // For DUMP_STATE.
    @Volatile var lastHeard: String? = null
        private set
    @Volatile var lastOutcome: WakeOutcome? = null
        private set
    @Volatile var lastAction: String? = null
        private set
    @Volatile var lastResult: String? = null
        private set
    val holdsMusic: Boolean get() = synchronized(lock) { pausedByKey || ducked }

    /**
     * Right after the word, with the mic still open: what was said? null when voice commands
     * are off (no Vosk model), text "" when nothing was said. [fed]: the word came from a
     * FEED_WAV test file (see [handle]). Runs on the worker thread.
     */
    fun capture(src: AudioSource, frame: ShortArray, mode: String, fed: Boolean = false): Capture? {
        if (!VoiceCommands.ready) {
            // "Heard you" before the assistant opens. A command word without Vosk can do nothing
            // (QUIET), so it stays silent instead of chiming on every false wake; so does a test file.
            if (!Prefs.isCommandWord(mode) && !fed) Earcons.listenOn(ctx)
            return null
        }
        val id = begin(mode, "voice")
        return Capture(id, heard(id, recognize(frame, src)))
    }

    /**
     * Decides and acts on what [capture] heard (null for a button trigger / no Vosk). [fed]: the
     * word came from a FEED_WAV test file, so the command-word rules apply and the assistant
     * never opens. Worker thread.
     */
    fun handle(mode: String, source: TriggerSource, cap: Capture?, fed: Boolean = false): WakeOutcome {
        val (heard, action) = parseHeard(cap?.heard)
        val text = heard?.text
        val outcome = WakeDecision.decideTrigger(mode, source, fed, text, action != null, looksLikeCommand(text, action))
        act(cap?.sid ?: 0, outcome, heard, action, "voice")
        return outcome
    }

    /** HEARD hook: [text] as if Vosk heard it right after the command word; full path, never the assistant. */
    fun runHeard(text: String, mode: String) {
        Thread({
            val id = begin(mode, "heard")
            val h = heard(id, Heard(text.trim()))
            decideHeard(id, mode, h, "heard")
        }, "heyclaude-heard").start()
    }

    /** FEED_WAV --ez wake false: Vosk hears [samples] instead of the mic after a command word. */
    fun runFeed(samples: ShortArray, name: String, mode: String) {
        Thread({
            if (!VoiceCommands.ready) {
                Evt.log("feed", "file" to name, "wake" to false, "error" to "no Vosk model")
                return@Thread
            }
            Evt.log("feed", "file" to name, "wake" to false, "ms" to samples.size * 1000L / Wav.SAMPLE_RATE)
            val id = begin(mode, "feed")
            val src = WavSource(samples, realtime = false, tail = FEED_TAIL_MS)
            val h = heard(id, recognize(ShortArray(FEED_FRAME), src))
            decideHeard(id, mode, h, "voice")
        }, "heyclaude-feed").start()
    }

    /** COMMAND hook (main thread): run [text] with the executor only, without touching the music. */
    fun runTest(text: String) {
        val action = parse(text)
        Log.i(Constants.TAG, "Test command '$text' (${VoiceCommands.parser.lang}) -> $action")
        Evt.log(
            "decision", "sid" to 0, "outcome" to (if (action != null) WakeOutcome.RUN_COMMAND.name else "NO_ACTION"),
            "action" to action?.toString(), "source" to "command",
        )
        if (action != null) {
            CommandExecutor.run(ctx, action, CommandContext(text, source = "command")) { r ->
                showResult(r, text)
                answerWith(0, r.say, r.earcon) {}
            }
        }
    }

    // ------------------------------------------------------------------
    // Steps
    // ------------------------------------------------------------------

    /** Quiets the music, clock pulse, LISTEN tone, "Ich höre zu" overlay. Returns the new session number. */
    private fun begin(mode: String, source: String): Int {
        val id: Int
        val music: Boolean
        val duck: Boolean
        val paused: Boolean
        if (Speech.feedback.isSpeaking) safely("barge-in") { Speech.feedback.stop() }
        synchronized(lock) {
            id = ++sid
            open = true
            val audio = MediaKeys.audio(ctx)
            music = audio.isMusicActive
            if (!ducked) ducked = duck(true)
            // Pause other music (Spotify) so the command is understood; resumed per the command's ResumePolicy.
            if (!ducked && !pausedByKey && music) {
                MediaKeys.send(audio, KeyEvent.KEYCODE_MEDIA_PAUSE)
                pausedByKey = true
            }
            duck = ducked
            paused = pausedByKey
        }
        safely("clock state") { clockActive() }
        safely("LISTEN earcon") { Speech.feedback.earcon(Earcon.LISTEN) }
        overlay(ClockMath.listeningOverlay(ClockEnv.lang()), OverlayKind.LISTENING)
        Evt.log("capture_start", "sid" to id, "mode" to mode, "source" to source, "music" to music, "ducked" to duck, "paused" to paused)
        return id
    }

    /** Calls into the other areas (clock, speech, media) must never stop the wake loop. */
    private inline fun safely(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(Constants.TAG, "$what failed", e)
        }
    }

    /** Texts per the clock's overlay protocol, built by [ClockMath]. */
    private fun overlay(text: String, kind: OverlayKind) = safely("overlay") { Clock.client.overlay(text, kind) }

    private fun duck(on: Boolean): Boolean = try {
        Hooks.duckForCapture(on)
    } catch (e: Exception) {
        Log.w(Constants.TAG, "duckForCapture($on) failed", e)
        false
    }

    private fun recognize(frame: ShortArray, src: AudioSource): Heard = try {
        VoskRecognizer.recognize(frame, { read(src, it) }, stopped)
    } catch (e: Throwable) {
        Log.e(Constants.TAG, "Command recognition failed", e)
        Heard("")
    }

    private fun heard(id: Int, h: Heard): Heard {
        lastHeard = h.text
        Log.i(Constants.TAG, "Command heard: '${h.text}'")
        Evt.log("heard", "sid" to id, "text" to h.text, "alts" to h.alternatives.size)
        if (h.text.isNotEmpty()) overlay(ClockMath.heardOverlay(h.text, ClockEnv.lang()), OverlayKind.HEARD)
        return h
    }

    private fun parse(text: String): Action? = if (text.isBlank()) null else try {
        VoiceCommands.parse(text)
    } catch (e: Exception) {
        Log.e(Constants.TAG, "Parsing '$text' failed", e)
        null
    }

    /** Best text first, then Vosk's alternatives; the returned Heard carries the text that parsed. */
    private fun parseHeard(h: Heard?): Pair<Heard?, Action?> {
        if (h == null || h.text.isBlank()) return h to null
        val p = try {
            VoiceCommands.parser.parseHeard(h)
        } catch (e: Exception) {
            Log.e(Constants.TAG, "Parsing '${h.text}' failed", e)
            null
        } ?: return h to null
        if (p.text != h.text) Log.i(Constants.TAG, "Command found in alternative '${p.text}' (best was '${h.text}')")
        return h.copy(text = p.text) to p.action
    }

    private fun looksLikeCommand(text: String?, action: Action?): Boolean =
        action == null && !text.isNullOrBlank() && try {
            VoiceCommands.parser.looksLikeCommand(text)
        } catch (e: Exception) {
            Log.e(Constants.TAG, "looksLikeCommand('$text') failed", e)
            true
        }

    private fun decideHeard(id: Int, mode: String, heard: Heard, ccSource: String) {
        val (h, action) = parseHeard(heard)
        val text = h?.text.orEmpty()
        val outcome = WakeDecision.decideHeard(mode, text, action != null, looksLikeCommand(text, action))
        act(id, outcome, h, action, ccSource)
    }

    /** Any thread; the answers run on the main thread. [id] 0 = no capture ran (button / no Vosk). */
    private fun act(id: Int, outcome: WakeOutcome, heard: Heard?, action: Action?, ccSource: String) {
        lastOutcome = outcome
        lastAction = action?.toString()
        Evt.log("decision", "sid" to id, "outcome" to outcome.name, "action" to action?.toString(), "source" to ccSource)
        val text = heard?.text.orEmpty()
        when (outcome) {
            WakeOutcome.RUN_COMMAND -> {
                Log.i(Constants.TAG, "Voice command '$text' -> $action")
                val cc = CommandContext(text, heard?.alternatives.orEmpty(), ccSource)
                main.post { CommandExecutor.run(ctx, action!!, cc) { answer(id, it, text) } }
            }
            WakeOutcome.NOT_UNDERSTOOD -> {
                Log.i(Constants.TAG, "'$text' sounds like a command, but none matched -> not understood")
                main.post { notUnderstood(id, text) }
            }
            WakeOutcome.FALSE_ALARM -> {
                Log.i(Constants.TAG, "No command in '$text' -> probably a false alarm, ignored")
                falseAlarms++
                main.post { finish(id, ResumePolicy.RESUME) }
            }
            WakeOutcome.QUIET -> {
                Log.i(Constants.TAG, "Word without a command -> nothing to do")
                main.post { finish(id, ResumePolicy.RESUME) }
            }
            WakeOutcome.LAUNCH -> {
                if (text.isNotEmpty()) Log.i(Constants.TAG, "Short reply '$text' -> assistant")
                main.post { launch(id) }
            }
        }
    }

    /** Main thread: overlay, then speech or earcon; the music comes back after the answer. */
    private fun answer(id: Int, r: CommandResult, heard: String) {
        showResult(r, heard)
        answerWith(id, r.say, r.earcon) { finish(id, r.resume) }
    }

    /** The answer's card ([ClockMath.resultOverlay]): what was done, with what was [heard] below. */
    private fun showResult(r: CommandResult, heard: String) {
        lastResult = r.say?.toString() ?: r.earcon?.name ?: "silent"
        safely("overlay") {
            ClockMath.resultOverlay(r.overlay, r.overlayKind, r.say, heard, ClockEnv.lang())
                ?.let { (text, kind) -> Clock.client.overlay(text, kind) }
        }
    }

    private fun notUnderstood(id: Int, text: String) {
        lastResult = Utterance.NotUnderstood.toString()
        overlay(ClockMath.notUnderstoodOverlay(text, ClockEnv.lang()), OverlayKind.ERROR)
        answerWith(id, Utterance.NotUnderstood, null) { finish(id, ResumePolicy.RESUME) }
    }

    /** Speaks [say] (or plays [earcon]); [then] runs once on the main thread when that is done. */
    private fun answerWith(id: Int, say: Utterance?, earcon: Earcon?, then: () -> Unit) {
        if (say == null) {
            if (earcon != null) {
                Evt.log("speak", "sid" to id, "earcon" to earcon.name)
                safely("earcon") { Speech.feedback.earcon(earcon) }
            }
            then()
            return
        }
        val once = AtomicBoolean(false)
        val timeout = Runnable {
            if (once.compareAndSet(false, true)) {
                Log.w(Constants.TAG, "No end of speech for $say within ${SPEECH_TIMEOUT_MS / 1000} s")
                then()
            }
        }
        Evt.log("speak", "sid" to id, "say" to say.toString())
        val t0 = android.os.SystemClock.elapsedRealtime()
        main.postDelayed(timeout, SPEECH_TIMEOUT_MS)
        try {
            Speech.feedback.speak(say) {
                Evt.log("speak_done", "sid" to id, "say" to say.toString(), "ms" to android.os.SystemClock.elapsedRealtime() - t0)
                if (once.compareAndSet(false, true)) {
                    main.removeCallbacks(timeout)
                    then()
                }
            }
        } catch (e: Exception) {
            Log.w(Constants.TAG, "speak($say) failed", e)
            main.removeCallbacks(timeout)
            if (once.compareAndSet(false, true)) then()
        }
    }

    /** Main thread: the session [id] is over; restore the music it held per [policy]. */
    private fun finish(id: Int, policy: ResumePolicy) {
        if (id == 0) return                                // nothing was captured, nothing held
        val steps = synchronized(lock) {
            if (id != sid) {
                null                                       // a newer session holds the music now
            } else {
                open = false
                ResumeRule.after(policy, pausedByKey, ducked).also {
                    pausedByKey = false
                    ducked = false
                }
            }
        }
        if (steps == null) {
            Evt.log("resume", "sid" to id, "policy" to policy.name, "skipped" to true)
            return
        }
        Evt.log("resume", "sid" to id, "policy" to policy.name, "unduck" to steps.unduck, "play" to steps.play)
        safely("clock state") { clockIdle() }
        if (steps.unduck || steps.play) main.postDelayed({ applyLater(id, steps) }, RESUME_DELAY_MS)
    }

    /** The assistant opens: the music stays paused for the conversation. */
    private fun launch(id: Int) {
        if (id == 0) return
        val steps = synchronized(lock) {
            if (id != sid) {
                null
            } else {
                open = false
                ResumeRule.forLaunch(pausedByKey, ducked).also {
                    pausedByKey = false
                    ducked = false
                }
            }
        } ?: return
        Evt.log("resume", "sid" to id, "policy" to "LAUNCH", "unduck" to steps.unduck, "pause" to steps.pause)
        apply(steps)
    }

    /** After the delay: a capture still running since then takes over what we would restore. */
    private fun applyLater(id: Int, steps: ResumeSteps) {
        val go = synchronized(lock) {
            if (id == sid || !open) {
                true
            } else {
                if (steps.play) pausedByKey = true
                if (steps.unduck) ducked = true
                false
            }
        }
        if (go) apply(steps)
    }

    private fun apply(steps: ResumeSteps) {
        if (steps.pause) MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
        if (steps.unduck) duck(false)
        if (steps.play) MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
    }
}
