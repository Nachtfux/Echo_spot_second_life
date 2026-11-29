package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.R
import ai.pocket.heyclaude.WakeWordService
import ai.pocket.heyclaude.launch.AssistantLauncher
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * "Erweitert" (design U11-VoiceErweitert): sensitivity as three levels (no numbers), Spotify
 * automation, chimes, answers at volume 0, the microphone test, diagnostics, listening on / off
 * and the launch test.
 */
class AdvancedActivity : SpotActivity() {
    companion object {
        private const val TICK_MS = 500L
        /** After the user flips "Zuhören", the switch follows the service again after this long. */
        private const val TOGGLE_SETTLE_MS = 1_500L
        private const val OPT_ON = "on"
        private const val OPT_OFF = "off"
    }

    private val levels = listOf(Prefs.Sensitivity.LOW, Prefs.Sensitivity.NORMAL, Prefs.Sensitivity.HIGH)
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var sensLabel: TextView
    private lateinit var sensHint: TextView
    private lateinit var levelsView: Segmented
    private lateinit var spotifyRow: SwitchRow
    private lateinit var earconsRow: SwitchRow
    private lateinit var volumeRow: ValueRow
    private lateinit var listeningRow: SwitchRow
    private lateinit var launchRow: ValueRow
    private lateinit var launchError: TextView
    private var toggledAt = 0L

    private val ticker = object : Runnable {
        override fun run() {
            syncListening()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val on = getString(R.string.opt_on)
        val off = getString(R.string.opt_off)
        setScreen(top = 46f) {
            addView(ui.label(getString(R.string.advanced)))

            sensLabel = ui.text("", SpotTokens.SECONDARY, ui.gray, center = false).apply {
                layoutParams = ui.lp(top = 18f)
                setPadding(ui.px(4f), 0, 0, 0)
            }
            addView(sensLabel)
            levelsView = Segmented(this@AdvancedActivity, ui, levels.map { getString(levelName(it)) }) { i ->
                Prefs.setSensitivity(this@AdvancedActivity, levels[i])
                refresh()
            }
            addView(levelsView)
            sensHint = ui.text("", SpotTokens.SECONDARY, ui.gray, center = false).apply {
                layoutParams = ui.lp(top = 6f)
                setPadding(ui.px(4f), 0, 0, 0)
            }
            addView(sensHint)

            spotifyRow = SwitchRow(
                this@AdvancedActivity, ui, getString(R.string.row_spotify), SpotTokens.ROW_SMALL, on, off,
            ) { Prefs.setSpotifyA11y(this@AdvancedActivity, it) }.apply { layoutParams = ui.lp(top = 12f) }
            addView(spotifyRow)
            earconsRow = SwitchRow(
                this@AdvancedActivity, ui, getString(R.string.row_earcons), SpotTokens.ROW_SMALL, on, off,
            ) { Prefs.setEarcons(this@AdvancedActivity, it) }
            addView(earconsRow)
            volumeRow = ValueRow(this@AdvancedActivity, ui, getString(R.string.row_volume0), SpotTokens.ROW_SMALL) { pickVolume0() }
            addView(volumeRow)
            addView(
                ValueRow(this@AdvancedActivity, ui, getString(R.string.row_mic_test), SpotTokens.ROW_SMALL) {
                    open(Intent(this@AdvancedActivity, MicTestActivity::class.java))
                }.apply { setValue(getString(R.string.row_mic_test_value)) },
            )
            addView(
                ValueRow(this@AdvancedActivity, ui, getString(R.string.row_diagnosis), SpotTokens.ROW_SMALL, ui.gray) {
                    open(Intent(this@AdvancedActivity, DiagnosisActivity::class.java))
                }.apply { setValue("") },
            )
            listeningRow = SwitchRow(
                this@AdvancedActivity, ui, getString(R.string.row_listening), SpotTokens.ROW_SMALL, on, off,
            ) { toggleListening(it) }
            addView(listeningRow)
            launchRow = ValueRow(this@AdvancedActivity, ui, "", SpotTokens.ROW_SMALL, ui.gray) { launchTest() }
                .apply { setValue("") }
            addView(launchRow)
            launchError = ui.text("", SpotTokens.SECONDARY, ui.red).apply {
                layoutParams = ui.lp(top = 6f)
                visibility = View.GONE
            }
            addView(launchError)
            addView(ui.pill(getString(R.string.back)) { finish() }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(18f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun levelName(s: Prefs.Sensitivity): Int = when (s) {
        Prefs.Sensitivity.LOW -> R.string.sensitivity_low
        Prefs.Sensitivity.NORMAL -> R.string.sensitivity_normal
        Prefs.Sensitivity.HIGH -> R.string.sensitivity_high
    }

    private fun levelHint(s: Prefs.Sensitivity?): Int = when (s) {
        Prefs.Sensitivity.LOW -> R.string.sensitivity_low_hint
        Prefs.Sensitivity.NORMAL -> R.string.sensitivity_normal_hint
        Prefs.Sensitivity.HIGH -> R.string.sensitivity_high_hint
        null -> R.string.sensitivity_custom_hint
    }

    private fun refresh() {
        // The word that listens; with "off" the assistant's (it still counts during conversations).
        val mode = Prefs.wakeMode(this)
        val word = WakeWordService.wakeWordName(this, if (Prefs.isCommandWord(mode)) mode else Prefs.WAKE_ASSISTANT)
        sensLabel.text = getString(R.string.sensitivity_for, word)
        val level = Prefs.sensitivity(this)
        levelsView.select(levels.indexOf(level))
        sensHint.text = getString(levelHint(level))
        spotifyRow.checked = Prefs.spotifyA11y(this)
        earconsRow.checked = Prefs.earcons(this)
        volumeRow.setValue(getString(if (Prefs.speechMode(this) == Prefs.SPEECH_ALARM) R.string.opt_on else R.string.opt_off))
        launchRow.setTitle(getString(R.string.row_launch_test, Prefs.assistant(this).displayName))
        toggledAt = 0L
        syncListening()
    }

    private fun syncListening() {
        if (SystemClock.elapsedRealtime() - toggledAt < TOGGLE_SETTLE_MS) return
        listeningRow.checked = WakeWordService.running
    }

    /** "Zuhören" on / off; remembered across reboots (BootReceiver). */
    private fun toggleListening(on: Boolean) {
        toggledAt = SystemClock.elapsedRealtime()
        if (on) {
            if (!Checks.hasMic(this)) {
                listeningRow.checked = false
                SetupActivity.skipped = false
                open(Intent(this, SetupActivity::class.java))
                return
            }
            Prefs.setServiceEnabled(this, true)
            WakeWordService.start(this)
        } else {
            Prefs.setServiceEnabled(this, false)
            WakeWordService.stop(this)
        }
    }

    /** Answers at volume 0: speech on the alarm stream ("alarm") instead of following the music volume ("assistant"). */
    private fun pickVolume0() {
        val options = listOf(
            PickOption(OPT_ON, getString(R.string.opt_on), getString(R.string.volume0_on)),
            PickOption(OPT_OFF, getString(R.string.opt_off), getString(R.string.volume0_off)),
        )
        val selected = if (Prefs.speechMode(this) == Prefs.SPEECH_ALARM) OPT_ON else OPT_OFF
        pick(getString(R.string.row_volume0), options, selected) { v ->
            Prefs.setSpeechMode(this, if (v == OPT_ON) Prefs.SPEECH_ALARM else Prefs.SPEECH_ASSISTANT)
            refresh()
        }
    }

    /** Opens the assistant like a real trigger (the running service releases the mic and pauses first). */
    private fun launchTest() {
        launchError.visibility = View.GONE
        if (WakeWordService.running) {
            WakeWordService.triggerNow(this)
        } else if (!AssistantLauncher.launch(this)) {
            launchError.text = getString(R.string.app_missing, Prefs.assistant(this).displayName)
            launchError.visibility = View.VISIBLE
        }
    }
}
