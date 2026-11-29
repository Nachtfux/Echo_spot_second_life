package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.R
import ai.pocket.heyclaude.WakeWordService
import android.Manifest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.math.sqrt

/**
 * "Mikrofon testen": a level ring and "Erkannt" when the activation word is heard, counted like
 * the listener (same threshold and frames). The test needs the microphone to itself, so it only
 * runs while listening is stopped; the screen says so and can pause listening for the test (it
 * starts again when the screen is left).
 */
class MicTestActivity : SpotActivity() {
    companion object {
        /** Start the test right away (MIC_TEST intent of the start screen). */
        const val EXTRA_START = "start"
        /** UI refresh while the screen is visible; the level ring redraws at most this often. */
        private const val TICK_MS = 100L
        /** How long "Erkannt" stays after a detection. */
        private const val DETECTED_SHOW_MS = 1_500L
    }

    private enum class Action { START, STOP, PAUSE_LISTENING, ALLOW_MIC, NONE }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var test: MicTest
    private lateinit var ring: LevelRing
    private lateinit var title: TextView
    private lateinit var hint: TextView
    private lateinit var actionButton: TextView
    private var action = Action.NONE
    private var autoStart = false
    /** We stopped the listener for the test: start it again when leaving. */
    private var pausedListening = false
    private var waitingForStop = false
    private var shownLevel = 0f

    /** Microphone permission, checked on resume and after the request (not on every tick). */
    private var micAllowed = true

    private val requestMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Log.i(Constants.TAG, "RECORD_AUDIO granted=$granted (mic test)")
        micAllowed = granted
        if (granted) startTest()
        refresh()
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (waitingForStop && !WakeWordService.running) {
                waitingForStop = false
                startTest()
            }
            refresh()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        test = MicTest(applicationContext)
        autoStart = intent?.getBooleanExtra(EXTRA_START, false) == true
        // 480 px canvas: label, 140 px ring, title, a two-line hint and the two pills come to about
        // 365 px; centred between 46 and 448 they end near y 430, so "Zurück" stays inside the
        // circle's text zone and nothing scrolls (no fading edge over the buttons).
        setScreen(top = 46f, bottom = 32f, centerVertically = true) {
            addView(ui.label(getString(R.string.mic_test_title)))
            ring = LevelRing(this@MicTestActivity, ui).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = ui.px(12f) }
            }
            addView(ring)
            title = ui.text("", SpotTokens.TEXT).apply {
                layoutParams = ui.lp(top = 12f)
                // Screen readers announce "Bereit" / "Sag …" / "Erkannt" as they change.
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            addView(title)
            hint = ui.text("", SpotTokens.SECONDARY, ui.gray).apply { layoutParams = ui.lp(top = 6f) }
            addView(hint)
            // The step forward is the filled Clay pill (as on the setup screen); "Zurück" stays outlined.
            actionButton = ui.pill("", primary = true) { onAction() }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(14f)
            }
            addView(actionButton)
            addView(ui.pill(getString(R.string.back)) { finish() }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(8f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        micAllowed = Checks.hasMic(this)
        if (autoStart) {
            autoStart = false
            if (!WakeWordService.running) startTest()
        }
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        waitingForStop = false
        test.stop()
        resumeListening()
        super.onPause()
    }

    /**
     * Starts the listener again if the test stopped it. Called from onPause, while the app is
     * still in front (microphone access on Android 11); also when the listener is still shutting
     * down (start then brings it back up).
     */
    private fun resumeListening() {
        if (!pausedListening) return
        pausedListening = false
        if (Prefs.serviceEnabled(this)) WakeWordService.start(this)
    }

    private fun word(): String {
        val mode = Prefs.wakeMode(this)
        return WakeWordService.wakeWordName(this, if (Prefs.isCommandWord(mode)) mode else Prefs.WAKE_ASSISTANT)
    }

    private fun onAction() {
        when (action) {
            Action.START -> startTest()
            Action.STOP -> test.stop()
            Action.PAUSE_LISTENING -> {
                // Free the microphone; the ticker starts the test once the listener is gone.
                pausedListening = true
                waitingForStop = true
                WakeWordService.stop(this)
            }
            Action.ALLOW_MIC -> requestMic.launch(Manifest.permission.RECORD_AUDIO)
            Action.NONE -> Unit
        }
        refresh()
    }

    /** Same word, threshold and frames as the listener in the current wake mode. */
    private fun startTest() {
        if (test.running || WakeWordService.running) return
        if (!Checks.hasMic(this)) {
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val cmdModel = Prefs.commandWordModel(Prefs.wakeMode(this))
        val threshold = if (cmdModel != null) Prefs.commandWordThreshold(this) else Prefs.threshold(this)
        val frames = if (cmdModel != null) Prefs.commandWordFrames(this) else Prefs.triggerFrames(this)
        shownLevel = 0f
        test.start(Prefs.assistant(this).wakeModelFile, cmdModel, threshold, frames)
    }

    private fun refresh() {
        val running = test.running
        val detected = running && test.lastDetectionAt > 0 &&
            SystemClock.elapsedRealtime() - test.lastDetectionAt < DETECTED_SHOW_MS
        // Speech RMS is small: the square root spreads it; fast rise, slow fall.
        val target = (sqrt(test.level) * 2f).coerceIn(0f, 1f)
        shownLevel = if (target > shownLevel) target else shownLevel * 0.75f + target * 0.25f
        ring.setState(active = running, detected = detected)
        ring.setLevel(if (running) shownLevel else 0f)

        val w = word()
        var titleColor = ui.ivory
        val line1: String
        val line2: String
        when {
            !micAllowed -> {
                line1 = getString(R.string.mic_test_no_permission)
                line2 = ""
                titleColor = ui.red
                action = Action.ALLOW_MIC
            }
            waitingForStop || (WakeWordService.running && !running) -> {
                line1 = getString(R.string.mic_test_busy)
                line2 = getString(R.string.mic_test_busy_hint)
                action = if (waitingForStop) Action.NONE else Action.PAUSE_LISTENING
            }
            detected -> {
                line1 = getString(R.string.mic_test_detected)
                line2 = getString(R.string.mic_test_detected_hint, w, test.detections)
                titleColor = ui.clay
                action = Action.STOP
            }
            running -> {
                line1 = getString(R.string.mic_test_running, w)
                line2 = if (test.detections > 0) {
                    getString(R.string.mic_test_detected_hint, w, test.detections)
                } else {
                    getString(R.string.mic_test_running_hint)
                }
                action = Action.STOP
            }
            test.failure != MicTest.Failure.NONE -> {
                line1 = getString(R.string.mic_test_failed)
                line2 = getString(R.string.mic_test_failed_hint)
                titleColor = ui.red
                action = Action.START
            }
            else -> {
                line1 = getString(R.string.mic_test_ready)
                line2 = getString(R.string.mic_test_ready_hint, w)
                action = Action.START
            }
        }
        setIfChanged(title, line1)
        title.setTextColor(titleColor)
        setIfChanged(hint, line2)
        setIfChanged(
            actionButton,
            when (action) {
                Action.START -> getString(R.string.mic_test_start)
                Action.STOP -> getString(R.string.mic_test_stop)
                Action.PAUSE_LISTENING, Action.NONE -> getString(R.string.mic_test_pause_and_test)
                Action.ALLOW_MIC -> getString(R.string.setup_allow_mic)
            },
        )
        actionButton.isEnabled = action != Action.NONE
        actionButton.alpha = if (action == Action.NONE) SpotTokens.A40 else 1f
    }

    private fun setIfChanged(v: TextView, s: String) {
        if (v.text.toString() != s) v.text = s
    }
}
