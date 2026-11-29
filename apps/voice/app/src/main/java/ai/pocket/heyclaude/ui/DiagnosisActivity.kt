package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.R
import ai.pocket.heyclaude.WakeWordService
import ai.pocket.heyclaude.command.VoiceCommands
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.util.Locale

/**
 * "Diagnose": the details for troubleshooting that used to fill the status screen (state with the
 * raw score, word, model, permissions, assistant app, Vosk model, last error, version).
 */
class DiagnosisActivity : SpotActivity() {
    companion object {
        private const val TICK_MS = 500L
    }

    private enum class Item { STATE, SCORE, WAKE, MODEL, VALUES, MIC, A11Y, OVERLAY, ASSISTANT, COMMANDS, ERROR, VERSION }

    private val handler = Handler(Looper.getMainLooper())
    private val labels = HashMap<Item, TextView>()
    private val values = HashMap<Item, TextView>()

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(top = 46f) {
            addView(ui.label(getString(R.string.row_diagnosis)))
            for (item in Item.entries) {
                val box = LinearLayout(this@DiagnosisActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = ui.lp(top = if (item == Item.STATE) 14f else 10f)
                }
                val l = ui.text("", SpotTokens.SECONDARY, ui.gray)
                val v = ui.text("", SpotTokens.ROW, ui.ivory).apply { layoutParams = ui.lp(top = 2f) }
                box.addView(l)
                box.addView(v)
                addView(box)
                labels[item] = l
                values[item] = v
            }
            addView(ui.pill(getString(R.string.back)) { finish() }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(18f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun set(item: Item, label: String, value: String) {
        labels[item]?.let { if (it.text.toString() != label) it.text = label }
        values[item]?.let { if (it.text.toString() != value) it.text = value }
    }

    private fun refresh() {
        val running = WakeWordService.running
        val assistant = Prefs.assistant(this)
        val name = assistant.displayName
        val state = if (!running) {
            getString(R.string.diag_state_stopped)
        } else {
            when (WakeWordService.state) {
                WakeWordService.State.LISTENING -> getString(R.string.diag_state_listening)
                WakeWordService.State.PAUSED -> getString(R.string.diag_state_paused, name)
                WakeWordService.State.ERROR -> getString(R.string.diag_state_error)
                else -> getString(R.string.diag_state_starting)
            }
        }
        set(Item.STATE, getString(R.string.diag_state), state)
        set(
            Item.SCORE, getString(R.string.diag_score),
            String.format(Locale.getDefault(), "%.2f · %.2f", WakeWordService.lastScore, WakeWordService.peakScore),
        )
        set(Item.WAKE, getString(R.string.diag_wake), WakeWordService.wakeStatus(this))

        val filesDir = getExternalFilesDir(null)
        val customModel = File(filesDir, assistant.wakeModelFile).isFile
        val model = WakeWordService.modelName
            ?: if (customModel) assistant.wakeModelFile else getString(R.string.diag_model_on_start)
        set(Item.MODEL, getString(R.string.diag_model), model)

        val commandWord = Prefs.isCommandWord(Prefs.wakeMode(this))
        val threshold = if (commandWord) Prefs.commandWordThreshold(this) else Prefs.threshold(this)
        val frames = if (commandWord) Prefs.commandWordFrames(this) else Prefs.triggerFrames(this)
        set(Item.VALUES, getString(R.string.diag_values), String.format(Locale.getDefault(), "%.2f · %d", threshold, frames))

        val mic = when {
            !Checks.hasMic(this) -> getString(R.string.diag_missing)
            running && WakeWordService.micSilenced -> getString(R.string.diag_silent)
            else -> getString(R.string.diag_allowed)
        }
        set(Item.MIC, getString(R.string.diag_mic), mic)
        set(Item.A11Y, getString(R.string.diag_a11y), getString(if (Checks.a11yEnabled(this)) R.string.diag_on else R.string.diag_off))
        set(
            Item.OVERLAY, getString(R.string.diag_overlay),
            getString(if (Checks.overlayAllowed(this)) R.string.diag_allowed else R.string.diag_missing),
        )
        set(
            Item.ASSISTANT, getString(R.string.diag_assistant_app, name),
            getString(if (Checks.assistantInstalled(this, assistant)) R.string.diag_installed else R.string.diag_not_installed),
        )
        val lang = Prefs.commandLang(this)
        set(
            Item.COMMANDS, getString(R.string.diag_commands, VoiceCommands.modelDir(lang)),
            getString(if (Checks.voskPresent(this, lang)) R.string.diag_present else R.string.diag_missing),
        )
        set(Item.ERROR, getString(R.string.diag_last_error), WakeWordService.lastError ?: getString(R.string.diag_none))
        set(Item.VERSION, getString(R.string.diag_version), Checks.versionName(this))
    }
}
