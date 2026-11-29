package ai.pocket.heyclaude

import ai.pocket.heyclaude.command.CommandParser
import ai.pocket.heyclaude.ui.AdvancedActivity
import ai.pocket.heyclaude.ui.BootStartActivity
import ai.pocket.heyclaude.ui.Checks
import ai.pocket.heyclaude.ui.Detail
import ai.pocket.heyclaude.ui.ErrorKind
import ai.pocket.heyclaude.ui.Headline
import ai.pocket.heyclaude.ui.MicTestActivity
import ai.pocket.heyclaude.ui.PickOption
import ai.pocket.heyclaude.ui.ServiceState
import ai.pocket.heyclaude.ui.SetupActivity
import ai.pocket.heyclaude.ui.SpotActivity
import ai.pocket.heyclaude.ui.SpotIcon
import ai.pocket.heyclaude.ui.SpotTokens
import ai.pocket.heyclaude.ui.Status
import ai.pocket.heyclaude.ui.StatusInput
import ai.pocket.heyclaude.ui.StatusModel
import ai.pocket.heyclaude.ui.StatusOrb
import ai.pocket.heyclaude.ui.StatusTap
import ai.pocket.heyclaude.ui.SwitchRow
import ai.pocket.heyclaude.ui.ValueRow
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Start screen of Spot Voice on the round 480 x 480 display (design U11-VoiceStart): the status
 * (breathing ring while the activation word listens, serif line, hint), the four main settings and
 * the way to "Erweitert". Missing permissions open the setup ([SetupActivity]) first. Opening the
 * app also starts the listener if the user wants it running (from the foreground, so the
 * microphone service gets access on Android 11).
 */
class MainActivity : SpotActivity() {

    companion object {
        /** Old boot bounce: BootReceiver now uses the invisible [BootStartActivity]; still honoured. */
        const val EXTRA_AUTOSTART = "autostart"

        /** Status refresh while the screen is visible (the breathing ring animates by itself). */
        private const val TICK_MS = 500L
        private const val RESTART_DELAY_MS = 600L
        /** y of the first row on the 480 px canvas (the status block above it needs about 164 px). */
        private const val ROWS_TOP = 190f
    }

    private val handler = Handler(Looper.getMainLooper())

    private lateinit var statusBlock: LinearLayout
    private lateinit var orb: StatusOrb
    private lateinit var headline: TextView
    private lateinit var detail: TextView
    private lateinit var wakeRow: ValueRow
    private lateinit var speechRow: SwitchRow
    private lateinit var langRow: ValueRow
    private lateinit var assistantRow: ValueRow

    private var status: Status? = null
    private var shownMode: String? = null
    private var shownAssistant: Assistant? = null
    /** Checked on resume (the permission only changes in the settings, i.e. while we are paused). */
    private var micAllowed = true
    private var assistantInstalled = true
    private var micTestRequested = false

    private val ticker = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_AUTOSTART, false) == true) {
            startActivity(
                Intent(this, BootStartActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
            return
        }
        micTestRequested = intent?.action == Constants.ACTION_MIC_TEST
        build()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Constants.ACTION_MIC_TEST) micTestRequested = true
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        if (micTestRequested) {
            micTestRequested = false
            open(Intent(this, MicTestActivity::class.java).putExtra(MicTestActivity.EXTRA_START, true))
            return
        }
        if (!SetupActivity.skipped && !Checks.setupComplete(this)) {
            open(Intent(this, SetupActivity::class.java))
            return
        }
        // In the foreground now: a microphone service started here gets while-in-use access.
        micAllowed = Checks.hasMic(this)
        if (micAllowed && Prefs.serviceEnabled(this) && !WakeWordService.running) {
            WakeWordService.start(this)
        }
        assistantInstalled = Checks.assistantInstalled(this)
        refreshRows()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    // ------------------------------------------------------------------
    // Layout on the 480 px canvas (mockup U11-VoiceStart): circle 40-124, status lines below it,
    // rows 190-406 (48 px, 8 px apart; the last row's corners stay inside the circle), the
    // "Erweitert" link 410-458 (its text at r ≈ 194, inside the text zone). It fits without
    // scrolling; a two-line error makes it scroll.
    // ------------------------------------------------------------------

    private fun build() {
        val glow = 18f   // StatusOrb draws its glow around the 84 px circle
        val top = SpotTokens.SCREEN_TOP - glow
        setScreen(top = top, bottom = 0f) {
            statusBlock = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                minimumHeight = ui.px(ROWS_TOP - top)
                layoutParams = ui.lp()
                setOnClickListener { onStatusTap() }
                isClickable = false
                // Screen readers announce a new status ("Zuhören ist aus") without moving focus.
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            orb = StatusOrb(this@MainActivity, ui).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { gravity = Gravity.CENTER_HORIZONTAL }
            }
            headline = ui.headline().apply {
                layoutParams = ui.lp(top = 8f - glow)
                setLineSpacing(0f, 1f)
            }
            detail = ui.text("", SpotTokens.SECONDARY, ui.gray).apply { layoutParams = ui.lp(top = 6f) }
            statusBlock.addView(orb)
            statusBlock.addView(headline)
            statusBlock.addView(detail)
            addView(statusBlock)

            wakeRow = ValueRow(this@MainActivity, ui, getString(R.string.row_wake)) { pickWakeMode() }
                .apply { layoutParams = ui.lp() }
            speechRow = SwitchRow(
                this@MainActivity, ui, getString(R.string.row_speech),
                onText = getString(R.string.opt_on), offText = getString(R.string.opt_off),
            ) { Prefs.setSpeechOn(this@MainActivity, it) }
            langRow = ValueRow(this@MainActivity, ui, getString(R.string.row_lang)) { pickCommandLang() }
            assistantRow = ValueRow(this@MainActivity, ui, getString(R.string.row_assistant)) { pickAssistant() }
            addView(wakeRow)
            addView(speechRow)
            addView(langRow)
            addView(assistantRow)
            addView(ui.link(getString(R.string.advanced), SpotIcon.CHEVRON_DOWN) {
                open(Intent(this@MainActivity, AdvancedActivity::class.java))
            }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(4f) })
        }
    }

    private fun refreshRows() {
        wakeRow.setValue(WakeWordService.wakeWordName(this))
        speechRow.checked = Prefs.speechOn(this)
        langRow.setValue(langName(Prefs.commandLang(this)))
        assistantRow.setValue(Prefs.assistant(this).displayName)
    }

    private fun langName(lang: String) = getString(if (lang == "de") R.string.lang_de else R.string.lang_en)

    // ------------------------------------------------------------------
    // Status
    // ------------------------------------------------------------------

    private fun refreshStatus() {
        val mode = Prefs.wakeMode(this)
        val assistant = Prefs.assistant(this)
        val s = StatusModel.select(
            StatusInput(
                hasMic = micAllowed,
                running = WakeWordService.running,
                state = serviceState(),
                wakeMode = mode,
                micSilenced = WakeWordService.micSilenced,
                error = errorKind(WakeWordService.lastError),
                assistantInstalled = assistantInstalled,
            ),
        )
        // Texts change with the status, the word (wake mode) or the assistant; nothing else to do.
        if (s == status && mode == shownMode && assistant == shownAssistant) return
        shownMode = mode
        shownAssistant = assistant
        if (s != status) {
            status = s
            orb.show(s.ring, s.icon)
            headline.setTextColor(if (s.isError) ui.red else ui.ivory)
            detail.setTextColor(if (s.detailIsError) ui.red else ui.gray)
            detail.visibility = if (s.detail == Detail.NONE) View.GONE else View.VISIBLE
            statusBlock.isClickable = s.tap != StatusTap.NONE
            statusBlock.background =
                if (s.tap != StatusTap.NONE) ui.touchable(ui.rounded(ui.slate, SpotTokens.CARD_RADIUS), SpotTokens.CARD_RADIUS) else null
        }
        val line1 = headlineText(s.headline, assistant.displayName)
        val line2 = detailText(s.detail, assistant.displayName)
        headline.text = line1
        detail.text = line2
        statusBlock.contentDescription = if (line2.isEmpty()) line1 else "$line1. $line2"
    }

    private fun serviceState(): ServiceState = when (WakeWordService.state) {
        WakeWordService.State.STOPPED -> ServiceState.STOPPED
        WakeWordService.State.STARTING -> ServiceState.STARTING
        WakeWordService.State.LISTENING -> ServiceState.LISTENING
        WakeWordService.State.PAUSED -> ServiceState.PAUSED
        WakeWordService.State.ERROR -> ServiceState.ERROR
    }

    private fun errorKind(msg: String?): ErrorKind =
        if (msg == null) ErrorKind.NONE else StatusModel.classifyError(msg, errMicPermission, errMic, errModel)

    /** The listener's error texts, to sort its last error (they do not change while the screen lives). */
    private val errMicPermission by lazy { getString(R.string.err_mic_permission) }
    private val errMic by lazy { listOf(getString(R.string.err_mic_open), getString(R.string.err_mic_read)) }
    private val errModel by lazy { listOf(getString(R.string.err_model, "")) }   // formatted: drops the hidden detail slot

    private fun headlineText(h: Headline, name: String): String = when (h) {
        Headline.LISTENING_FOR -> getString(R.string.status_listening_for, WakeWordService.wakeWordName(this))
        Headline.WAKE_OFF -> getString(R.string.status_wake_off_short)
        Headline.PAUSED -> getString(R.string.status_paused, name)
        Headline.STARTING -> getString(R.string.status_starting)
        Headline.STOPPED -> getString(R.string.status_stopped)
        Headline.NO_MIC -> getString(R.string.status_no_mic)
        Headline.MIC_SILENT -> getString(R.string.status_mic_silent)
        Headline.MIC_FAILED -> getString(R.string.status_mic_failed)
        Headline.MODEL_FAILED -> getString(R.string.status_model_failed)
        Headline.FAILED -> getString(R.string.status_failed)
    }

    private fun detailText(d: Detail, name: String): String = when (d) {
        Detail.NONE -> ""
        Detail.ASSISTANT_BUTTON -> getString(R.string.detail_assistant_button, name)
        Detail.ASSISTANT_AND_COMMANDS -> getString(R.string.detail_assistant_and_commands, name)
        Detail.RESUMES_AFTER -> getString(R.string.detail_resumes)
        Detail.TAP_TO_START -> getString(R.string.detail_tap_start)
        Detail.TAP_TO_SET_UP -> getString(R.string.detail_tap_setup)
        Detail.TAP_TO_RESTART -> getString(R.string.detail_tap_restart)
        Detail.ASSISTANT_MISSING -> getString(R.string.app_missing, name)
    }

    private fun onStatusTap() {
        when (status?.tap) {
            StatusTap.START -> {
                Prefs.setServiceEnabled(this, true)
                WakeWordService.start(this)
            }
            StatusTap.SET_UP -> {
                SetupActivity.skipped = false
                open(Intent(this, SetupActivity::class.java))
            }
            StatusTap.RESTART -> {
                // Stop, then start again (a start while it is still shutting down brings it back up).
                Prefs.setServiceEnabled(this, true)
                WakeWordService.stop(this)
                handler.postDelayed({ WakeWordService.start(this) }, RESTART_DELAY_MS)
            }
            else -> return
        }
        handler.postDelayed({ refreshStatus() }, 300)
    }

    // ------------------------------------------------------------------
    // Pickers
    // ------------------------------------------------------------------

    /**
     * What listens outside conversations: "Alexa" / "Hey Jarvis" only run voice commands (the
     * assistant then starts with the middle button), "Hey Claude" also opens the assistant. A
     * running service reads the pref and switches within about 2 s.
     */
    private fun pickWakeMode() {
        val name = Prefs.assistant(this).displayName
        val options = Prefs.WAKE_MODES.map { mode ->
            val hint = when (mode) {
                Prefs.WAKE_ALEXA -> getString(R.string.pick_wake_alexa, name)
                Prefs.WAKE_JARVIS -> getString(R.string.pick_wake_jarvis)
                Prefs.WAKE_OFF -> getString(R.string.pick_wake_off)
                else -> getString(R.string.pick_wake_assistant, name)
            }
            PickOption(mode, WakeWordService.wakeWordName(this, mode), hint)
        }
        pick(getString(R.string.row_wake), options, Prefs.wakeMode(this)) { mode ->
            if (mode != Prefs.wakeMode(this)) Prefs.setWakeMode(this, mode)
            refreshRows()
            refreshStatus()
        }
    }

    /** Language of the voice commands and the spoken answers (like SET_LANG). */
    private fun pickCommandLang() {
        val options = CommandParser.LANGS.map { PickOption(it, langName(it)) }
        pick(getString(R.string.row_lang), options, Prefs.commandLang(this), getString(R.string.pick_lang_note)) { lang ->
            if (lang != Prefs.commandLang(this)) {
                Prefs.setCommandLang(this, lang)
                // A running service loads the Vosk model of the new language.
                WakeWordService.applySetting(this, Intent(DebugReceiver.ACTION_SET_LANG).putExtra("lang", lang))
            }
            refreshRows()
        }
    }

    /** The assistant app (like SET_ASSISTANT): a running service reloads its wake and stop models. */
    private fun pickAssistant() {
        val options = Assistant.entries.map { a ->
            PickOption(a.id, a.displayName, if (Checks.assistantInstalled(this, a)) null else getString(R.string.pick_not_installed))
        }
        pick(getString(R.string.row_assistant), options, Prefs.assistant(this).id, getString(R.string.pick_assistant_note)) { id ->
            val assistant = Assistant.fromId(id) ?: return@pick
            if (assistant != Prefs.assistant(this)) {
                Prefs.setAssistant(this, assistant)
                WakeWordService.applySetting(
                    this, Intent(DebugReceiver.ACTION_SET_ASSISTANT).putExtra("assistant", assistant.id),
                )
            }
            assistantInstalled = Checks.assistantInstalled(this)
            refreshRows()
            refreshStatus()
        }
    }
}
