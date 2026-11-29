package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.R
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** One option of [SpotActivity.pick]. */
class PickOption(val value: String, val title: String, val hint: String? = null)

/**
 * Base of the Spot Voice screens: fullscreen without system bars, Slate ground, one round-aware
 * scrolling column ([RoundScroll]) and a big-row picker that fades in over the screen.
 */
abstract class SpotActivity : AppCompatActivity() {
    protected lateinit var ui: SpotUi
        private set
    private lateinit var root: FrameLayout
    private lateinit var content: View
    private var picker: View? = null

    private val closePicker = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = hidePicker()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = SpotUi(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        onBackPressedDispatcher.addCallback(this, closePicker)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    /**
     * Sets the screen: a [RoundScroll] whose column [build] fills. [top] / [bottom] are the
     * paddings on the 480 px canvas; [centerVertically] centres short content in the circle.
     */
    protected fun setScreen(
        top: Float = SpotTokens.SCREEN_TOP,
        bottom: Float = SpotTokens.SCREEN_BOTTOM,
        centerVertically: Boolean = false,
        build: LinearLayout.() -> Unit,
    ): RoundScroll {
        val scroll = RoundScroll(this, ui, top, bottom, centerVertically)
        scroll.column.build()
        content = scroll
        root = FrameLayout(this).apply {
            setBackgroundColor(ui.slate)
            addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        setContentView(root)
        return scroll
    }

    /** Opens another screen; failures (a missing settings page) are logged, never shown raw. */
    protected fun open(i: Intent): Boolean = try {
        startActivity(i)
        true
    } catch (e: Exception) {
        Log.w(Constants.TAG, "Cannot open ${i.action ?: i.component}", e)
        false
    }

    // ------------------------------------------------------------------ picker

    /**
     * Round-friendly picker: [title] as a label, an optional [note], one big row per option (the
     * [selected] one in Clay) and "Zurück". Tapping an option calls [onPick] and fades out.
     */
    protected fun pick(
        title: String,
        options: List<PickOption>,
        selected: String?,
        note: String? = null,
        onPick: (String) -> Unit,
    ) {
        hidePicker(animate = false)
        val scroll = RoundScroll(this, ui, top = 56f, bottom = 56f, centerVertically = true)
        val col = scroll.column
        col.addView(ui.label(title))
        if (note != null) col.addView(ui.text(note, SpotTokens.SECONDARY, ui.gray).apply { layoutParams = ui.lp(top = 6f) })
        col.addView(ui.gap(6f))
        for (o in options) col.addView(optionRow(o, o.value == selected) {
            onPick(o.value)
            hidePicker()
        })
        col.addView(ui.pill(getString(R.string.back)) { hidePicker() }.apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = ui.px(16f)
        })
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(ui.slate)
            isClickable = true                       // the screen below gets no touches
            alpha = 0f
            addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Once the picker is opaque the screen below is hidden, so its animations stop redrawing.
        overlay.animate().alpha(1f).setDuration(SpotTokens.FADE_IN_MS)
            .withEndAction { if (picker === overlay) content.visibility = View.INVISIBLE }
            .start()
        picker = overlay
        closePicker.isEnabled = true
    }

    private fun optionRow(o: PickOption, selected: Boolean, onClick: () -> Unit): View {
        val r = SpotTokens.PICK_ROW_HEIGHT / 2f
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumHeight = ui.px(SpotTokens.PICK_ROW_HEIGHT)
            setPadding(ui.px(20f), ui.px(8f), ui.px(20f), ui.px(8f))
            background = ui.touchable(ui.rounded(if (selected) ui.clay else ui.surface, r), r)
            isClickable = true
            isFocusable = true
            isSelected = selected
            contentDescription = listOfNotNull(o.title, o.hint).joinToString(", ")
            setOnClickListener { onClick() }
            addView(ui.text(o.title, SpotTokens.TEXT, if (selected) ui.slate else ui.ivory, if (selected) ui.medium else ui.regular))
            if (o.hint != null) {
                addView(
                    ui.text(o.hint, SpotTokens.SECONDARY, if (selected) ui.alpha(ui.slate, SpotTokens.A70) else ui.gray)
                        .apply { layoutParams = ui.lp(top = 2f) },
                )
            }
            layoutParams = ui.lp(top = SpotTokens.ROW_GAP)
        }
    }

    protected fun hidePicker(animate: Boolean = true) {
        val p = picker ?: return
        picker = null
        closePicker.isEnabled = false
        content.visibility = View.VISIBLE
        if (!animate) {
            root.removeView(p)
            return
        }
        p.isClickable = false
        p.animate().alpha(0f).setDuration(SpotTokens.FADE_OUT_MS).withEndAction { root.removeView(p) }.start()
    }
}
