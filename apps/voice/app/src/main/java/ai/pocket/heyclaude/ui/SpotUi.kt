package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.R
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The tokens of [SpotTokens] for one screen: colours from res/values/colors.xml, the scale from
 * the 480 px canvas to this display, the three typefaces and small view factories.
 */
class SpotUi(val ctx: Context) {
    /** Canvas px -> screen px: the shorter side of the real display is the 480 px of the Spot. */
    val scale: Float = run {
        val dm = DisplayMetrics()
        val wm = (ctx as? Activity)?.windowManager
        if (wm != null) {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
        } else {
            dm.setTo(ctx.resources.displayMetrics)
        }
        min(dm.widthPixels, dm.heightPixels) / SpotTokens.CANVAS
    }

    val slate = color(R.color.slate)
    val surface = color(R.color.surface)
    val ivory = color(R.color.ivory)
    val gray = color(R.color.gray)
    val clay = color(R.color.clay)
    val red = color(R.color.red)

    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val serif: Typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)

    private fun color(id: Int) = ContextCompat.getColor(ctx, id)

    /** Canvas px as screen px (sizes, paddings). */
    fun px(v: Float): Int = (v * scale).roundToInt()

    /** Canvas px as screen px, unrounded (drawing). */
    fun f(v: Float): Float = v * scale

    /** [color] at one of the opacity steps [SpotTokens.A70] / [SpotTokens.A40] / [SpotTokens.A12]. */
    fun alpha(color: Int, a: Float): Int = ColorUtils.setAlphaComponent(color, (a * 255).roundToInt())

    // ------------------------------------------------------------------ text

    fun text(
        s: CharSequence = "",
        size: Float = SpotTokens.TEXT,
        color: Int = ivory,
        face: Typeface = regular,
        center: Boolean = true,
    ): TextView = TextView(ctx).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, f(size))
        typeface = face
        includeFontPadding = false
        setLineSpacing(0f, 1.25f)
        gravity = if (center) Gravity.CENTER_HORIZONTAL else Gravity.START
        layoutParams = lp()
    }

    /** Label: Roboto Medium 13, UPPERCASE (also for text set later), 1.5 px letter spacing. */
    fun label(s: String, color: Int = gray): TextView =
        text(s.uppercase(Locale.getDefault()), SpotTokens.LABEL, color, medium).apply {
            letterSpacing = SpotTokens.LABEL_TRACKING / SpotTokens.LABEL
            isAllCaps = true
        }

    /** The serif status line / screen title (26 px, as in the mockups). */
    fun headline(s: CharSequence = "", color: Int = ivory): TextView =
        text(s, SpotTokens.HEADLINE, color, serif).apply { setLineSpacing(0f, 1.15f) }

    // ------------------------------------------------------------- drawables

    fun rounded(fill: Int, radius: Float, strokePx: Float = 0f, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = f(radius)
            setColor(fill)
            if (strokePx > 0f) setStroke(px(strokePx).coerceAtLeast(1), stroke)
        }

    /** [bg] with a pressed ripple (Ivory 12 %) clipped to the same rounded shape. */
    fun touchable(bg: Drawable, radius: Float): Drawable =
        RippleDrawable(ColorStateList.valueOf(alpha(ivory, SpotTokens.A12)), bg, rounded(ivory, radius))

    /** Row background: Surface, fully rounded. */
    fun rowBackground(radius: Float = SpotTokens.ROW_RADIUS): Drawable = touchable(rounded(surface, radius), radius)

    // --------------------------------------------------------------- layout

    fun lp(
        width: Int = LinearLayout.LayoutParams.MATCH_PARENT,
        height: Int = LinearLayout.LayoutParams.WRAP_CONTENT,
        top: Float = 0f,
    ): LinearLayout.LayoutParams = LinearLayout.LayoutParams(width, height).apply { topMargin = px(top) }

    fun gap(height: Float): View = View(ctx).apply { layoutParams = lp(height = px(height)) }

    // -------------------------------------------------------------- buttons

    /**
     * Pill button (48 px). Secondary: Surface with a 2 px Ivory 40 % outline, Ivory text. Primary
     * (setup): Clay with Slate text, 52 px.
     */
    fun pill(s: String, primary: Boolean = false, onClick: () -> Unit): TextView {
        val h = if (primary) SpotTokens.PRIMARY_HEIGHT else SpotTokens.PILL_HEIGHT
        val r = h / 2f
        return text(s, SpotTokens.TEXT, if (primary) slate else ivory, medium).apply {
            gravity = Gravity.CENTER
            minHeight = px(h)
            setPadding(px(22f), 0, px(22f), 0)
            background = touchable(
                if (primary) rounded(clay, r) else rounded(surface, r, SpotTokens.PILL_STROKE, alpha(ivory, SpotTokens.A40)),
                r,
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = lp(width = LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
    }

    /** A quiet text link with an icon after it, as one 48 px touch target ("Erweitert ⌄"). */
    fun link(s: String, icon: SpotIcon, onClick: () -> Unit): TextView =
        text(s, SpotTokens.SECONDARY, gray).apply {
            gravity = Gravity.CENTER
            minHeight = px(SpotTokens.TOUCH)
            minWidth = px(120f)
            setPadding(px(16f), 0, px(16f), 0)
            setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, IconDrawable(icon, gray, px(16f)), null)
            compoundDrawablePadding = px(4f)
            background = touchable(rounded(slate, SpotTokens.ROW_RADIUS), SpotTokens.ROW_RADIUS)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = lp(width = LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
}
