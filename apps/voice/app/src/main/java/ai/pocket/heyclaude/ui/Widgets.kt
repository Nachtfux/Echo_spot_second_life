package ai.pocket.heyclaude.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat

/**
 * The scrolling column of every screen on the round display: [SpotTokens.COLUMN] px wide and
 * centred, so rows between y = 53 and 427 never touch the circle; above and below that the content
 * fades out ([SpotTokens.EDGE_FADE]) instead of being cut by the round edge.
 */
@SuppressLint("ViewConstructor")
class RoundScroll(
    ctx: Context,
    private val ui: SpotUi,
    top: Float = SpotTokens.SCREEN_TOP,
    bottom: Float = SpotTokens.SCREEN_BOTTOM,
    centerVertically: Boolean = false,
) : ScrollView(ctx) {
    val column: LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL or (if (centerVertically) Gravity.CENTER_VERTICAL else Gravity.TOP)
        setPadding(0, ui.px(top), 0, ui.px(bottom))
    }

    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(ui.px(SpotTokens.EDGE_FADE))
        val frame = FrameLayout(ctx)
        frame.addView(
            column,
            FrameLayout.LayoutParams(ui.px(SpotTokens.COLUMN), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL),
        )
        addView(frame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** The ground is plain Slate: the fading edge is a cheap Slate gradient instead of an offscreen layer. */
    override fun getSolidColor(): Int = ui.slate
}

/** On / off switch drawn with the tokens: Clay track when on, Ivory 40 % outline when off. */
@SuppressLint("ViewConstructor")
class ToggleView(ctx: Context, private val ui: SpotUi) : View(ctx) {
    private val w = ui.px(44f)
    private val h = ui.px(26f)
    private val stroke = ui.f(2f)
    private val track = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ui.clay }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = ui.alpha(ui.ivory, SpotTokens.A40)
    }
    private val outlineAlpha = outline.alpha
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pos = 0f
    private var from = 0f
    private var to = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SpotTokens.TOGGLE_MS
        addUpdateListener {
            pos = from + (to - from) * it.animatedFraction
            invalidate()
        }
    }

    var checked = false
        private set

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setChecked(on: Boolean, animate: Boolean) {
        if (on == checked && !anim.isRunning) return
        checked = on
        anim.cancel()
        val target = if (on) 1f else 0f
        if (animate && isAttachedToWindow) {
            from = pos
            to = target
            anim.start()
        } else {
            pos = target
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(w, h)

    override fun onDraw(canvas: Canvas) {
        val r = h / 2f
        track.set(stroke / 2f, stroke / 2f, w - stroke / 2f, h - stroke / 2f)
        fill.alpha = (pos * 255).toInt()
        canvas.drawRoundRect(track, r, r, fill)
        outline.alpha = ((1f - pos) * outlineAlpha).toInt()
        canvas.drawRoundRect(track, r, r, outline)
        thumb.color = ColorUtils.blendARGB(ui.gray, ui.ivory, pos)
        val tr = r - ui.f(5f)
        canvas.drawCircle(r + (w - 2 * r) * pos, r, tr, thumb)
    }
}

/** Start / Erweitert row: title on the left, the current value in Clay with a chevron on the right. */
@SuppressLint("ViewConstructor")
class ValueRow(
    ctx: Context,
    ui: SpotUi,
    title: String,
    size: Float = SpotTokens.ROW,
    valueColor: Int = ui.clay,
    onClick: () -> Unit,
) : LinearLayout(ctx) {
    private val titleView: TextView = ui.text(title, size, ui.ivory, center = false).apply {
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
    }
    private val valueView: TextView = ui.text("", size, valueColor, ui.medium, center = false).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ui.px(10f) }
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, IconDrawable(SpotIcon.CHEVRON_RIGHT, valueColor, ui.px(16f)), null)
        compoundDrawablePadding = ui.px(2f)
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ui.px(SpotTokens.ROW_HEIGHT)
        setPadding(ui.px(SpotTokens.ROW_PAD), ui.px(8f), ui.px(SpotTokens.ROW_PAD - 6f), ui.px(8f))
        background = ui.rowBackground()
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
        addView(titleView)
        addView(valueView)
        layoutParams = ui.lp(top = SpotTokens.ROW_GAP)
    }

    fun setTitle(s: CharSequence) {
        if (titleView.text.toString() != s.toString()) titleView.text = s
        updateDescription()
    }

    fun setValue(s: CharSequence) {
        if (valueView.text.toString() != s.toString()) valueView.text = s
        updateDescription()
    }

    private fun updateDescription() {
        contentDescription = "${titleView.text}, ${valueView.text}"
    }
}

/**
 * Row with a [ToggleView]; tapping anywhere on the row switches it. Screen readers get a switch:
 * the title as its name, checked / not checked and "An" / "Aus" as its state.
 */
@SuppressLint("ViewConstructor")
class SwitchRow(
    ctx: Context,
    ui: SpotUi,
    private val title: String,
    size: Float = SpotTokens.ROW,
    private val onText: String,
    private val offText: String,
    onToggle: (Boolean) -> Unit,
) : LinearLayout(ctx) {
    private val toggle = ToggleView(ctx, ui).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ui.px(10f) }
    }

    var checked: Boolean
        get() = toggle.checked
        set(value) {
            toggle.setChecked(value, animate = false)
            updateDescription()
        }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ui.px(SpotTokens.ROW_HEIGHT)
        setPadding(ui.px(SpotTokens.ROW_PAD), ui.px(8f), ui.px(SpotTokens.ROW_PAD - 4f), ui.px(8f))
        background = ui.rowBackground()
        isClickable = true
        isFocusable = true
        addView(ui.text(title, size, ui.ivory, center = false).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        addView(toggle)
        setOnClickListener {
            val on = !toggle.checked
            toggle.setChecked(on, animate = true)
            updateDescription()
            onToggle(on)
        }
        layoutParams = ui.lp(top = SpotTokens.ROW_GAP)
        updateDescription()
    }

    private fun updateDescription() {
        if (contentDescription != title) contentDescription = title
        ViewCompat.setStateDescription(this, if (toggle.checked) onText else offText)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = Switch::class.java.name
        info.isCheckable = true
        info.isChecked = toggle.checked
    }
}

/** Two to four options side by side (Empfindlichkeit); the selected one in Clay. */
@SuppressLint("ViewConstructor")
class Segmented(
    ctx: Context,
    private val ui: SpotUi,
    options: List<String>,
    onPick: (Int) -> Unit,
) : LinearLayout(ctx) {
    private val items: List<TextView>
    private val r = SpotTokens.ROW_RADIUS

    init {
        orientation = HORIZONTAL
        items = options.mapIndexed { i, s ->
            ui.text(s, SpotTokens.ROW_SMALL, ui.ivory).apply {
                gravity = Gravity.CENTER
                minHeight = ui.px(SpotTokens.TOUCH)
                isClickable = true
                isFocusable = true
                setOnClickListener { onPick(i) }
                layoutParams = LayoutParams(0, ui.px(SpotTokens.TOUCH), 1f).apply {
                    if (i > 0) marginStart = ui.px(6f)
                }
            }
        }
        items.forEach { addView(it) }
        select(-1)
        layoutParams = ui.lp(top = 6f)
    }

    /** Marks option [index] (-1: none, e.g. own values set with adb). */
    fun select(index: Int) {
        items.forEachIndexed { i, v ->
            val on = i == index
            v.isSelected = on
            v.setTextColor(if (on) ui.slate else ui.ivory)
            v.typeface = if (on) ui.medium else ui.regular
            v.background = ui.touchable(ui.rounded(if (on) ui.clay else ui.surface, r), r)
        }
    }
}
