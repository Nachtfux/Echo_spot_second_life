package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.R
import ai.pocket.heyclaude.WakeWordService
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * "Erweitert" (design U11-VoiceErweitert): sensitivity as three levels (no numbers), Spotify
 * automation, chimes, answers at volume 0, the microphone test and diagnostics. Listening on / off
 * and the launch test are troubleshooting tools and live on [DiagnosisActivity].
 */
class AdvancedActivity : SpotActivity() {
    companion object {
        private const val OPT_ON = "on"
        private const val OPT_OFF = "off"
    }

    private val levels = listOf(Prefs.Sensitivity.LOW, Prefs.Sensitivity.NORMAL, Prefs.Sensitivity.HIGH)

    private lateinit var sensLabel: TextView
    private lateinit var sensHint: TextView
    private lateinit var levelsView: Segmented
    private lateinit var spotifyRow: SwitchRow
    private lateinit var earconsRow: SwitchRow
    private lateinit var volumeRow: ValueRow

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
            addView(ui.pill(getString(R.string.back)) { finish() }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(18f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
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
}
