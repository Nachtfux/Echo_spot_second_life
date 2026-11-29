package ai.pocket.spotclock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

/**
 * Day face (board U11-Tag): ticks, four complications (sun, weather, rain, date) and the hands.
 * Ticks, complication discs and their texts change at most once a minute, so they are rendered
 * into one cached layer (on a new minute, new weather data or a new size); a frame then draws
 * that bitmap, the two cardinal ticks the timer pills may cover, and the hands.
 */
final class FacePainter {
    /** Complications: r 58, centres 100 from the middle. */
    private static final float COMP_R = 58f;
    private static final float COMP_D = 100f;
    private static final String NONE = "—";

    private final Context ctx;
    private final Icons icons;

    private final Paint tickMinor = Theme.fill();
    private final Paint tickMajor = Theme.fill();
    private final Paint disc = Theme.fill();
    private final Paint rainTrack = Theme.stroke(6f);
    private final Paint rainArc = Theme.arc(6f);
    private final TextPaint value = Theme.text(Theme.SANS_MEDIUM, Theme.VALUE, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint serifM = Theme.text(Theme.SERIF, Theme.DISPLAY_M, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint serifL = Theme.text(Theme.SERIF, Theme.DISPLAY_L, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint small = Theme.text(Theme.SANS_MEDIUM, Theme.SECONDARY, Theme.GRAY, Paint.Align.CENTER);
    private final TextPaint label = Theme.label(Theme.GRAY, Paint.Align.CENTER);
    private final Paint hand = Theme.fill();
    private final Paint second = Theme.fill();
    private final Paint capFill = Theme.fill();
    private final Paint capRing = Theme.stroke(3f);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final RectF full = new RectF(-Theme.RIM, -Theme.RIM, Theme.RIM, Theme.RIM);

    private Bitmap layer;
    private Canvas layerCanvas;
    private int layerPx;
    private long layerMinute = Long.MIN_VALUE;
    private Weather.Data layerData;
    private boolean layerValid;

    FacePainter(Context ctx, Icons icons) {
        this.ctx = ctx;
        this.icons = icons;
        tickMinor.setColor(Theme.alpha(Theme.IVORY, Theme.A40));
        tickMajor.setColor(Theme.IVORY);
        disc.setColor(Theme.alpha(Theme.IVORY, Theme.COMPLICATION_FILL));
        rainTrack.setColor(Theme.alpha(Theme.IVORY, Theme.A12));
        rainArc.setColor(Theme.alpha(Theme.IVORY, Theme.A70));
        hand.setColor(Theme.alpha(Theme.IVORY, Theme.HANDS));
        second.setColor(Theme.CLAY);
        capFill.setColor(Theme.SLATE);
        capRing.setColor(Theme.IVORY);
    }

    /** The location changed: render the layer again on the next frame. */
    void invalidate() {
        layerValid = false;
    }

    /**
     * Ticks and complications. {@code hideTop} / {@code hideBottom} leave out the 12 / 6 o'clock
     * tick under the timer pill and the alarm pill.
     */
    void draw(Canvas c, Frame f, float scale, boolean hideTop, boolean hideBottom) {
        int px = Math.max(1, Math.round(2 * Theme.RIM * scale));
        Weather.Data w = Weather.data;
        if (!layerValid || layer == null || px != layerPx || f.minuteKey != layerMinute || w != layerData) {
            render(f, w, px);
        }
        c.drawBitmap(layer, null, full, bitmapPaint);
        if (!hideTop) {
            rect.set(-2.5f, -Theme.TICK_OUT, 2.5f, -Theme.TICK_IN);
            c.drawRoundRect(rect, 2.5f, 2.5f, tickMajor);
        }
        if (!hideBottom) {
            rect.set(-2.5f, Theme.TICK_IN, 2.5f, Theme.TICK_OUT);
            c.drawRoundRect(rect, 2.5f, 2.5f, tickMajor);
        }
    }

    /** Hands 92 % Ivory without outline, Clay second hand, Ivory centre ring. */
    void drawHands(Canvas c, Frame f) {
        float h = f.hour12;
        float m = f.minute;
        float s = f.second;
        hand(c, (h + m / 60f) * 30f, 8f, 112f, 12f, hand);
        hand(c, (m + s / 60f) * 6f, 6f, 190f, 12f, hand);
        hand(c, s * 6f, 2f, 200f, 36f, second);
        c.drawCircle(0f, 0f, 8f, capFill);
        c.drawCircle(0f, 0f, 6.5f, capRing);
    }

    private void hand(Canvas c, float deg, float w, float len, float tail, Paint p) {
        c.save();
        c.rotate(deg);
        rect.set(-w / 2f, -len, w / 2f, tail);
        c.drawRoundRect(rect, w / 2f, w / 2f, p);
        c.restore();
    }

    // ------------------------------------------------------------- layer --

    private void render(Frame f, Weather.Data w, int px) {
        if (layer == null || px != layerPx) {
            layer = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            layerCanvas = new Canvas(layer);
            layerPx = px;
        }
        layer.eraseColor(0);
        Canvas c = layerCanvas;
        c.save();
        float k = px / (2 * Theme.RIM);
        c.scale(k, k);
        c.translate(Theme.RIM, Theme.RIM);
        for (int i = 0; i < 60; i++) {
            if (i == 0 || i == 30) continue;            // drawn per frame (the pills may cover them)
            c.save();
            c.rotate(i * 6f);
            if (i % 5 == 0) {
                rect.set(-2.5f, -Theme.TICK_OUT, 2.5f, -Theme.TICK_IN);
                c.drawRoundRect(rect, 2.5f, 2.5f, tickMajor);
            } else {
                rect.set(-1f, -Theme.TICK_OUT, 1f, -Theme.TICK_OUT + 8f);
                c.drawRoundRect(rect, 1f, 1f, tickMinor);
            }
            c.restore();
        }
        c.drawCircle(0f, -COMP_D, COMP_R, disc);
        c.drawCircle(-COMP_D, 0f, COMP_R, disc);
        c.drawCircle(COMP_D, 0f, COMP_R, disc);
        c.drawCircle(0f, COMP_D, COMP_R, disc);
        drawSun(c, 0f, -COMP_D, w, f);
        drawWeather(c, -COMP_D, 0f, w);
        drawRain(c, COMP_D, 0f, w);
        drawDate(c, 0f, COMP_D, f);
        c.restore();
        layerMinute = f.minuteKey;
        layerData = w;
        layerValid = true;
    }

    private void drawSun(Canvas c, float cx, float cy, Weather.Data w, Frame f) {
        icons.draw(c, R.drawable.icon_sun_horizon, cx, cy - 22.8f, 26f, Theme.IVORY);
        String v = NONE;
        int lbl = R.string.sun;
        if (w != null) {
            long t;
            if (f.now < w.sunrise) {
                t = w.sunrise;
                lbl = R.string.sunrise;
            } else if (f.now < w.sunset) {
                t = w.sunset;
                lbl = R.string.sunset;
            } else {
                t = w.sunriseTomorrow;
                lbl = R.string.sunrise;
            }
            if (t > 0) v = f.hhmm(t);
        }
        c.drawText(v, cx, cy + 13.9f, value);
        c.drawText(fit(ctx.getString(lbl), label, 108f), cx, cy + 32.8f, label);
    }

    /** Index of today's forecast (the first day if the data is from an earlier day). */
    private static int today(Weather.Data w) {
        int i = w.day(0);
        return i >= 0 ? i : 0;
    }

    /** "-1°" with a real minus sign (U+2212): easier to tell from a dash at 1-2 m. */
    private static String deg(double v) {
        return (Math.round(v) + "°").replace('-', '\u2212');
    }

    private void drawWeather(Canvas c, float cx, float cy, Weather.Data w) {
        c.drawText(w == null ? NONE : Math.round(w.temp) + "°", cx, cy - 5.9f, serifM);
        if (w != null && w.dayMax.length > 0) {
            int d = today(w);
            c.drawText("↑" + deg(w.dayMax[d]) + "  ↓" + deg(w.dayMin[d]), cx, cy + 13.0f, small);
        }
        int cond = w != null ? Weather.label(w.code)
                : Weather.hasLocation(ctx) ? R.string.weather_loading : R.string.weather_no_location;
        c.drawText(fit(ctx.getString(cond), label, 124f), cx, cy + 30.2f, label);
    }

    private void drawRain(Canvas c, float cx, float cy, Weather.Data w) {
        int rain = w == null || w.dayRain.length == 0 ? -1 : Math.min(100, w.dayRain[today(w)]);
        rect.set(cx - 49f, cy - 49f, cx + 49f, cy + 49f);
        c.drawCircle(cx, cy, 49f, rainTrack);
        if (rain > 0) c.drawArc(rect, -90f, 360f * rain / 100f, false, rainArc);
        c.drawText(rain < 0 ? NONE : ctx.getString(R.string.rain_percent, rain), cx, cy - 0.1f, value);
        c.drawText(fit(ctx.getString(R.string.rain), label, 84f), cx, cy + 18.8f, label);
    }

    private void drawDate(Canvas c, float cx, float cy, Frame f) {
        c.drawText(f.weekday(f.now), cx, cy - 26.1f, label);
        c.drawText(String.valueOf(f.dayOfMonth()), cx, cy + 15.6f, serifL);
        c.drawText(f.month(f.now), cx, cy + 35.3f, label);
    }

    static String fit(String s, TextPaint p, float maxW) {
        return TextUtils.ellipsize(s, p, maxW, TextUtils.TruncateAt.END).toString();
    }
}
