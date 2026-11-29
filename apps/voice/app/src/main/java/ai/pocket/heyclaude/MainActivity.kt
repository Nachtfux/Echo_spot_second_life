package ai.pocket.heyclaude

import ai.pocket.heyclaude.command.CommandParser
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.launch.AssistantLauncher
import ai.pocket.heyclaude.launch.VoiceModeA11yService
import ai.pocket.heyclaude.wake.OpenWakeWordDetector
import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Status + setup screen, laid out for the Echo Spot's round 480x480 display:
 * one centred column, big touch targets, generous side padding.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        /** Set by BootReceiver: start the service from the foreground, then close. */
        const val EXTRA_AUTOSTART = "autostart"

        private const val THRESHOLD_MIN = 0.2f
        private const val THRESHOLD_MAX = 0.9f
        private const val THRESHOLD_STEP = 0.05f
        private const val OPT_ON = "on"
        private const val OPT_OFF = "off"
    }

    private val ui = Handler(Looper.getMainLooper())

    private lateinit var scroll: ScrollView
    private lateinit var statusText: TextView
    private lateinit var permButton: Button
    private lateinit var serviceButton: Button
    private lateinit var a11yButton: Button
    private lateinit var overlayButton: Button
    private lateinit var launchButton: Button
    private lateinit var wakeChoice: View
    private lateinit var thresholdLabel: TextView
    private lateinit var thresholdSeek: SeekBar
    private val thresholdSteps = ((THRESHOLD_MAX - THRESHOLD_MIN) / THRESHOLD_STEP).roundToInt()
    private lateinit var testButton: Button
    private lateinit var testInfo: TextView
    private lateinit var levelBar: ProgressBar
    private lateinit var scoreBar: ProgressBar
    private lateinit var testSection: View

    // ---- Mic test (own AudioRecord + detector, only while the service is stopped) ----
    @Volatile private var testRunning = false
    @Volatile private var testLevel = 0f
    @Volatile private var testScore = 0f
    @Volatile private var testPeak = 0f
    @Volatile private var testModel: String? = null
    @Volatile private var testError: String? = null
    private var testThread: Thread? = null
    private var autostartPending = false
    private var micTestRequested = false

    private val requestMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Log.i(Constants.TAG, "RECORD_AUDIO granted=$granted")
        if (granted && micTestRequested) startMicTest()
        refresh()
    }

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            ui.postDelayed(this, 200)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        autostartPending = intent?.getBooleanExtra(EXTRA_AUTOSTART, false) == true
        micTestRequested = intent?.action == Constants.ACTION_MIC_TEST
        setContentView(buildUi())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTOSTART, false)) autostartPending = true
        if (intent.action == Constants.ACTION_MIC_TEST) micTestRequested = true
    }

    override fun onResume() {
        super.onResume()
        if (autostartPending) {
            autostartPending = false
            // We are in the foreground now, so the mic FGS gets while-in-use access.
            if (hasMic()) {
                Prefs.setServiceEnabled(this, true)
                WakeWordService.start(this)
                ui.postDelayed({ if (!isFinishing) moveTaskToBack(true) }, 1_000)
            }
        }
        if (micTestRequested) {
            micTestRequested = false
            if (!WakeWordService.running) {
                if (hasMic()) startMicTest() else {
                    micTestRequested = true
                    requestMic.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            scroll.post { scroll.smoothScrollTo(0, testSection.top) }
        }
        ui.post(ticker)
    }

    override fun onPause() {
        ui.removeCallbacks(ticker)
        stopMicTest()
        super.onPause()
    }

    // ------------------------------------------------------------------
    // UI
    // ------------------------------------------------------------------

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).roundToInt()

    private fun color(id: Int) = ContextCompat.getColor(this, id)

    private fun label(text: String = "", sizeSp: Float = 18f, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(color(R.color.ivory))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6) }
        }

    private fun button(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(color(R.color.dark))
            backgroundTintList = ColorStateList.valueOf(color(R.color.orange))
            minHeight = dp(56)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) }
        }

    private fun bar(): ProgressBar =
        ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(color(R.color.orange))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(14),
            ).apply { topMargin = dp(4) }
        }

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // Round screen: keep content away from the curved edges.
            setPadding(dp(56), dp(48), dp(56), dp(72))
        }

        col.addView(label(getString(R.string.app_name), 28f, bold = true).apply {
            setTextColor(color(R.color.orange))
        })
        statusText = label(sizeSp = 16f)
        col.addView(statusText)

        permButton = button(getString(R.string.btn_permission)) {
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
        col.addView(permButton)

        serviceButton = button(getString(R.string.btn_start)) { toggleService() }
        col.addView(serviceButton)

        a11yButton = button(getString(R.string.btn_a11y)) {
            openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        col.addView(a11yButton)

        overlayButton = button(getString(R.string.btn_overlay)) {
            openSettings(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            )
        }
        col.addView(overlayButton)

        // Which assistant the wake word opens, and the language of the offline voice commands.
        col.addView(
            choice(
                getString(R.string.assistant_label),
                Assistant.entries.map { it.id to it.displayName },
                Prefs.assistant(this).id,
            ) { pickAssistant(it) },
        )
        col.addView(
            choice(
                getString(R.string.lang_label),
                CommandParser.LANGS.map { it to getString(if (it == "de") R.string.lang_de else R.string.lang_en) },
                Prefs.commandLang(this),
            ) { pickCommandLang(it) },
        )
        // What listens outside conversations: "Alexa" / "Hey Jarvis" only run voice commands (the
        // assistant then starts via the middle button), "Hey Claude" also opens the assistant.
        wakeChoice = choice(
            getString(R.string.wake_label),
            Prefs.WAKE_MODES.map { it to WakeWordService.wakeWordName(this, it) },
            Prefs.wakeMode(this),
        ) { pickWakeMode(it) }
        col.addView(wakeChoice)

        // Spoken confirmations, how the voice is played, Spotify UI automation (prefs read by speech/ and media/).
        col.addView(onOff(getString(R.string.speech_label), Prefs.speechOn(this)) { Prefs.setSpeechOn(this, it) })
        col.addView(
            choice(
                getString(R.string.speech_mode_label),
                Prefs.SPEECH_MODES.map { it to getString(speechModeName(it)) },
                Prefs.speechMode(this),
                hint = getString(R.string.speech_mode_hint),
            ) { Prefs.setSpeechMode(this, it) },
        )
        col.addView(onOff(getString(R.string.spotify_a11y_label), Prefs.spotifyA11y(this)) { Prefs.setSpotifyA11y(this, it) })

        // Threshold slider 0.2 .. 0.9 in 0.05 steps, for the word that listens (see activeThreshold).
        thresholdLabel = label(sizeSp = 18f).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(20)
        }
        col.addView(thresholdLabel)
        thresholdSeek = SeekBar(this).apply {
            max = thresholdSteps
            progress = thresholdToProgress(activeThreshold())
            progressTintList = ColorStateList.valueOf(color(R.color.orange))
            thumbTintList = ColorStateList.valueOf(color(R.color.orange))
            minimumHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser) setActiveThreshold(progressToThreshold(p))
                    updateThresholdLabel()
                }

                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        col.addView(thresholdSeek)
        updateThresholdLabel()

        // Mic level / wake score test.
        val test = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(20) }
        }
        testSection = test
        test.addView(label(getString(R.string.test_title), 18f, bold = true))
        testButton = button(getString(R.string.btn_test_start)) {
            if (testRunning) stopMicTest() else startMicTest()
        }
        test.addView(testButton)
        test.addView(label(getString(R.string.test_level), 14f))
        levelBar = bar()
        test.addView(levelBar)
        test.addView(label(getString(R.string.test_score), 14f))
        scoreBar = bar()
        test.addView(scoreBar)
        testInfo = label(sizeSp = 14f)
        test.addView(testInfo)
        col.addView(test)

        launchButton = button(getString(R.string.btn_launch_test, Prefs.assistant(this).displayName)) { launchTest() }.apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(20)
        }
        col.addView(launchButton)

        scroll = ScrollView(this).apply {
            setBackgroundColor(color(R.color.dark))
            isFillViewport = true
            addView(col)
        }
        return scroll
    }

    /** [choice] with "On" / "Off"; [onPick] gets true for "On". */
    private fun onOff(title: String, on: Boolean, onPick: (Boolean) -> Unit): View =
        choice(
            title,
            listOf(OPT_ON to getString(R.string.opt_on), OPT_OFF to getString(R.string.opt_off)),
            if (on) OPT_ON else OPT_OFF,
        ) { onPick(it == OPT_ON) }

    private fun speechModeName(mode: String): Int = when (mode) {
        Prefs.SPEECH_ALARM -> R.string.speech_mode_alarm
        Prefs.SPEECH_ASSISTANT -> R.string.speech_mode_assistant
        else -> R.string.speech_mode_a11y
    }

    /** A title, an optional [hint] and a row of radio buttons; [onPick] gets the value of the option the user taps. */
    private fun choice(
        title: String,
        options: List<Pair<String, String>>,
        selected: String,
        hint: String? = null,
        onPick: (String) -> Unit,
    ): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(20) }
        }
        box.addView(label(title, 18f))
        if (hint != null) box.addView(label(hint, 14f))
        // More than two options don't fit side by side on the round screen: stack them in a centred column.
        val stacked = options.size > 2
        val group = RadioGroup(this).apply {
            orientation = if (stacked) RadioGroup.VERTICAL else RadioGroup.HORIZONTAL
            gravity = if (stacked) Gravity.START else Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                if (stacked) LinearLayout.LayoutParams.WRAP_CONTENT else LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        for ((value, text) in options) {
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                tag = value
                this.text = text
                setTextColor(color(R.color.ivory))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                buttonTintList = ColorStateList.valueOf(color(R.color.orange))
                minHeight = dp(48)
                setPadding(dp(4), 0, dp(16), 0)
            }
            group.addView(rb)
            if (value == selected) group.check(rb.id)
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            (g.findViewById<View>(checkedId)?.tag as? String)?.let(onPick)
        }
        box.addView(group)
        return box
    }

    /** Same as `am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT --es assistant <id>`. */
    private fun pickAssistant(id: String) {
        val assistant = Assistant.fromId(id) ?: return
        if (assistant == Prefs.assistant(this)) return
        Prefs.setAssistant(this, assistant)
        testModel = null
        // A running service reloads the wake + stop models of the new assistant.
        WakeWordService.applySetting(
            this, Intent(DebugReceiver.ACTION_SET_ASSISTANT).putExtra("assistant", assistant.id),
        )
        // "Hey Claude" -> "Hey ChatGPT" in the wake word row and the threshold label.
        wakeChoice.findViewWithTag<RadioButton>(Prefs.WAKE_ASSISTANT)?.text =
            WakeWordService.wakeWordName(this, Prefs.WAKE_ASSISTANT)
        updateThresholdLabel()
        refresh()
    }

    /**
     * Same as `am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD --es wake_mode <mode>`: a running
     * service reads the pref and switches within ~2 s.
     */
    private fun pickWakeMode(mode: String) {
        if (mode == Prefs.wakeMode(this)) return
        Prefs.setWakeMode(this, mode)
        stopMicTest()                       // it scores the word of the old mode
        // The slider now edits the threshold of the new word.
        thresholdSeek.progress = thresholdToProgress(activeThreshold())
        updateThresholdLabel()
        refresh()
    }

    /** Same as `am broadcast -a ai.pocket.heyclaude.SET_LANG --es lang <de|en>`. */
    private fun pickCommandLang(lang: String) {
        if (lang == Prefs.commandLang(this)) return
        Prefs.setCommandLang(this, lang)
        // A running service loads the Vosk model of the new language.
        WakeWordService.applySetting(this, Intent(DebugReceiver.ACTION_SET_LANG).putExtra("lang", lang))
        refresh()
    }

    private fun progressToThreshold(p: Int): Float =
        ((THRESHOLD_MIN + p * THRESHOLD_STEP) * 100).roundToInt() / 100f

    private fun thresholdToProgress(t: Float): Int =
        ((t - THRESHOLD_MIN) / THRESHOLD_STEP).roundToInt().coerceIn(0, thresholdSteps)

    /**
     * The command word's threshold in command-word modes, else the assistant wake word's (with
     * "off" it still counts during conversations: "Hey Claude" to continue / interrupt).
     */
    private fun activeThreshold(): Float =
        if (Prefs.isCommandWord(Prefs.wakeMode(this))) Prefs.commandWordThreshold(this) else Prefs.threshold(this)

    private fun setActiveThreshold(value: Float) {
        if (Prefs.isCommandWord(Prefs.wakeMode(this))) {
            Prefs.setCommandWordThreshold(this, value)
        } else {
            Prefs.setThreshold(this, value)
        }
    }

    private fun updateThresholdLabel() {
        val mode = Prefs.wakeMode(this)
        val word = WakeWordService.wakeWordName(this, if (Prefs.isCommandWord(mode)) mode else Prefs.WAKE_ASSISTANT)
        thresholdLabel.text = getString(R.string.threshold_label, word, activeThreshold())
    }

    private fun openSettings(i: Intent) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Cannot open settings: ${i.action}", e)
        }
    }

    // ------------------------------------------------------------------
    // Status
    // ------------------------------------------------------------------

    private fun hasMic(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun a11yEnabled(): Boolean {
        val me = ComponentName(this, VoiceModeA11yService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it.trim()) == me }
    }

    private fun assistantInstalled(): Boolean = try {
        packageManager.getPackageInfo(Prefs.assistantPackage(this), 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun yes(b: Boolean) = getString(if (b) R.string.yes else R.string.no)

    private fun refresh() {
        val mic = hasMic()
        val running = WakeWordService.running
        val assistant = Prefs.assistant(this)
        val stateText = when {
            !running -> getString(R.string.state_stopped)
            else -> when (WakeWordService.state) {
                WakeWordService.State.LISTENING -> getString(R.string.state_listening)
                WakeWordService.State.PAUSED -> getString(R.string.state_paused, assistant.displayName)
                WakeWordService.State.ERROR -> getString(R.string.state_error)
                else -> getString(R.string.state_starting)
            }
        }
        val filesDir = getExternalFilesDir(null)
        val customModel = File(filesDir, assistant.wakeModelFile).isFile
        val model = WakeWordService.modelName ?: testModel
            ?: if (customModel) assistant.wakeModelFile else getString(R.string.model_unknown)
        val a11y = a11yEnabled()
        val overlay = Settings.canDrawOverlays(this)
        val installed = assistantInstalled()
        val voskDir = VoiceCommands.modelDir(Prefs.commandLang(this))
        val vosk = File(File(filesDir, voskDir), "am").isDirectory

        val sb = StringBuilder()
        sb.append(stateText)
        if (running && WakeWordService.state == WakeWordService.State.LISTENING) {
            sb.append(String.format(" · %.2f", WakeWordService.lastScore))
        }
        sb.append('\n').append(WakeWordService.wakeStatus(this))
        sb.append('\n').append(getString(R.string.status_model, model))
        sb.append('\n').append(getString(R.string.status_mic, yes(mic)))
        sb.append('\n').append(getString(R.string.status_a11y, yes(a11y)))
        sb.append('\n').append(getString(R.string.status_overlay, yes(overlay)))
        sb.append('\n').append(getString(R.string.status_assistant, assistant.displayName, yes(installed)))
        sb.append('\n').append(getString(R.string.status_commands, voskDir, yes(vosk)))
        if (running && WakeWordService.micSilenced) {
            sb.append('\n').append(getString(R.string.status_silenced))
        }
        if (running) WakeWordService.lastError?.let { sb.append('\n').append(it) }
        statusText.text = sb.toString()

        permButton.visibility = if (mic) View.GONE else View.VISIBLE
        a11yButton.visibility = if (a11y) View.GONE else View.VISIBLE
        overlayButton.visibility = if (overlay) View.GONE else View.VISIBLE
        serviceButton.text = getString(if (running) R.string.btn_stop else R.string.btn_start)
        serviceButton.isEnabled = mic
        launchButton.text = getString(R.string.btn_launch_test, assistant.displayName)

        // Test section: own measurement while testing, otherwise mirror the service.
        val level: Float
        val score: Float
        if (testRunning) {
            level = testLevel
            score = testScore
            testInfo.text = testError ?: getString(R.string.test_info, testScore, testPeak)
        } else if (running) {
            level = WakeWordService.micLevel
            score = WakeWordService.lastScore
            testInfo.text = getString(R.string.test_service_running, WakeWordService.peakScore)
        } else {
            level = 0f
            score = 0f
            testInfo.text = testError ?: ""
        }
        // RMS of speech is small; scale so normal talking fills about half the bar.
        levelBar.progress = (sqrt(level.toDouble()) * 200).roundToInt().coerceIn(0, 100)
        scoreBar.progress = (score * 100).roundToInt().coerceIn(0, 100)
        testButton.text = getString(if (testRunning) R.string.btn_test_stop else R.string.btn_test_start)
        testButton.isEnabled = mic && !running
    }

    // ------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------

    private fun toggleService() {
        if (WakeWordService.running) {
            Prefs.setServiceEnabled(this, false)
            WakeWordService.stop(this)
        } else {
            if (!hasMic()) {
                requestMic.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
            stopMicTest()
            Prefs.setServiceEnabled(this, true)
            WakeWordService.start(this)
        }
        ui.postDelayed({ refresh() }, 300)
    }

    private fun launchTest() {
        stopMicTest()
        if (WakeWordService.running) {
            // Let the service release the mic and pause, exactly like a real trigger.
            WakeWordService.triggerNow(this)
        } else {
            val ok = AssistantLauncher.launch(this)
            if (!ok) {
                testError = getString(R.string.assistant_missing, Prefs.assistant(this).displayName, Prefs.assistantPackage(this))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicTest() {
        if (testRunning || WakeWordService.running) return
        if (!hasMic()) {
            micTestRequested = true
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        testError = null
        testPeak = 0f
        testRunning = true
        val wakeModelFile = Prefs.assistant(this).wakeModelFile
        // Command-word mode: score that word ("Alexa"), as the service does.
        val cmdModel = Prefs.commandWordModel(Prefs.wakeMode(this))
        testThread = Thread({
            var rec: AudioRecord? = null
            var det: OpenWakeWordDetector? = null
            try {
                det = OpenWakeWordDetector(applicationContext, wakeModelFile)
                val cmd = if (cmdModel != null && det.attachExtra(applicationContext, cmdModel)) cmdModel else null
                testModel = cmd?.let { "${it.removeSuffix(".onnx")} (commands)" } ?: det.modelName
                val rate = 16_000
                val minBuf = AudioRecord.getMinBufferSize(
                    rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                )
                rec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate * 2),
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    rec = AudioRecord(
                        MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate * 2),
                    )
                }
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    testError = getString(R.string.test_mic_failed)
                    return@Thread
                }
                rec.startRecording()
                val frame = ShortArray(det.frameSamples)
                while (testRunning) {
                    var off = 0
                    while (off < frame.size && testRunning) {
                        val n = rec.read(frame, off, frame.size - off)
                        if (n < 0) {
                            testError = getString(R.string.test_mic_failed)
                            return@Thread
                        }
                        off += n
                    }
                    if (!testRunning) break
                    var sumSq = 0.0
                    for (s in frame) sumSq += (s * s).toDouble()
                    testLevel = (sqrt(sumSq / frame.size) / 32768.0).toFloat()
                    val main = det.process(frame)
                    val score = if (cmd != null) det.extraScore(cmd) else main
                    testScore = score
                    if (score > testPeak) testPeak = score
                }
            } catch (e: Throwable) {
                Log.e(Constants.TAG, "Mic test failed", e)
                testError = "${getString(R.string.test_mic_failed)}: ${e.message}"
            } finally {
                try {
                    rec?.stop()
                } catch (_: Exception) {
                }
                rec?.release()
                try {
                    det?.close()
                } catch (_: Throwable) {
                }
                testRunning = false
                testLevel = 0f
                testScore = 0f
            }
        }, "HeyClaude-mictest").apply { start() }
    }

    private fun stopMicTest() {
        testRunning = false
        testThread?.let {
            try {
                it.join(1_000)
            } catch (_: InterruptedException) {
            }
        }
        testThread = null
    }
}
