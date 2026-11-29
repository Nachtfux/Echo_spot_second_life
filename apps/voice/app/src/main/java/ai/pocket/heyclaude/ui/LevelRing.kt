package ai.pocket.heyclaude.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.abs

/**
 * Mic test ring: an Ivory 12 % track with a Clay arc (round caps) that follows the microphone
 * level; when the word is detected the whole ring turns Clay with a check mark. Redraws only when
 * the level or the state changes (the test feeds it about ten times a second).
 */
@SuppressLint("ViewConstructor")
class LevelRing(ctx: Context, private val ui: SpotUi) : View(ctx) {
    private val stroke = ui.f(6f)
    // 140 px: the mic test column (label, ring, two text lines, two pills) fits the circle without scrolling.
    private val radius = ui.f(64f)
    private val size = ui.px(2 * (64f + 6f))
    private val oval = RectF()

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = ui.alpha(ui.ivory, SpotTokens.A12)
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = ui.clay
    }
    private val iconPaint = SpotIcons.strokePaint(ui.gray)

    private var level = 0f
    private var active = false
    private var detected = false

    init {
        // Decorative: the title below it (a live region) says the state in words.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** [active]: the test runs (Ivory mic, the arc shows the level); [detected]: the word was just heard. */
    fun setState(active: Boolean, detected: Boolean) {
        if (active == this.active && detected == this.detected) return
        this.active = active
        this.detected = detected
        if (!active) level = 0f
        iconPaint.color = when {
            detected -> ui.clay
            active -> ui.ivory
            else -> ui.gray
        }
        invalidate()
    }

    /** Level 0..1 (already smoothed by the caller). */
    fun setLevel(value: Float) {
        val v = value.coerceIn(0f, 1f)
        if (abs(v - level) < 0.01f) return
        level = v
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(size, size)

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawCircle(cx, cy, radius, track)
        if (detected) {
            canvas.drawCircle(cx, cy, radius, arc)
            SpotIcons.draw(canvas, SpotIcon.CHECK, cx, cy, ui.f(44f), iconPaint)
            return
        }
        if (active && level > 0f) canvas.drawArc(oval, -90f, 360f * level, false, arc)
        SpotIcons.draw(canvas, SpotIcon.MIC, cx, cy, ui.f(40f), iconPaint)
    }
}
