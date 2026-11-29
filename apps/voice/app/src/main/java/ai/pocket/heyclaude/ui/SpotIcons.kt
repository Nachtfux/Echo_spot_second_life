package ai.pocket.heyclaude.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import java.util.EnumMap

/** The app's one line-icon set (no emoji anywhere): 24-unit grid, 2-unit stroke, round caps. */
enum class SpotIcon { MIC, MIC_OFF, PAUSE, ALERT, CHECK, CHEVRON_RIGHT, CHEVRON_DOWN }

object SpotIcons {
    private val paths = EnumMap<SpotIcon, Path>(SpotIcon::class.java)

    /** Stroke paint for [draw]: round caps and joins; the caller sets the colour. */
    fun strokePaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }

    /** The outline of [icon] on the 24-unit grid; built once, then reused (no allocation while drawing). */
    fun path(icon: SpotIcon): Path = paths.getOrPut(icon) { build(icon) }

    /** Draws [icon] centred on [cx], [cy] at [sizePx] (the 24-unit grid scaled to it) with [paint]. */
    fun draw(canvas: Canvas, icon: SpotIcon, cx: Float, cy: Float, sizePx: Float, paint: Paint) {
        val s = sizePx / SpotTokens.ICON_GRID
        val save = canvas.save()
        canvas.translate(cx - sizePx / 2f, cy - sizePx / 2f)
        canvas.scale(s, s)
        paint.strokeWidth = SpotTokens.ICON_STROKE
        canvas.drawPath(path(icon), paint)
        canvas.restoreToCount(save)
    }

    private fun build(icon: SpotIcon): Path = Path().apply {
        when (icon) {
            SpotIcon.MIC -> mic(this)
            SpotIcon.MIC_OFF -> {
                mic(this)
                moveTo(4f, 3.5f)
                lineTo(20f, 20.5f)
            }
            SpotIcon.PAUSE -> {
                moveTo(9f, 6f)
                lineTo(9f, 18f)
                moveTo(15f, 6f)
                lineTo(15f, 18f)
            }
            SpotIcon.ALERT -> {
                addCircle(12f, 12f, 9f, Path.Direction.CW)
                moveTo(12f, 7.5f)
                lineTo(12f, 12.5f)
                moveTo(12f, 16.2f)
                lineTo(12f, 16.3f)               // a dot (round cap)
            }
            SpotIcon.CHECK -> {
                moveTo(5f, 12.5f)
                lineTo(10f, 17.5f)
                lineTo(19f, 7f)
            }
            SpotIcon.CHEVRON_RIGHT -> {
                moveTo(9f, 6f)
                lineTo(15f, 12f)
                lineTo(9f, 18f)
            }
            SpotIcon.CHEVRON_DOWN -> {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    /** Mockup U11-VoiceStart: rect 9,3 6x11 rx 3; arc 5.5,11 -> 18.5,11 below; stem to 21. */
    private fun mic(p: Path) {
        p.addRoundRect(RectF(9f, 3f, 15f, 14f), 3f, 3f, Path.Direction.CW)
        p.moveTo(5.5f, 11f)
        p.arcTo(RectF(5.5f, 4.5f, 18.5f, 17.5f), 180f, -180f, false)
        p.moveTo(12f, 17.5f)
        p.lineTo(12f, 21f)
    }
}

/** One [SpotIcon] as a Drawable (compound drawables of rows and links). */
class IconDrawable(private val icon: SpotIcon, color: Int, private val sizePx: Int) : Drawable() {
    private val paint = SpotIcons.strokePaint(color)

    override fun draw(canvas: Canvas) {
        val b = bounds
        SpotIcons.draw(canvas, icon, b.exactCenterX(), b.exactCenterY(), sizePx.toFloat(), paint)
    }

    override fun getIntrinsicWidth(): Int = sizePx
    override fun getIntrinsicHeight(): Int = sizePx

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
