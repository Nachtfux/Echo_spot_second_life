package ai.pocket.spotclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;

import java.util.Locale;

/**
 * Running timer and the next alarm (board U11-Timer), drawn below the hands: the countdown arc
 * on r 222 (inside the light ring, outside the ticks) with the remaining time in a pill at the
 * top (y 34-74), and the alarm, snooze or missed alarm in a pill at the bottom (y 408-444). At
 * night the arc and pill are Clay on black and the alarm moves into the night face's text line.
 * Texts are rebuilt only when their value changes.
 */
final class TimerLayer {
    private static final float TOP_Y0 = -206f;
    private static final float TOP_Y1 = -166f;
    private static final float BOTTOM_Y0 = 168f;
    private static final float BOTTOM_Y1 = 204f;

    private final Context ctx;
    private final Icons icons;

    /** A timer runs. */
    boolean timer;
    /** The bottom pill (snooze, alarm or missed alarm) is shown on the day face. */
    boolean pill;
    /** Line for the night face ("Wecker 06:30"), or null. */
    String nightLine;

    private float fraction;
    private long timerSec = -1;
    private String timerText = "";
    private float timerTextW;

    private long keySnooze = -1;
    private long keyAt = -1;
    private int keyRepeat = -1;
    private long keyMissed = -1;
    private Locale keyLocale;
    private String pillText;
    private int pillIcon;
    private float pillTextW;

    private final Paint track = Theme.stroke(Theme.TIMER_W);
    private final Paint progress = Theme.arc(Theme.TIMER_W);
    private final Paint pillFill = Theme.fill();
    private final Paint pillLine = Theme.stroke(1f);
    private final TextPaint timeText = Theme.text(Theme.SANS_MEDIUM, Theme.TEXT, Theme.IVORY, Paint.Align.LEFT);
    private final TextPaint alarmText = Theme.text(Theme.SANS_MEDIUM, Theme.SECONDARY, Theme.IVORY, Paint.Align.LEFT);
    private final RectF rect = new RectF();
    private final RectF arcRect = new RectF(-Theme.TIMER_R, -Theme.TIMER_R, Theme.TIMER_R, Theme.TIMER_R);

    TimerLayer(Context ctx, Icons icons) {
        this.ctx = ctx;
        this.icons = icons;
        alarmText.setLetterSpacing(1f / Theme.SECONDARY);
    }

    /** Reads timer, alarm, snooze and missed alarm (SharedPreferences reads, no allocation unless a text changes). */
    void update(Frame f) {
        long end = Timers.timerEnd(ctx);
        timer = end > 0;
        if (timer) {
            long total = Math.max(1L, Timers.timerTotal(ctx));
            long left = end - f.now;
            fraction = Math.max(0f, Math.min(1f, left / (float) total));
            long sec = (left + 999) / 1000;
            if (sec != timerSec) {
                timerSec = sec;
                timerText = UiText.remaining(left);
                timerTextW = timeText.measureText(timerText);
            }
            f.wakeAt(f.up + 1000 - (f.now % 1000));     // the remaining time ticks, at night too
        }

        long snooze = Timers.snoozeAt(ctx);
        long at = Timers.alarmAt(ctx);
        int repeat = at > 0 ? Timers.alarmRepeat(ctx) : 0;
        long missed = Timers.missedAt(ctx);
        if (snooze != keySnooze || at != keyAt || repeat != keyRepeat || missed != keyMissed || f.locale != keyLocale) {
            keySnooze = snooze;
            keyAt = at;
            keyRepeat = repeat;
            keyMissed = missed;
            keyLocale = f.locale;
            rebuildPill(f, snooze, at, repeat, missed);
        }
        pill = pillText != null;
    }

    private void rebuildPill(Frame f, long snooze, long at, int repeat, long missed) {
        if (snooze > 0) {
            String t = f.hhmm(snooze);
            pillIcon = R.drawable.icon_snooze;
            pillText = ctx.getString(R.string.pill_snooze, t);
            nightLine = ctx.getString(R.string.night_snooze, t);
        } else if (at > 0) {
            String t = f.hhmm(at);
            String days = AlarmMath.repeatLabel(repeat, ctx.getString(R.string.repeat_daily),
                    ctx.getString(R.string.days_short).split(","));
            pillIcon = R.drawable.icon_alarm;
            pillText = days.isEmpty() ? ctx.getString(R.string.pill_alarm_once, t)
                    : ctx.getString(R.string.pill_alarm_repeat, t, days.toUpperCase(f.locale));
            nightLine = ctx.getString(R.string.night_alarm, t);
        } else if (missed > 0) {
            String t = f.hhmm(missed);
            pillIcon = R.drawable.icon_alarm;
            pillText = ctx.getString(R.string.pill_missed, t);
            nightLine = ctx.getString(R.string.night_missed, t);
        } else {
            pillText = null;
            nightLine = null;
        }
        if (pillText != null) {
            pillText = FacePainter.fit(pillText, alarmText, 200f);
            pillTextW = alarmText.measureText(pillText);
        }
    }

    /** Day face: arc, remaining-time pill, alarm pill. */
    void drawDay(Canvas c) {
        if (timer) {
            track.setColor(Theme.alpha(Theme.IVORY, Theme.A12));
            progress.setColor(Theme.CLAY);
            drawArc(c);
            drawTimerPill(c, Theme.SURFACE, Theme.alpha(Theme.CLAY, Theme.A70), Theme.CLAY, Theme.IVORY);
        }
        if (pill) {
            float w = Math.max(180f, 16f + 6f + pillTextW + 40f);
            rect.set(-w / 2f, BOTTOM_Y0, w / 2f, BOTTOM_Y1);
            pillFill.setColor(Theme.SURFACE);
            c.drawRoundRect(rect, 18f, 18f, pillFill);
            float x0 = -(16f + 6f + pillTextW) / 2f;
            float cy = (BOTTOM_Y0 + BOTTOM_Y1) / 2f;
            icons.draw(c, pillIcon, x0 + 8f, cy, 16f, Theme.GRAY);
            alarmText.setColor(Theme.IVORY);
            c.drawText(pillText, x0 + 22f, Theme.baseline(cy, Theme.SECONDARY), alarmText);
        }
    }

    /** Night face: Clay arc and pill on black (the alarm is in the night face's line). */
    void drawNight(Canvas c) {
        if (!timer) return;
        track.setColor(Theme.alpha(Theme.CLAY_DARK, Theme.A40));
        progress.setColor(Theme.NIGHT);
        drawArc(c);
        drawTimerPill(c, Theme.BLACK, Theme.alpha(Theme.CLAY_DARK, Theme.A70), Theme.CLAY_DARK, Theme.NIGHT);
    }

    /** Now-playing face: only the remaining-time pill (the cover's progress uses the rim). */
    void drawTop(Canvas c) {
        if (timer) drawTimerPill(c, Theme.SURFACE, Theme.alpha(Theme.CLAY, Theme.A70), Theme.CLAY, Theme.IVORY);
    }

    private void drawArc(Canvas c) {
        c.drawCircle(0f, 0f, Theme.TIMER_R, track);
        if (fraction > 0f) c.drawArc(arcRect, -90f, 360f * fraction, false, progress);
    }

    private void drawTimerPill(Canvas c, int fill, int line, int iconColor, int textColor) {
        float content = 18f + 6f + timerTextW;
        float w = Math.max(124f, content + 32f);
        rect.set(-w / 2f, TOP_Y0, w / 2f, TOP_Y1);
        pillFill.setColor(fill);
        c.drawRoundRect(rect, 20f, 20f, pillFill);
        rect.inset(-0.5f, -0.5f);
        pillLine.setColor(line);
        c.drawRoundRect(rect, 20.5f, 20.5f, pillLine);
        float x0 = -content / 2f;
        float cy = (TOP_Y0 + TOP_Y1) / 2f;
        icons.draw(c, R.drawable.icon_timer, x0 + 9f, cy, 18f, iconColor);
        timeText.setColor(textColor);
        c.drawText(timerText, x0 + 24f, Theme.baseline(cy, Theme.TEXT), timeText);
    }
}
