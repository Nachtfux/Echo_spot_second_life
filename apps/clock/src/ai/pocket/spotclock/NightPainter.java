package ai.pocket.spotclock;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;

/**
 * Night face (board U11-Nacht) for a dark room at 5 % backlight: black ground, everything in
 * Clay at full strength (Clay dark for the secondary line), no second hand, no blue or white.
 * Hour dots r 5, temperature on top, the next alarm below. A tap shows the time in digits for
 * 3 s instead of opening the bright apps screen.
 */
final class NightPainter {
    private static final long TIME_MS = 3000;

    private final Paint dots = Theme.fill();
    private final Paint hands = Theme.fill();
    private final Paint capRing = Theme.fill();
    private final TextPaint temp = Theme.text(Theme.SERIF, Theme.DISPLAY_M, Theme.NIGHT, Paint.Align.CENTER);
    private final TextPaint line = Theme.text(Theme.SANS_MEDIUM, Theme.TEXT, Theme.CLAY_DARK, Paint.Align.CENTER);
    private final TextPaint digits = Theme.text(Theme.SERIF, Theme.DISPLAY_L, Theme.NIGHT, Paint.Align.CENTER);
    private final RectF rect = new RectF();

    private long timeFrom = -1;
    private Weather.Data keyData;
    private boolean keyNone = true;
    private String tempText;
    private long keyMinute = Long.MIN_VALUE;
    private String timeText = "";

    NightPainter() {
        dots.setColor(Theme.NIGHT);
        capRing.setColor(Theme.BLACK);
    }

    /** Tap: show the time big for 3 s. */
    void showTime(long up) {
        if (timeFrom >= 0 && up - timeFrom < TIME_MS) timeFrom = up - Theme.FADE_MS;   // already shown: extend
        else timeFrom = up;
    }

    void draw(Canvas c, Frame f, TimerLayer timer) {
        for (int i = 0; i < 12; i++) {
            if (i == 0 && timer.timer) continue;                // under the timer pill
            c.save();
            c.rotate(i * 30f);
            c.drawCircle(0f, -206f, 5f, dots);
            c.restore();
        }
        Weather.Data w = Weather.data;
        if (w != keyData || keyNone != (w == null)) {
            keyData = w;
            keyNone = w == null;
            tempText = w == null ? null : Math.round(w.temp) + "°";
        }
        if (tempText != null) c.drawText(tempText, 0f, -94.8f, temp);
        if (timer.nightLine != null) c.drawText(timer.nightLine, 0f, 94.9f, line);
        timer.drawNight(c);

        float a = 0f;
        long t = f.up - timeFrom;
        if (timeFrom >= 0 && t < TIME_MS) {
            a = Math.min(1f, Math.min(t / (float) Theme.FADE_MS, (TIME_MS - t) / (float) Theme.FADE_MS));
            if (a < 1f) f.animate();
            else f.wakeAt(timeFrom + TIME_MS - Theme.FADE_MS);
        }
        if (a < 1f) {
            int hc = Theme.alpha(Theme.NIGHT, 1f - a);
            hands.setColor(hc);
            hand(c, (f.hour12 + f.minute / 60f) * 30f, 10f, 124f, 12f);
            hand(c, f.minute * 6f, 8f, 192f, 12f);
            capRing.setAlpha(Math.round(255 * (1f - a)));
            c.drawCircle(0f, 0f, 12f, capRing);
            c.drawCircle(0f, 0f, 9f, hands);
        }
        if (a > 0f) {
            if (f.minuteKey != keyMinute) {
                keyMinute = f.minuteKey;
                timeText = f.hhmm(f.now);
            }
            digits.setColor(Theme.alpha(Theme.NIGHT, a));
            c.drawText(timeText, 0f, Theme.baseline(0f, Theme.DISPLAY_L), digits);
        }
    }

    private void hand(Canvas c, float deg, float w, float len, float tail) {
        c.save();
        c.rotate(deg);
        rect.set(-w / 2f, -len, w / 2f, tail);
        c.drawRoundRect(rect, w / 2f, w / 2f, hands);
        c.restore();
    }
}
