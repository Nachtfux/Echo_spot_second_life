package ai.pocket.heyclaude

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.launch.AssistantLauncher
import ai.pocket.heyclaude.speech.Speech
import ai.pocket.heyclaude.wake.OpenWakeWordDetector
import ai.pocket.heyclaude.wake.SilenceGate
import ai.pocket.heyclaude.wake.WakeWordDetector
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Foreground service that listens for the wake word.
 *
 * Loop (background thread): open AudioRecord -> feed frames of
 * detector.frameSamples -> on Prefs.triggerFrames consecutive frames above the threshold:
 * release the mic, reset the detector, launch the assistant app (Claude or ChatGPT,
 * [Prefs.assistant]) -> wait for [Constants.ACTION_RESUME] (or the resume timeout) -> listen again.
 *
 * [Prefs.wakeMode] picks the word outside conversations: the assistant's wake word (above), a
 * command word ("Alexa", "Hey Jarvis") that only runs voice commands while the assistant starts via
 * the middle button ([CenterButton]), or none (mic closed). [WakeDecision] decides after a trigger.
 *
 * After the word, [CommandSession] hears and runs a voice command. [DebugReceiver] takes the adb
 * hooks (SET_ASSISTANT / SET_LANG switch the assistant, reloading the wake and stop models, and the
 * command language, reloading the Vosk model, without a reinstall; HEARD / FEED_WAV / DUMP_STATE
 * for the test harness, where FEED_WAV --ez wake true replaces the mic with a file, see
 * [feedWake]); [PeerReceiver] takes RESUME, QUERY_STATE and CLOCK_EVENT from this app and the
 * Spot Clock. While Spot Voice speaks, the wake threshold is raised ([WakeDecision.wakeThreshold]).
 */
class WakeWordService : Service() {

    enum class State { STOPPED, STARTING, LISTENING, PAUSED, ERROR }

    companion object {
        const val ACTION_STOP = "ai.pocket.heyclaude.STOP"
        const val ACTION_TRIGGER_NOW = "ai.pocket.heyclaude.TRIGGER_NOW"

        /** Debug: log the mic level about twice a second (toggle via LEVEL_LOG). */
        @Volatile var levelLog = false

        private const val CHANNEL_ID = "listening"
        private const val NOTIFICATION_ID = 1
        private const val SAMPLE_RATE = 16_000
        /** Ignore triggers for the first frames after (re)start: ~1 s @ 80 ms. */
        private const val WARMUP_FRAMES = 12
        /** All-zero audio for this long => the OS is probably silencing us. */
        private const val SILENCE_WARN_MS = 5_000L
        private const val MAX_BACKOFF_MS = 30_000L

        // ---- State for MainActivity (polled from the UI thread) ----
        @Volatile var running = false
            private set
        @Volatile var state = State.STOPPED
            private set
        @Volatile var modelName: String? = null
            private set
        @Volatile var lastScore = 0f
            private set
        @Volatile var peakScore = 0f
            private set
        @Volatile var micLevel = 0f
            private set
        @Volatile var micSilenced = false
            private set
        @Volatile var lastError: String? = null
            private set
        @Volatile var triggerCount = 0
            private set
        @Volatile var lastTriggerAt = 0L
            private set

        fun start(ctx: Context) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, WakeWordService::class.java))
            } catch (e: Exception) {
                Log.e(Constants.TAG, "Could not start WakeWordService", e)
                lastError = ctx.getString(R.string.err_start_failed, e.message)
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, WakeWordService::class.java))
        }

        /** The running service, for [applySetting]. */
        @Volatile private var instance: WakeWordService? = null

        /**
         * The app's own SET_ASSISTANT / SET_LANG (it cannot send the DUMP-protected broadcasts): the
         * running service handles [intent] like the broadcast, else it is only saved.
         */
        fun applySetting(ctx: Context, intent: Intent) {
            val svc = instance
            if (svc != null) {
                svc.mainHandler.post { svc.debugReceiver.handle(svc, intent) }
            } else {
                DebugReceiver.saveSetting(ctx, intent)
            }
        }

        /** FEED_WAV --ez wake true: the wake loop must pick the file up within this time. */
        private const val FEED_PICKUP_MS = 3_000L
        /** A word detected up to this many frames (80 ms each) after a fed file ended still came from it. */
        private const val FEED_TRIGGER_TAIL_FRAMES = 25

        /** The word that listens: "Alexa", "Hey Jarvis", "Hey Claude"; "" with wake mode "off". */
        fun wakeWord(ctx: Context, mode: String = Prefs.wakeMode(ctx)): String =
            if (mode == Prefs.WAKE_OFF) "" else wakeWordName(ctx, mode)

        /** The word of [mode] for the UI: "Alexa", "Hey Jarvis", "Hey Claude", "Off". */
        fun wakeWordName(ctx: Context, mode: String = Prefs.wakeMode(ctx)): String = when (mode) {
            Prefs.WAKE_ALEXA -> ctx.getString(R.string.wake_alexa)
            Prefs.WAKE_JARVIS -> ctx.getString(R.string.wake_jarvis)
            Prefs.WAKE_OFF -> ctx.getString(R.string.wake_off)
            else -> ctx.getString(R.string.wake_assistant, Prefs.assistant(ctx).displayName)
        }

        /** "Voice commands: Alexa · Claude: middle button" etc., for the notification and the app. */
        fun wakeStatus(ctx: Context): String {
            val mode = Prefs.wakeMode(ctx)
            val name = Prefs.assistant(ctx).displayName
            return when {
                Prefs.isCommandWord(mode) -> ctx.getString(R.string.status_wake_cmd, wakeWordName(ctx, mode), name)
                mode == Prefs.WAKE_OFF -> ctx.getString(R.string.status_wake_off, name)
                else -> ctx.getString(R.string.status_wake_assistant, name)
            }
        }

        /** Same path as a detected wake word (releases the mic first). */
        fun triggerNow(ctx: Context) {
            val i = Intent(ctx, WakeWordService::class.java).setAction(ACTION_TRIGGER_NOW)
            try {
                ContextCompat.startForegroundService(ctx, i)
            } catch (e: Exception) {
                Log.e(Constants.TAG, "triggerNow failed", e)
            }
        }
    }

    private val lock = java.lang.Object()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var stopRequested = false
    @Volatile private var paused = false
    @Volatile private var resumeRequested = false
    @Volatile private var manualTrigger = false
    /** Set by SET_ASSISTANT: the worker reloads the wake + stop models of the active assistant. */
    @Volatile private var reloadRequested = false
    /** What [CommandSession.capture] heard after the word (null = no Vosk model / button). */
    @Volatile private var pendingCommand: Capture? = null
    /** FEED_WAV --ez wake true: replaces the mic in [listen] until the file ends. */
    @Volatile private var pendingFeed: WavSource? = null
    /** Last time the wake loop saw Spot Voice speaking (elapsedRealtime), for the threshold boost. */
    private var lastSpeakingAt = 0L
    /** What caused the last TRIGGERED: the word (then [pendingCommand] holds what followed) or the button. */
    @Volatile private var lastTriggerSource = TriggerSource.WAKE_WORD
    /** The last word trigger was found in a FEED_WAV file: command-word rules, never the assistant (SPEC §5a). */
    @Volatile private var lastTriggerFed = false
    /** Command-word model that could not be attached: that mode keeps the mic closed like "off". */
    @Volatile private var missingCommandModel: String? = null
    /** Wake mode the worker last listened with ([modelName] and the notification follow it). */
    private var activeMode: String? = null
    /** Name of the assistant wake word model the detector loaded (also used during conversations). */
    private var mainModelName: String? = null
    private var worker: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var receiversRegistered = false
    internal val session = CommandSession(
        this,
        read = { src, buf -> readFully(src, buf) },
        stopped = { stopRequested },
        clockActive = { sendClockState(State.PAUSED) },   // the clock pulses while a command runs
        clockIdle = { sendClockState() },
    )
    internal val debugReceiver = DebugReceiver(this)
    private val peerReceiver = PeerReceiver(this)

    /** Assistant switched: the worker reloads the wake and stop models (see [workerLoop]). */
    internal fun reloadModels() {
        Log.i(Constants.TAG, "Reloading wake/stop models for ${Prefs.assistant(this).id}")
        reloadRequested = true
        synchronized(lock) { lock.notifyAll() }
        sendClockState()
    }

    /**
     * Tells the Spot clock whether we listen (orange centre) or a command / the assistant runs
     * (pulse). Extra "wake" = the word that listens ("Alexa", "Hey Jarvis", "Hey Claude"; "" when
     * off), for the clock's hint while a timer or alarm rings.
     */
    internal fun sendClockState(s: State = state) {
        val value = when (s) {
            State.LISTENING -> "listening"
            State.PAUSED -> "active"
            else -> "off"
        }
        try {
            sendBroadcast(
                Intent(Constants.ACTION_STATE)
                    .setPackage(Constants.CLOCK_PACKAGE)
                    .putExtra("state", value)
                    .putExtra("assistant", Prefs.assistant(this).displayName)
                    .putExtra("wake", wakeWord(this)),
            )
        } catch (e: Exception) {
            Log.w(Constants.TAG, "clock state broadcast failed", e)
        }
    }

    /**
     * FEED_WAV --ez wake true: [src] replaces the mic in the wake loop until it ends. Dropped
     * (EVT feed error) if the loop does not pick it up within [FEED_PICKUP_MS] (mic closed,
     * assistant session running).
     */
    internal fun feedWake(src: WavSource, name: String) {
        pendingFeedName = name
        pendingFeed = src
        mainHandler.postDelayed({
            if (pendingFeed === src) {
                pendingFeed = null
                Evt.log("feed", "file" to name, "wake" to true, "error" to "wake loop not listening (state $state)")
            }
        }, FEED_PICKUP_MS)
    }

    @Volatile private var pendingFeedName = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        goForeground(getString(R.string.notif_starting))
        Speech.init(this)
        Clock.init(this)
        CommandExecutor.init(this)
        ai.pocket.heyclaude.media.MediaActions.preload(this)   // artist list in the background
        // Exported, but only senders holding the permission get through: adb shell (DUMP) for the
        // debug hooks, this app and the Spot Clock (SPOT, signature) for the peer broadcasts.
        ContextCompat.registerReceiver(
            this, debugReceiver, DebugReceiver.filter(), Constants.PERMISSION_DUMP, null, ContextCompat.RECEIVER_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this, peerReceiver, PeerReceiver.filter(), Constants.PERMISSION_SPOT, null, ContextCompat.RECEIVER_EXPORTED,
        )
        receiversRegistered = true
        instance = this
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HeyClaude:listen").apply {
            setReferenceCounted(false)
            acquire()
        }
        running = true
        lastError = null
        setState(State.STARTING)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every startForegroundService() must be answered with startForeground().
        goForeground(notificationText())
        when (intent?.action) {
            ACTION_STOP -> {
                Prefs.setServiceEnabled(this, false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TRIGGER_NOW -> {
                if (paused) launchAssistant() else manualTrigger = true
            }
        }
        ensureWorker()
        return START_STICKY
    }

    override fun onDestroy() {
        instance = null
        stopRequested = true
        synchronized(lock) { lock.notifyAll() }
        worker?.let {
            it.interrupt()
            try {
                it.join(1500)
            } catch (_: InterruptedException) {
            }
        }
        worker = null
        if (receiversRegistered) {
            for (r in listOf(debugReceiver, peerReceiver)) {
                try {
                    unregisterReceiver(r)
                } catch (_: Exception) {
                }
            }
            receiversRegistered = false
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        mainHandler.removeCallbacksAndMessages(null)
        running = false
        lastScore = 0f
        micLevel = 0f
        state = State.STOPPED
        EchoGuard.stop()
        // The grammar helper process (:grammar) releases its Vosk model and ends.
        ai.pocket.heyclaude.command.GrammarClient.unbind()
        sendClockState(State.STOPPED)
        Log.i(Constants.TAG, "WakeWordService destroyed")
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Worker
    // ------------------------------------------------------------------

    private fun ensureWorker() {
        if (worker?.isAlive == true) return
        stopRequested = false
        worker = Thread({ workerLoop() }, "HeyClaude-listen").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun workerLoop() {
        var detector: WakeWordDetector? = null
        var backoffMs = 1_000L
        try {
            while (!stopRequested) {
                if (reloadRequested) {
                    // SET_ASSISTANT: drop the models; they are loaded again for the new assistant below.
                    reloadRequested = false
                    try {
                        detector?.close()
                    } catch (e: Throwable) {
                        Log.w(Constants.TAG, "Detector close failed", e)
                    }
                    detector = null
                    stopModelMissingLogged = false
                }
                if (detector == null) {
                    detector = try {
                        val assistant = Prefs.assistant(this)
                        OpenWakeWordDetector(this, assistant.wakeModelFile).also {
                            mainModelName = it.modelName
                            modelName = it.modelName
                            activeMode = null       // new detector: attach the command word again
                            missingCommandModel = null
                            Log.i(Constants.TAG, "Detector ready for ${assistant.id}, model=${it.modelName}")
                            VoiceCommands.preload(this)
                        }
                    } catch (e: Throwable) {
                        Log.e(Constants.TAG, "Detector init failed", e)
                        fail(getString(R.string.err_model, e.message))
                        sleepInterruptibly(backoffMs)
                        backoffMs = min(backoffMs * 2, MAX_BACKOFF_MS)
                        continue
                    }
                }

                if (paused) {
                    if (Prefs.stopByWakeWord(this)) listenForStop(detector) else waitForResume()
                    continue
                }

                // Wake mode: listen() and waitForTrigger() return when it changes. "off", or a command
                // word whose model is missing, keeps the mic closed until the middle button.
                val mode = Prefs.wakeMode(this)
                if (mode != activeMode) {
                    activeMode = mode
                    modelName = Prefs.commandWordModel(mode)?.let {
                        val missing = it == missingCommandModel
                        "${it.removeSuffix(".onnx")} (${if (missing) "missing" else "commands"})"
                    } ?: mainModelName
                    Log.i(Constants.TAG, "Wake mode $mode (word: $modelName)")
                    refreshNotification()
                }
                val micClosed = mode == Prefs.WAKE_OFF ||
                    (missingCommandModel != null && missingCommandModel == Prefs.commandWordModel(mode))

                when (if (micClosed) waitForTrigger(mode) else listen(detector, mode)) {
                    ListenResult.TRIGGERED -> {
                        backoffMs = 1_000L
                        detector.reset()
                        val cap = pendingCommand
                        pendingCommand = null
                        // Other outcomes answer asynchronously; the session stops the clock pulse
                        // that capture() started once the answer is done.
                        val fed = lastTriggerFed
                        lastTriggerFed = false
                        if (session.handle(mode, lastTriggerSource, cap, fed) == WakeOutcome.LAUNCH) launchAssistant()
                    }
                    ListenResult.MIC_ERROR -> {
                        Log.w(Constants.TAG, "Mic error, retry in ${backoffMs} ms")
                        sleepInterruptibly(backoffMs)
                        backoffMs = min(backoffMs * 2, MAX_BACKOFF_MS)
                    }
                    ListenResult.HEALTHY_EXIT -> backoffMs = 1_000L
                    ListenResult.STOPPED -> Unit
                }
            }
        } finally {
            try {
                detector?.close()
            } catch (e: Throwable) {
                Log.w(Constants.TAG, "Detector close failed", e)
            }
        }
    }

    private enum class ListenResult { TRIGGERED, MIC_ERROR, HEALTHY_EXIT, STOPPED }

    @SuppressLint("MissingPermission")
    private fun openRecorder(): AudioRecord? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            fail(getString(R.string.err_mic_permission))
            return null
        }
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            fail(getString(R.string.err_mic_open))   // AudioRecord.getMinBufferSize failed
            return null
        }
        val bufBytes = maxOf(minBuf, SAMPLE_RATE * 4) // >= 2 s of audio (room for the SilenceGate pre-roll burst)
        for (source in intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) {
            try {
                val rec = AudioRecord(
                    source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, bufBytes,
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    rec.startRecording()
                    if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        Log.i(Constants.TAG, "AudioRecord started (source=$source, buf=$bufBytes)")
                        return rec
                    }
                    Log.w(Constants.TAG, "startRecording failed for source $source")
                    rec.stop()
                }
                rec.release()
            } catch (e: Exception) {
                Log.w(Constants.TAG, "AudioRecord source $source failed", e)
            }
        }
        fail(getString(R.string.err_mic_open))
        return null
    }

    /**
     * Wake mode "off" (or a command word whose model is missing): the mic stays closed; wait for
     * the middle button / TRIGGER_NOW. Returns HEALTHY_EXIT when the wake mode is no longer [mode].
     */
    private fun waitForTrigger(mode: String): ListenResult {
        lastError = null
        setState(State.LISTENING)
        Log.i(Constants.TAG, "Wake word off: mic closed, waiting for the button")
        while (!stopRequested && !paused && !reloadRequested) {
            if (manualTrigger) {
                manualTrigger = false
                lastTriggerSource = TriggerSource.BUTTON
                Log.i(Constants.TAG, "Manual trigger")
                return ListenResult.TRIGGERED
            }
            if (Prefs.wakeMode(this) != mode) return ListenResult.HEALTHY_EXIT
            sleepInterruptibly(100)
        }
        return if (stopRequested) ListenResult.STOPPED else ListenResult.HEALTHY_EXIT
    }

    /**
     * Listens for the word of [mode] or the button. A command word ("Alexa") is an extra model on
     * the shared features, so [detector] still processes every frame (the assistant's wake word
     * model stays loaded for conversations). Returns HEALTHY_EXIT when the wake mode changes.
     */
    private fun listen(detector: WakeWordDetector, mode: String): ListenResult {
        val owd = detector as? OpenWakeWordDetector
        val cmdModel = Prefs.commandWordModel(mode)
        if (cmdModel != null && owd?.attachExtra(this, cmdModel) != true) {
            // No error state: the middle button still works. The worker now waits like "off".
            Log.e(Constants.TAG, "Command word model $cmdModel not found -> wake word off, use the middle button")
            missingCommandModel = cmdModel
            modelName = "${cmdModel.removeSuffix(".onnx")} (missing)"
            return ListenResult.HEALTHY_EXIT
        }
        val word = if (cmdModel != null) mode else mainModelName
        val mic = MicSource(openRecorder() ?: return ListenResult.MIC_ERROR)
        // FEED_WAV --ez wake true swaps a test file in for the mic (see [feedWake]).
        val src = FeedableSource(mic) { Evt.log("feed", "file" to pendingFeedName, "wake" to true, "state" to "end") }
        val frame = ShortArray(detector.frameSamples)
        var consecutive = 0
        var frames = 0
        /** Last frame read (partly) from a FEED_WAV file; a word found up to [FEED_TRIGGER_TAIL_FRAMES] later counts as fed. */
        var lastFedFrame = -FEED_TRIGGER_TAIL_FRAMES - 1
        var silentSinceMs = -1L
        var logPeak = 0f
        val startedAt = SystemClock.elapsedRealtime()
        detector.reset()
        lastError = null
        micSilenced = false
        peakScore = 0f
        setState(State.LISTENING)
        val gate = SilenceGate(frame.size).also { this.gate = it }
        try {
            while (!stopRequested && !paused && !reloadRequested) {
                pendingFeed?.let { f ->
                    pendingFeed = null
                    src.feed = f
                    Evt.log("feed", "file" to pendingFeedName, "wake" to true, "state" to "start", "ms" to f.durationMs)
                }
                val feeding = src.feed != null
                if (!readFully(src, frame)) {
                    fail(getString(R.string.err_mic_read))
                    // A long healthy run before the error: retry quickly.
                    return if (SystemClock.elapsedRealtime() - startedAt > 10_000) {
                        ListenResult.HEALTHY_EXIT
                    } else {
                        ListenResult.MIC_ERROR
                    }
                }
                frames++
                if (feeding) lastFedFrame = frames
                if (frames % 25 == 0 && Prefs.wakeMode(this) != mode) return ListenResult.HEALTHY_EXIT

                // Level + "silenced by OS" detection.
                var peak = 0
                var sumSq = 0.0
                for (s in frame) {
                    val a = abs(s.toInt())
                    if (a > peak) peak = a
                    sumSq += (s * s).toDouble()
                }
                micLevel = (sqrt(sumSq / frame.size) / 32768.0).toFloat()
                val now = SystemClock.elapsedRealtime()
                if (peak == 0) {
                    if (silentSinceMs < 0) silentSinceMs = now
                    if (!micSilenced && now - silentSinceMs > SILENCE_WARN_MS) {
                        micSilenced = true
                        Log.w(Constants.TAG, "Mic delivers only zeros — capture probably silenced by the OS")
                    }
                } else {
                    silentSinceMs = -1L
                    micSilenced = false
                }

                // Quiet room: skip the neural networks (see SilenceGate).
                val gated = gate.push(frame, micLevel, Prefs.silenceGate(this))
                if (gated.wokeUp) detector.reset()
                var score = 0f
                try {
                    for (f in gated.frames) {
                        val main = detector.process(f)      // also updates the shared features
                        score = if (cmdModel != null) owd!!.extraScore(cmdModel) else main
                    }
                } catch (e: Throwable) {
                    Log.e(Constants.TAG, "Detector process failed", e)
                    fail(getString(R.string.err_detect, e.message))
                    detector.reset()
                    return ListenResult.MIC_ERROR
                }
                if (frames % 3750 == 0) logGate("wake")   // every ~5 min
                lastScore = score
                if (score > peakScore) peakScore = score
                if (score > logPeak) logPeak = score
                if (levelLog && frames % 25 == 0) {
                    Log.d(Constants.TAG, "level=%.4f peak=%d score=%.2f".format(micLevel, peak, logPeak))
                    logPeak = 0f
                }

                if (manualTrigger) {
                    manualTrigger = false
                    lastTriggerSource = TriggerSource.BUTTON
                    Log.i(Constants.TAG, "Manual trigger")
                    return ListenResult.TRIGGERED
                }

                // Command word: its own threshold / frames; Prefs.threshold stays the assistant wake word's.
                // While we speak ourselves (and shortly after) the threshold is higher.
                val speaking = Speech.feedback.isSpeaking
                if (speaking) lastSpeakingAt = now
                val base = if (cmdModel != null) Prefs.commandWordThreshold(this) else Prefs.threshold(this)
                val threshold = WakeDecision.wakeThreshold(base, WakeDecision.speakingRecently(speaking, now, lastSpeakingAt))
                val needFrames = if (cmdModel != null) Prefs.commandWordFrames(this) else Prefs.triggerFrames(this)
                consecutive = if (frames > WARMUP_FRAMES && score > threshold) consecutive + 1 else 0
                if (levelLog && score > 0.2f) Log.d(Constants.TAG, "wake frame score=%.2f run=%d".format(score, consecutive))
                if (consecutive >= needFrames) {
                    Log.i(Constants.TAG, "Wake word detected (word=$word, score=$score, threshold=$threshold, frames=$consecutive)")
                    triggerCount++
                    lastTriggerAt = System.currentTimeMillis()
                    lastTriggerSource = TriggerSource.WAKE_WORD
                    // A test file is no real "Hey Claude": decideHeard rules, never the assistant.
                    lastTriggerFed = src.feed != null || frames - lastFedFrame <= FEED_TRIGGER_TAIL_FRAMES
                    if (lastTriggerFed) Log.i(Constants.TAG, "Wake word came from FEED_WAV ($pendingFeedName): command-word rules")
                    pendingCommand = session.capture(src, frame, mode, lastTriggerFed)
                    return ListenResult.TRIGGERED
                }
            }
            return if (stopRequested) ListenResult.STOPPED else ListenResult.HEALTHY_EXIT
        } finally {
            src.close()
            micLevel = 0f
            lastScore = 0f
        }
    }

    /** Fills [buf] from [src]; false on a read error. */
    private fun readFully(src: AudioSource, buf: ShortArray): Boolean {
        var off = 0
        while (off < buf.size) {
            if (stopRequested) return true
            val n = src.read(buf, off, buf.size - off)
            if (n < 0) {
                Log.w(Constants.TAG, "AudioRecord.read returned $n")
                return false
            }
            off += n
        }
        return true
    }

    // ------------------------------------------------------------------
    // Pause / resume
    // ------------------------------------------------------------------

    /** Called on the worker thread after the mic has been released. */
    private fun launchAssistant() {
        // A button press during the command capture must not reopen the assistant after this session.
        manualTrigger = false
        paused = true
        resumeRequested = false
        setState(State.PAUSED)
        mainHandler.post {
            val ok = try {
                AssistantLauncher.launch(this)
            } catch (e: Exception) {
                Log.e(Constants.TAG, "AssistantLauncher.launch threw", e)
                false
            }
            if (!ok) {
                lastError = getString(R.string.assistant_missing, Prefs.assistant(this).displayName, Prefs.assistantPackage(this))
                Log.w(Constants.TAG, lastError!!)
                mainHandler.postDelayed({ requestResume("launch failed") }, 2_000)
            }
        }
    }

    internal fun requestResume(reason: String) {
        if (!paused) return
        Log.i(Constants.TAG, "Resume requested ($reason)")
        resumeRequested = true
        synchronized(lock) { lock.notifyAll() }
    }

    private fun waitForResume() {
        val timeoutMs = Prefs.resumeTimeoutSec(this) * 1000L
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        synchronized(lock) {
            while (!stopRequested && !resumeRequested) {
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0) {
                    Log.i(Constants.TAG, "No RESUME within ${timeoutMs / 1000} s — resuming anyway")
                    break
                }
                try {
                    lock.wait(left)
                } catch (_: InterruptedException) {
                    if (stopRequested) return
                }
            }
        }
        resumeRequested = false
        paused = false
        // Give the assistant app a moment to release the microphone.
        sleepInterruptibly(500)
    }

    /**
     * While an assistant conversation runs (paused), keep listening on our own mic (we hear the room
     * even while the assistant's mic is muted, so this also works while it talks):
     * - the stop word ("Danke Claude", "Stopp Claude") ends the conversation,
     * - the wake word means "listen to me" ([EchoGuard.onWakeWord]: continue a parked session,
     *   interrupt the assistant), or ends it with `wake_in_session=end`.
     * Both have their own counters and cooldowns, so "Hey Claude, stopp" can do both.
     * Safety net: no RESUME for a long time -> end the assistant's voice mode, then listen again.
     */
    private fun listenForStop(detector: WakeWordDetector) {
        val timeoutMs = max(Prefs.resumeTimeoutSec(this) * 1000L, EchoGuard.SESSION_MAX_MS + 60_000L)
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        val rec = openRecorder()
        if (rec == null) {
            setState(State.PAUSED)          // openRecorder() reported ERROR; the session still runs
            waitForResume()
            return
        }
        val src: AudioSource = MicSource(rec)
        val frame = ShortArray(detector.frameSamples)
        var frames = 0
        var wakeRun = 0
        var stopRun = 0
        var wakeCooldownUntil = 0L
        var stopCooldownUntil = 0L
        var timedOut = false
        var readOk = true
        detector.reset()
        val owd = detector as? OpenWakeWordDetector
        val assistant = Prefs.assistant(this)
        val stopModel = assistant.stopModelFile
        // Stop word: consecutive frames above its threshold, per assistant (the wake word uses Prefs.triggerFrames).
        val stopFrames = assistant.stopFrames
        val wakeFrames = Prefs.triggerFrames(this)
        val wakeEnds = Prefs.wakeInSession(this) == Prefs.WAKE_END
        val hasStop = owd?.attachExtra(this, stopModel) == true
        if (!hasStop && !stopModelMissingLogged) {
            stopModelMissingLogged = true
            Log.i(Constants.TAG, "No stop word model ($stopModel); conversations end via the transcript, parking and the other end rules")
        }
        val stopGate = SilenceGate(frame.size)
        try {
            while (!stopRequested && !resumeRequested && !reloadRequested) {
                val nowRt = SystemClock.elapsedRealtime()
                if (nowRt > deadline) {
                    if (!timedOut) {
                        timedOut = true
                        Log.i(Constants.TAG, "No RESUME within ${timeoutMs / 1000} s — ending the assistant's voice mode")
                        mainHandler.post { EchoGuard.endFromTimeout() }
                    } else if (nowRt > deadline + 5_000L) {
                        Log.i(Constants.TAG, "Still no RESUME — resuming anyway")
                        break
                    }
                }
                if (!readFully(src, frame)) {
                    readOk = false
                    break
                }
                frames++
                var sumSq = 0.0
                for (s in frame) sumSq += (s * s).toDouble()
                val rms = (sqrt(sumSq / frame.size) / 32768.0).toFloat()
                val gated = stopGate.push(frame, rms, Prefs.silenceGate(this))
                if (gated.wokeUp) detector.reset()
                val wakeTh = Prefs.threshold(this)
                val stopTh = Prefs.stopThreshold(this)
                try {
                    for (f in gated.frames) {
                        val wake = detector.process(f)
                        val stop = if (hasStop) owd!!.extraScore(stopModel) else 0f
                        val now = SystemClock.elapsedRealtime()
                        val warm = frames > WARMUP_FRAMES
                        stopRun = if (warm && hasStop && now > stopCooldownUntil && stop > stopTh) stopRun + 1 else 0
                        wakeRun = if (warm && now > wakeCooldownUntil && wake > wakeTh) wakeRun + 1 else 0
                        if (stopRun >= stopFrames) {
                            Log.i(Constants.TAG, "Stop word during conversation (score=$stop) -> end it")
                            stopRun = 0
                            wakeRun = 0
                            stopCooldownUntil = now + 4_000
                            wakeCooldownUntil = now + 4_000
                            mainHandler.post { EchoGuard.endFromStopWord() }
                        } else if (wakeRun >= wakeFrames) {
                            Log.i(Constants.TAG, "Wake word during conversation (score=$wake) -> ${if (wakeEnds) "end it" else "listen"}")
                            wakeRun = 0
                            wakeCooldownUntil = now + 3_000
                            if (wakeEnds) {
                                stopCooldownUntil = now + 4_000
                                mainHandler.post { EchoGuard.endFromStopWord("wake word") }
                            } else {
                                mainHandler.post { EchoGuard.onWakeWord() }
                            }
                        }
                    }
                } catch (e: Throwable) {
                    Log.e(Constants.TAG, "Detector process failed (stop listener)", e)
                    readOk = false
                    break
                }
            }
        } finally {
            src.close()
        }
        if (stopRequested) return
        // SET_ASSISTANT during a conversation: stay paused; the worker reloads and comes back here.
        if (reloadRequested && !resumeRequested) return
        if (!readOk && !resumeRequested) {
            waitForResume()                 // mic trouble: fall back to plain waiting
            return
        }
        resumeRequested = false
        paused = false
        sleepInterruptibly(500)
    }

    private var stopModelMissingLogged = false
    private var gate: SilenceGate? = null

    private fun logGate(where: String) {
        val g = gate ?: return
        if (g.totalFrames == 0L) return
        Log.i(Constants.TAG, "SilenceGate($where): networks ran for %d%% of frames".format(100 * g.processedFrames / g.totalFrames))
    }

    private fun sleepInterruptibly(ms: Long) {
        val deadline = SystemClock.elapsedRealtime() + ms
        synchronized(lock) {
            while (!stopRequested) {
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0) return
                try {
                    lock.wait(left)
                } catch (_: InterruptedException) {
                    return
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // State + notification
    // ------------------------------------------------------------------

    private fun fail(msg: String) {
        lastError = msg
        setState(State.ERROR)
    }

    private fun setState(s: State) {
        if (state == s) return
        state = s
        Log.i(Constants.TAG, "State -> $s")
        sendClockState(s)
        // PAUSED = assistant session in front: guard against the assistant hearing itself.
        if (s == State.PAUSED) EchoGuard.start(this) else EchoGuard.stop()
        refreshNotification()
    }

    private fun refreshNotification() {
        mainHandler.post {
            if (running) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, buildNotification(notificationText()))
            }
        }
    }

    private fun notificationText(): String = when (state) {
        State.LISTENING -> wakeStatus(this)                // shows the active word (wake mode)
        State.PAUSED -> getString(R.string.notif_paused, Prefs.assistant(this).displayName)
        State.ERROR -> lastError ?: getString(R.string.notif_error)
        else -> getString(R.string.notif_starting)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_spark)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun goForeground(text: String) {
        val n = buildNotification(text)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, n, type)
    }
}
