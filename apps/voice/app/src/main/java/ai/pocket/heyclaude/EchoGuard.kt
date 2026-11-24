package ai.pocket.heyclaude

import ai.pocket.heyclaude.launch.VoiceModeA11yService
import ai.pocket.heyclaude.launch.VoiceModeA11yService.Companion.MicResult
import android.content.Context
import android.media.AudioManager
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * Runs while an assistant voice session (Claude or ChatGPT) is in front (WakeWordService
 * state PAUSED). Labels and phrases come from the active [Assistant] profile.
 *
 * 1. Duplex. With the echo canceller enabled by `./install.sh voice` (AEC in the Spot's
 *    audio_effects.xml), the assistant does not hear its own voice: full duplex, you can talk
 *    over it ([Prefs.fullDuplex]). Without it, the assistant hears itself and interrupts itself,
 *    so EchoGuard works half duplex: it watches the speaker output (Visualizer on the output
 *    mix) and presses the app's mic-mute button while the assistant talks. "Hey Claude"
 *    interrupts it then ([onWakeWord]).
 * 2. Parking. When nobody talks to the assistant for [Prefs.idleSec] seconds, or it says it was
 *    not addressed ("Klingt, als würdest du mit jemandem reden"), EchoGuard mutes its mic (low tone):
 *    the room is no longer heard. "Hey Claude" or tapping the app's mic button continues in the
 *    same chat; after [Prefs.parkSec] seconds parked the session ends.
 * 3. Ending: stop phrases in the transcript ("Danke Claude", "Stopp.", "ich bin still", …, see
 *    [Assistant.isStopPhrase]), the stop-word model ([endFromStopWord]), a session that never
 *    got an answer, the session cap, or the service's safety net ([endFromTimeout]). Then the
 *    end button is pressed (falling tone) and the Spot goes home, which makes WakeWordService
 *    listen for the wake word again.
 */
object EchoGuard {
    private const val POLL_MS = 50L
    private const val UI_CHECK_EVERY = 10              // ~500 ms
    private const val VOICE_GONE_CHECKS = 3            // ~1.5 s without voice-mode screen
    private const val RETRY_MS = 300L

    /** Keep the mic closed this long after the output went quiet (pauses between sentences). */
    private const val TAIL_MS = 700L

    /** Output RMS (millibel) above which we treat the assistant as speaking. Silence is -9600. */
    private const val RMS_THRESHOLD_MB = -5500

    /** Mic activity this soon after the assistant's voice is probably its echo, not the user. */
    private const val ECHO_TAIL_MS = 600L

    /** New transcript text this long after the assistant spoke = the user said something. */
    private const val REPLY_LAG_MS = 1_500L

    /** The user spoke last and the assistant has not answered yet (thinking) -> allow longer. */
    private const val WAIT_FOR_ASSISTANT_MS = 30_000L

    /** Someone keeps talking (long question): park at the latest after this. */
    private const val TALKING_MAX_MS = 20_000L

    /** After "Hey Claude" in half duplex, keep the mic open although the assistant still talks. */
    private const val BARGE_IN_MS = 2_500L

    /** A parked session that the assistant answers this long after parking is a late answer. */
    private const val LATE_ANSWER_MS = 1_000L

    /** Hard cap for one session. */
    const val SESSION_MAX_MS = 30 * 60_000L

    private enum class ParkReason { IDLE, NOT_ADDRESSED }

    private val MicResult.ok: Boolean get() = this == MicResult.DONE || this == MicResult.ALREADY

    private val handler = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var audio: AudioManager? = null
    private var visualizer: Visualizer? = null
    private val peakRms = Visualizer.MeasurementPeakRms()
    private var mic: MicMeter? = null

    private var running = false
    private var assistant = Assistant.DEFAULT   // profile of the running session
    private var fullDuplex = false              // Prefs.fullDuplex: never mute while the assistant speaks
    private var ticks = 0
    private var lastLoud = 0L          // the assistant's voice on the speaker
    private var lastTranscript = 0L    // new text appeared in the assistant's window
    private var lastWakeAt = 0L        // "Hey Claude" during the session
    private var mutedByUs = false      // half duplex: muted because the assistant talks
    private var bargeInUntil = 0L
    private var lastMuteTry = 0L
    private var parked = false
    private var parkedAt = 0L
    private var parkReason = ParkReason.IDLE
    private var lastParkTry = 0L
    private var voiceSeen = false
    private var voiceSince = 0L
    private var voiceGone = 0
    private var baseline: Set<String> = emptySet()
    private var lastRmsLog = 0L
    private var endRequested = false

    private val poll = object : Runnable {
        override fun run() {
            if (!running) return
            tick()
            handler.postDelayed(this, POLL_MS)
        }
    }

    fun start(ctx: Context) {
        val appCtx = ctx.applicationContext
        handler.post {
            if (running || !Prefs.echoGuard(appCtx)) return@post
            app = appCtx
            assistant = Prefs.assistant(appCtx)
            fullDuplex = Prefs.fullDuplex(appCtx)
            audio = appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            visualizer = openVisualizer()
            mic = MicMeter().also { it.start() }
            running = true
            ticks = 0
            lastLoud = 0L
            lastTranscript = 0L
            lastWakeAt = 0L
            mutedByUs = false
            bargeInUntil = 0L
            parked = false
            voiceSeen = false
            voiceGone = 0
            endRequested = false
            baseline = emptySet()
            handler.post(poll)
            Log.i(
                Constants.TAG,
                "EchoGuard on (${assistant.id}, visualizer=${visualizer != null}, " +
                    "duplex=${if (fullDuplex) "full" else "half"}, idle=${Prefs.idleSec(appCtx)}s, park=${Prefs.parkSec(appCtx)}s)",
            )
        }
    }

    fun stop() {
        handler.post {
            if (!running) return@post
            running = false
            handler.removeCallbacks(poll)
            if (mutedByUs) VoiceModeA11yService.setAssistantMic(false)
            mutedByUs = false
            parked = false
            mic?.stop()
            mic = null
            visualizer?.let {
                try {
                    it.enabled = false
                    it.release()
                } catch (_: Exception) {
                }
            }
            visualizer = null
            Log.i(Constants.TAG, "EchoGuard off")
        }
    }

    /** The stop word ("Danke Claude") was heard on our own mic during the conversation. Main thread. */
    fun endFromStopWord(reason: String = "stop word") {
        if (running) endConversation(reason) else endWithoutGuard(reason)
    }

    /**
     * The wake word was heard during the conversation: "listen to me". Continues a parked
     * session, and in half duplex interrupts the assistant (mic open although it still talks;
     * hearing you, it stops). In full duplex the assistant already hears you. Main thread.
     */
    fun onWakeWord() {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        lastWakeAt = now
        // Our own "listening" tone must not count as the assistant talking (half duplex would mute).
        bargeInUntil = now + 800
        val ctx = app
        when {
            parked -> {
                if (VoiceModeA11yService.setAssistantMic(false).ok) {
                    parked = false
                    Log.i(Constants.TAG, "EchoGuard: wake word -> continue (unparked)")
                    ctx?.let { Earcons.listenOn(it) }
                }
            }
            !fullDuplex && mutedByUs -> {
                bargeInUntil = now + BARGE_IN_MS
                if (VoiceModeA11yService.setAssistantMic(false).ok) mutedByUs = false
                Log.i(Constants.TAG, "EchoGuard: wake word -> barge-in, mic open")
                ctx?.let { Earcons.listenOn(it) }
            }
            else -> {
                Log.i(Constants.TAG, "EchoGuard: wake word during conversation (mic already open)")
                ctx?.let { Earcons.listenOn(it) }
            }
        }
    }

    /** Safety net of WakeWordService: no RESUME for a long time. End the session for real. */
    fun endFromTimeout() {
        if (running) endConversation("timeout") else endWithoutGuard("timeout")
    }

    /** Debug/test hook (broadcast MIC_MUTE): press the assistant's mic button directly. */
    fun forceMute(on: Boolean) {
        handler.post {
            val r = VoiceModeA11yService.setAssistantMic(on)
            Log.i(Constants.TAG, "EchoGuard: forced mic ${if (on) "mute" else "unmute"} -> $r")
        }
    }

    private fun openVisualizer(): Visualizer? = try {
        Visualizer(0).apply {
            enabled = false
            measurementMode = Visualizer.MEASUREMENT_MODE_PEAK_RMS
            enabled = true
        }
    } catch (e: Throwable) {
        Log.w(Constants.TAG, "EchoGuard: no Visualizer on the output mix, falling back to isMusicActive", e)
        null
    }

    private fun outputLoud(now: Long): Boolean {
        val v = visualizer
        if (v != null) {
            try {
                v.getMeasurementPeakRms(peakRms)
                if (WakeWordService.levelLog && now - lastRmsLog > 500) {
                    lastRmsLog = now
                    Log.d(Constants.TAG, "EchoGuard: out rms=${peakRms.mRms} peak=${peakRms.mPeak} mB")
                }
                return peakRms.mRms > RMS_THRESHOLD_MB
            } catch (e: Exception) {
                Log.w(Constants.TAG, "EchoGuard: Visualizer read failed", e)
            }
        }
        return audio?.isMusicActive == true
    }

    private fun tick() {
        val now = SystemClock.uptimeMillis()
        if (outputLoud(now)) lastLoud = now
        val assistantSpeaking = lastLoud != 0L && now - lastLoud < TAIL_MS

        // A parked session that the assistant answers after all (late answer to the last question):
        // take it back; the mic opens once it has finished (same path as half duplex).
        if (parked && parkReason == ParkReason.IDLE && assistantSpeaking && lastLoud - parkedAt > LATE_ANSWER_MS) {
            parked = false
            mutedByUs = true
            Log.i(Constants.TAG, "EchoGuard: late answer -> unparked")
        }

        if (!fullDuplex && !parked && assistantSpeaking && !mutedByUs && now > bargeInUntil &&
            now - lastMuteTry > RETRY_MS
        ) {
            lastMuteTry = now
            if (VoiceModeA11yService.setAssistantMic(true) == MicResult.DONE) {
                mutedByUs = true
                Log.i(Constants.TAG, "EchoGuard: ${assistant.displayName} speaks -> mic muted")
            }
            // ALREADY: the user muted by hand, leave it. Others: retry while the assistant speaks.
        } else if (!parked && !assistantSpeaking && mutedByUs) {
            when (VoiceModeA11yService.setAssistantMic(false)) {
                MicResult.DONE, MicResult.ALREADY -> {
                    mutedByUs = false
                    Log.i(Constants.TAG, "EchoGuard: ${assistant.displayName} done -> mic open")
                }
                else -> {}
            }
        }

        if (voiceSeen && !endRequested && now - voiceSince > SESSION_MAX_MS) {
            endConversation("${SESSION_MAX_MS / 60_000} min cap")
            return
        }

        if (++ticks % UI_CHECK_EVERY == 0) checkVoiceUi(now, assistantSpeaking)
    }

    private fun checkVoiceUi(now: Long, assistantSpeaking: Boolean) {
        when (VoiceModeA11yService.voiceUiVisible()) {
            true -> {
                val texts = VoiceModeA11yService.assistantTexts().orEmpty()
                if (!voiceSeen) {
                    // Session (re)started: earlier transcript lines must not count.
                    voiceSeen = true
                    voiceSince = now
                    baseline = texts.toSet()
                    lastTranscript = 0L
                    endRequested = false
                }
                voiceGone = 0
                val fresh = texts.filter { it !in baseline }
                if (fresh.isNotEmpty()) {
                    lastTranscript = now
                    baseline = baseline + fresh
                    fresh.firstOrNull { assistant.isStopPhrase(it) }?.let {
                        endConversation("stop phrase")
                        return
                    }
                    if (!parked && fresh.any { assistant.isNotAddressed(it) }) {
                        park(now, ParkReason.NOT_ADDRESSED)
                        return
                    }
                }
                if (endRequested) return
                if (parked) checkParked(now) else if (!assistantSpeaking) checkIdle(now)
            }
            false -> if (voiceSeen && ++voiceGone >= VOICE_GONE_CHECKS) {
                voiceSeen = false
                voiceGone = 0
                parked = false
                Log.i(Constants.TAG, "EchoGuard: voice mode ended -> home")
                VoiceModeA11yService.forgetEndAction()
                VoiceModeA11yService.goHome()
            }
            null -> {}   // assistant not in front
        }
    }

    /**
     * Nobody talks to the assistant -> park (or end, if it never answered: probably a false wake).
     * Room sound alone does not keep a session open: mic activity counts only shortly after it
     * happened, not as a timer reset, and not right after the assistant's own voice (echo).
     */
    private fun checkIdle(now: Long) {
        val m = mic
        val assistantDeaf = !mutedByUs && VoiceModeA11yService.assistantMicMuted() == true
        val raw = if (m != null && !m.silenced && !assistantDeaf) m.lastVoiceAt else 0L
        val userVoice = if (raw > lastLoud + ECHO_TAIL_MS) raw else 0L
        val talkingNow = userVoice != 0L && now - userVoice < 1_500L
        val waitingForAssistant = lastTranscript > lastLoud + REPLY_LAG_MS && lastTranscript > voiceSince
        val since = maxOf(voiceSince, lastLoud, lastTranscript, lastWakeAt)
        val idleMs = Prefs.idleSec(app ?: return) * 1000L
        val limit = when {
            waitingForAssistant -> WAIT_FOR_ASSISTANT_MS
            talkingNow -> TALKING_MAX_MS
            else -> idleMs
        }
        if (now - since <= limit) return
        if (lastLoud == 0L) endConversation("no answer in ${limit / 1000} s") else park(now, ParkReason.IDLE)
    }

    private fun checkParked(now: Long) {
        // The user tapped the app's mic button: go on.
        if (VoiceModeA11yService.assistantMicMuted() == false) {
            parked = false
            lastWakeAt = now
            Log.i(Constants.TAG, "EchoGuard: mic unmuted by hand -> unparked")
            return
        }
        val parkMs = Prefs.parkSec(app ?: return) * 1000L
        if (now - parkedAt > parkMs) endConversation("parked ${parkMs / 1000} s")
    }

    private fun park(now: Long, reason: ParkReason) {
        val ctx = app ?: return
        if (Prefs.parkSec(ctx) == 0) {
            endConversation(if (reason == ParkReason.IDLE) "${Prefs.idleSec(ctx)} s idle" else "not addressed")
            return
        }
        if (now - lastParkTry < RETRY_MS) return
        lastParkTry = now
        when (VoiceModeA11yService.setAssistantMic(true)) {
            MicResult.DONE, MicResult.ALREADY -> {
                parked = true
                parkedAt = now
                parkReason = reason
                mutedByUs = false
                Log.i(Constants.TAG, "EchoGuard: parked (${reason.name.lowercase()}) -> mic muted")
                Earcons.listenOff(ctx)
            }
            else -> Log.w(Constants.TAG, "EchoGuard: park failed (mic button not found)")
        }
    }

    private fun endConversation(reason: String) {
        endRequested = true
        Log.i(Constants.TAG, "EchoGuard: end conversation ($reason) -> end button")
        if (mutedByUs) VoiceModeA11yService.setAssistantMic(false)
        mutedByUs = false
        parked = false
        app?.let { Earcons.end(it) }
        if (!VoiceModeA11yService.endVoiceMode()) VoiceModeA11yService.goHome()
    }

    /** EchoGuard is off (Prefs.echoGuard false): still end the assistant's voice mode. */
    private fun endWithoutGuard(reason: String) {
        Log.i(Constants.TAG, "End conversation without EchoGuard ($reason)")
        if (!VoiceModeA11yService.endVoiceMode()) VoiceModeA11yService.goHome()
    }
}
