package ai.pocket.heyclaude.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.cos

/**
 * Status circle of the start screen (mockup U11-VoiceStart): 84 px Surface disc with a 4 px ring
 * and an 18 px glow, an icon in the middle. [Ring.BREATHING] (Clay, listening) breathes once per
 * [SpotTokens.BREATH_MS]; it is the only state that redraws continuously, and only while the view
 * is visible. With "Animationen entfernen" (animator duration scale 0) the ring stays at full
 * opacity and nothing redraws. Paints and the glow shader are made once per colour, never per frame.
 * Decorative: the status lines next to it carry the text for screen readers.
 */
@SuppressLint("ViewConstructor")
class StatusOrb(ctx: Context, private val ui: SpotUi) : View(ctx) {
    private val radius = ui.f(42f)
    private val glow = ui.f(18f)
    private val ringWidth = ui.f(4f)
    private val iconSize = ui.f(34f)
    private val size = ui.px(2 * (42f + 18f))

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ui.surface }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
    }
    private val idleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ui.f(2f)
        color = ui.alpha(ui.ivory, SpotTokens.A12)
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = SpotIcons.strokePaint(ui.ivory)
    private var glowColor = 0

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    var ring = Ring.NONE
        private set
    var icon = SpotIcon.MIC
        private set

    fun show(ring: Ring, icon: SpotIcon) {
        if (ring == this.ring && icon == this.icon) return
        this.ring = ring
        this.icon = icon
        ringPaint.color = if (ring == Ring.ERROR) ui.red else ui.clay
        iconPaint.color = ui.ivory
        updateGlow()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(size, size)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        glowColor = 0
        updateGlow()
    }

    /** Glow of the ring colour at 45 % (mockup: 0 0 18px 2px), fading to nothing over [glow]. */
    private fun updateGlow() {
        val c = ringPaint.color
        if (c == glowColor || width == 0) return
        glowColor = c
        val outer = radius + glow
        val start = ui.alpha(c, 0.45f)
        glowPaint.shader = RadialGradient(
            width / 2f, height / 2f, outer,
            intArrayOf(start, start, ui.alpha(c, 0f)),
            floatArrayOf(0f, (radius + ui.f(2f)) / outer, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible && ring == Ring.BREATHING) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val breathing = ring == Ring.BREATHING && ValueAnimator.areAnimatorsEnabled()
        val a = if (breathing) breath() else 1f
        if (ring != Ring.NONE) {
            glowPaint.alpha = (a * 255).toInt()
            canvas.drawCircle(cx, cy, radius + glow, glowPaint)
        }
        canvas.drawCircle(cx, cy, radius, fill)
        if (ring != Ring.NONE) {
            ringPaint.alpha = (a * 255).toInt()
            canvas.drawCircle(cx, cy, radius - ringWidth / 2f, ringPaint)
        } else {
            canvas.drawCircle(cx, cy, radius - ui.f(1f), idleRing)
        }
        SpotIcons.draw(canvas, icon, cx, cy, iconSize, iconPaint)
        // Next breath frame only while it can be seen (stops in the background and when hidden).
        if (breathing && isShown && windowVisibility == VISIBLE) postInvalidateDelayed(SpotTokens.FRAME_MS)
    }

    /**
     * Opacity of the breathing ring: .55 -> 1 -> .55 (ease in-out) per [SpotTokens.BREATH_MS]; only
     * called while animations are on (else the ring is drawn at a constant 1).
     */
    private fun breath(): Float {
        val phase = (SystemClock.uptimeMillis() % SpotTokens.BREATH_MS).toFloat() / SpotTokens.BREATH_MS
        val wave = 0.5f - 0.5f * cos(2.0 * PI * phase).toFloat()
        return SpotTokens.BREATH_MIN + (1f - SpotTokens.BREATH_MIN) * wave
    }
}
