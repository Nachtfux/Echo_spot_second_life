package ai.pocket.spotclock;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;

/**
 * Design tokens of "Spot 1.1 Oberfläche" (the U11-* boards), defined once for the whole clock.
 * Every size is in units of the round 480 x 480 canvas (1 unit = 1 px on the Spot); the faces
 * draw in that space centred on the screen, so (0, 0) is the middle and the rim is at r 240.
 */
final class Theme {
    private Theme() {}

    // ------------------------------------------------------------------ colours --
    /** Ground of every day screen. */
    static final int SLATE = 0xFF141413;
    /** Cards, buttons, pills. */
    static final int SURFACE = 0xFF242422;
    /** Text, hands, primary icons. */
    static final int IVORY = 0xFFFAF9F5;
    /** Secondary text and labels. */
    static final int GRAY = 0xFFB0AEA5;
    /** Only for "Spot is doing something": light ring, running timer, ringing, second hand. */
    static final int CLAY = 0xFFD97757;
    /** Errors only. */
    static final int RED = 0xFFE5534B;
    /** Night ground (backlight 5 %). */
    static final int BLACK = 0xFF000000;
    /** Night: hands, time and primary text (6.7:1 on black). */
    static final int NIGHT = CLAY;
    /** Night: secondary text (5.0:1 on black, clearly dimmer than Clay at 6.7:1). */
    static final int CLAY_DARK = 0xFFB06A4E;
    /** Highlight of the rotating "working" segment of the light ring (U11-Antwort). */
    static final int CLAY_LIGHT = 0xFFF0A486;

    // Opacity steps (only these for text, icons and lines).
    static final float A100 = 1f;
    static final float A70 = 0.70f;
    static final float A40 = 0.40f;
    static final float A12 = 0.12f;
    /** Day hands (U11-Tag). */
    static final float HANDS = 0.92f;
    /** Surface tints from the boards: complication discs, secondary round buttons, cover track. */
    static final float COMPLICATION_FILL = 0.05f;
    static final float BUTTON_SECONDARY = 0.60f;
    static final float COVER_TRACK = 0.20f;
    static final float STOP_HALO = 0.25f;
    /** How far the face shows behind a card (U11-Zuhoeren 45 %, U11-Antwort 60 %, U11-Lautstaerke 30 %). */
    static final float FACE_BEHIND_LISTENING = 0.45f;
    static final float FACE_BEHIND_CARD = 0.60f;
    static final float FACE_BEHIND_VOLUME = 0.30f;

    // ------------------------------------------------------------------- type --
    static final float DISPLAY_L = 44f;   // Noto Serif
    static final float DISPLAY_M = 32f;   // Noto Serif
    static final float VALUE = 24f;       // Roboto Medium
    static final float TEXT = 18f;        // Roboto Regular (Medium for card titles and buttons)
    static final float LABEL = 13f;       // Roboto Medium, UPPER CASE
    static final float LABEL_SPACING = 1.5f;
    /** Secondary lines in cards and pills (the boards' 14 px), and the apps' names. */
    static final float SECONDARY = 14f;
    /** "Zur Uhr" pill (U11-Apps). */

    static final Typeface SERIF = Typeface.create(Typeface.SERIF, Typeface.NORMAL);
    static final Typeface SANS = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    // ------------------------------------------------------------- round grid --
    static final float RIM = 240f;
    /** Light ring band r 232..240. */
    static final float RING_IN = 232f;
    /** Timer arc on r 222, 6 wide, round caps. */
    static final float TIMER_R = 222f;
    static final float TIMER_W = 6f;
    /** Ticks r 200..218. */
    static final float TICK_IN = 200f;
    static final float TICK_OUT = 218f;
    /** Text and cards stay inside this radius. */
    static final float TEXT_R = 196f;
    /** Smallest touch target. */
    static final float TOUCH = 48f;
    /** Moves longer than this are a swipe, not a tap. */
    static final float SWIPE = 24f;

    // ----------------------------------------------------------------- motion --
    static final long FADE_MS = 200;
    static final long BREATHE_MS = 1600;
    /** Frame interval while something animates; otherwise the faces tick per second or minute. */
    static final long FRAME_MS = 33;
    /** Slow animations (the assistant's pulse) are smooth enough at 20 fps. */
    static final long SLOW_FRAME_MS = 50;

    // ---------------------------------------------------------------- helpers --

    static int alpha(int color, float a) {
        int base = color >>> 24;
        return (color & 0x00FFFFFF) | (Math.round(base * Math.max(0f, Math.min(1f, a))) << 24);
    }

    /** a over b, opaque result. */
    static int blend(int b, int a, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int r = Math.round(((b >> 16) & 0xFF) * (1 - t) + ((a >> 16) & 0xFF) * t);
        int g = Math.round(((b >> 8) & 0xFF) * (1 - t) + ((a >> 8) & 0xFF) * t);
        int bl = Math.round((b & 0xFF) * (1 - t) + (a & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** False when "Remove animations" is on: breathing, spinning and pulses then stand still. */
    static boolean motion() {
        return android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    static Paint fill() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    static Paint stroke(float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        return p;
    }

    /** Round-capped stroke (arcs, progress). */
    static Paint arc(float width) {
        Paint p = stroke(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        return p;
    }

    static TextPaint text(Typeface tf, float size, int color, Paint.Align align) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(color);
        p.setTextAlign(align);
        return p;
    }

    /** Label style: Roboto Medium 13, letter-spacing 1.5 px (callers pass UPPER CASE text). */
    static TextPaint label(int color, Paint.Align align) {
        TextPaint p = text(SANS_MEDIUM, LABEL, color, align);
        p.setLetterSpacing(LABEL_SPACING / LABEL);
        return p;
    }

    /** Baseline that centres cap height and digits on {@code centerY}. */
    static float baseline(float centerY, float size) {
        return centerY + size * 0.355f;
    }
}
