package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.R
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts

/**
 * "Einrichtung" (design U11-Einrichtung): one missing permission at a time with what it is for and
 * a button to the right settings page. Opens by itself from the start screen while something is
 * missing; when everything is granted it closes and the start screen is back. "Später" (or Back)
 * skips it until the app process restarts.
 */
class SetupActivity : SpotActivity() {
    companion object {
        /** "Später": do not open the setup by itself again in this process. */
        @Volatile var skipped = false
    }

    private lateinit var stepLabel: TextView
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var actionButton: TextView
    private val marks = HashMap<SetupStep, StepMark>()
    private val names = HashMap<SetupStep, TextView>()
    private var step: SetupStep? = null
    private var micAsked = false

    private val requestMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Log.i(Constants.TAG, "RECORD_AUDIO granted=$granted (setup)")
        // Denied for good: the dialog no longer shows, so the app's settings page is the way.
        if (!granted && micAsked && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = later()
        })
        // 480 px canvas (mockup U11-Einrichtung): label 46, two-line title, body, the three steps,
        // the button around 355-407 and "Später" below it; fits the circle without scrolling.
        setScreen(top = 46f, bottom = 12f) {
            stepLabel = ui.label("", ui.clay)
            addView(stepLabel)
            title = ui.headline().apply {
                layoutParams = ui.lp(top = 6f)
                setLineSpacing(0f, 1.1f)
            }
            addView(title)
            body = ui.text("", SpotTokens.ROW_SMALL, ui.gray).apply {
                layoutParams = ui.lp(top = 12f)
                setLineSpacing(0f, 1.3f)
            }
            addView(body)

            val list = LinearLayout(this@SetupActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = ui.lp(width = ui.px(260f), top = 14f).apply { gravity = Gravity.CENTER_HORIZONTAL }
            }
            for ((i, s) in SetupStep.entries.withIndex()) {
                val row = LinearLayout(this@SetupActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = ui.lp(top = if (i == 0) 0f else 4f)
                }
                val mark = StepMark(this@SetupActivity, ui, (i + 1).toString())
                val name = ui.text(getString(stepName(s)), SpotTokens.SECONDARY, ui.ivory, center = false).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = ui.px(10f)
                    }
                }
                row.addView(mark)
                row.addView(name)
                list.addView(row)
                marks[s] = mark
                names[s] = name
            }
            addView(list)

            actionButton = ui.pill("", primary = true) { act() }.apply {
                minWidth = ui.px(220f)
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(18f)
            }
            addView(actionButton)
            addView(ui.link(getString(R.string.setup_later), SpotIcon.CHEVRON_RIGHT) { later() }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(2f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun stepName(s: SetupStep): Int = when (s) {
        SetupStep.MIC -> R.string.setup_step_mic
        SetupStep.A11Y -> R.string.setup_step_a11y
        SetupStep.OVERLAY -> R.string.setup_step_overlay
    }

    private fun refresh() {
        val done = mapOf(
            SetupStep.MIC to Checks.hasMic(this),
            SetupStep.A11Y to Checks.a11yEnabled(this),
            SetupStep.OVERLAY to Checks.overlayAllowed(this),
        )
        val cur = SetupStep.current(done)
        if (cur == null) {
            finish()                     // all set: back to the start screen
            return
        }
        step = cur
        val name = Prefs.assistant(this).displayName
        stepLabel.text = getString(R.string.setup_label, cur.ordinal + 1, SetupStep.entries.size)
        when (cur) {
            SetupStep.MIC -> {
                title.text = getString(R.string.setup_mic_title)
                body.text = getString(R.string.setup_mic_body)
                actionButton.text = getString(R.string.setup_allow_mic)
            }
            SetupStep.A11Y -> {
                title.text = getString(R.string.setup_a11y_title)
                body.text = getString(R.string.setup_a11y_body, name)
                actionButton.text = getString(R.string.setup_open_settings)
            }
            SetupStep.OVERLAY -> {
                title.text = getString(R.string.setup_overlay_title)
                body.text = getString(R.string.setup_overlay_body, name)
                actionButton.text = getString(R.string.setup_open_settings)
            }
        }
        for (s in SetupStep.entries) {
            val state = when {
                done[s] == true -> StepMark.State.DONE
                s == cur -> StepMark.State.CURRENT
                else -> StepMark.State.PENDING
            }
            marks[s]?.state = state
            names[s]?.apply {
                setTextColor(if (state == StepMark.State.PENDING) ui.gray else ui.ivory)
                // The mark is visual only: screen readers hear the state with the step's name.
                contentDescription = getString(
                    when (state) {
                        StepMark.State.DONE -> R.string.setup_step_done
                        StepMark.State.CURRENT -> R.string.setup_step_current
                        StepMark.State.PENDING -> R.string.setup_step_open
                    },
                    getString(stepName(s)),
                )
            }
        }
    }

    private fun act() {
        when (step) {
            SetupStep.MIC -> {
                micAsked = true
                requestMic.launch(Manifest.permission.RECORD_AUDIO)
            }
            SetupStep.A11Y -> open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            SetupStep.OVERLAY -> open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            null -> finish()
        }
    }

    private fun later() {
        skipped = true
        finish()
    }
}

/** Step marker of the setup list: Clay disc with a check (done), Clay ring (now), Ivory 40 % ring (later). */
@SuppressLint("ViewConstructor")
class StepMark(ctx: Context, private val ui: SpotUi, private val number: String) : View(ctx) {
    enum class State { DONE, CURRENT, PENDING }

    private val size = ui.px(22f)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ui.f(2f)
    }
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ui.clay }
    private val digit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = ui.f(SpotTokens.LABEL)
        typeface = ui.medium
    }
    private val check = SpotIcons.strokePaint(ui.slate)

    var state = State.PENDING
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(size, size)

    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        val r = c - ring.strokeWidth / 2f
        when (state) {
            State.DONE -> {
                canvas.drawCircle(c, c, c, disc)
                SpotIcons.draw(canvas, SpotIcon.CHECK, c, c, ui.f(15f), check)
            }
            State.CURRENT, State.PENDING -> {
                val color = if (state == State.CURRENT) ui.clay else ui.alpha(ui.ivory, SpotTokens.A40)
                ring.color = color
                canvas.drawCircle(c, c, r, ring)
                digit.color = if (state == State.CURRENT) ui.clay else ui.gray
                val y = c - (digit.descent() + digit.ascent()) / 2f
                canvas.drawText(number, c, y, digit)
            }
        }
    }
}
