package ai.pocket.spotclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;

import java.util.Locale;

/**
 * A timer or alarm rings (boards U11-TimerKlingelt, U11-Wecker): Clay pulse rings, label and
 * time at the top, a big Clay Stop disc in the middle, the voice / button hint below; alarms
 * also get the Snooze pill. No card is ever drawn over this face. Texts are rebuilt when what
 * rings, the command word or the minute changes.
 */
final class RingingPainter {
    static final float TIMER_STOP_R = 80f;
    static final float ALARM_STOP_R = 75f;
    /** Snooze pill, board y 336-388. */
    static final float SNOOZE_Y0 = 96f;
    static final float SNOOZE_Y1 = 148f;

    private final Context ctx;

    private String keyKind;
    private long keyAt = -1;
    private long keyMinute = Long.MIN_VALUE;
    private Locale keyLocale;
    private String keyWake;
    private Weather.Data keyData;

    private boolean alarm;
    private String top;
    private String big;
    private String sub;
    private String hint1;
    private String hint2;
    private String stop;
    private String snooze;
    private float snoozeW = 180f;

    private final Paint pulse = Theme.stroke(6f);
    private final Paint stopFill = Theme.fill();
    private final Paint halo = Theme.stroke(8f);
    private final Paint pillFill = Theme.fill();
    private final Paint pillLine = Theme.stroke(2f);
    private final TextPaint label = Theme.label(Theme.CLAY, Paint.Align.CENTER);
    private final TextPaint time = Theme.text(Theme.SERIF, Theme.DISPLAY_L, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint stopText = Theme.text(Theme.SANS_MEDIUM, Theme.DISPLAY_M, Theme.SLATE, Paint.Align.CENTER);
    private final TextPaint pillText = Theme.text(Theme.SANS_MEDIUM, Theme.TEXT, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint say = Theme.text(Theme.SANS, Theme.TEXT, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint hint = Theme.text(Theme.SANS, Theme.SECONDARY, Theme.GRAY, Paint.Align.CENTER);
    private final RectF rect = new RectF();

    RingingPainter(Context ctx) {
        this.ctx = ctx;
        stopFill.setColor(Theme.CLAY);
        halo.setColor(Theme.alpha(Theme.CLAY, Theme.STOP_HALO));
        pillFill.setColor(Theme.SURFACE);
        pillLine.setColor(Theme.alpha(Theme.IVORY, Theme.A40));
    }

    float stopRadius() {
        return alarm ? ALARM_STOP_R : TIMER_STOP_R;
    }

    /** Tap on the Stop disc (with a little slop). */
    boolean onStop(float x, float y) {
        float r = stopRadius() + 8f;
        return x * x + y * y <= r * r;
    }

    /** Tap on the Snooze pill (alarms only). */
    boolean onSnooze(float x, float y) {
        return alarm && Math.abs(x) <= snoozeW / 2f + 8f && y >= SNOOZE_Y0 - 8f && y <= SNOOZE_Y1 + 8f;
    }

    void draw(Canvas c, Frame f) {
        String kind = RingService.ringing;
        long at = RingService.ringAt;
        String wake = VoiceLink.wakeWord(ctx);
        boolean isAlarm = !Timers.TIMER.equals(kind);
        Weather.Data w = Weather.data;
        if (!eq(kind, keyKind) || at != keyAt || !wake.equals(keyWake) || f.locale != keyLocale
                || (isAlarm && (f.minuteKey != keyMinute || w != keyData))) {
            keyKind = kind;
            keyAt = at;
            keyWake = wake;
            keyLocale = f.locale;
            keyMinute = f.minuteKey;
            keyData = w;
            prepare(f, isAlarm, wake, w);
        }

        long up = f.up;
        c.save();
        // The pulses keep their motion but do not run through the label/time lines and the hints.
        c.clipOutRect(-165f, 100f, 165f, 160f);
        c.clipOutRect(-160f, -185f, 160f, -90f);
        if (!Theme.motion()) {
            pulse.setStrokeWidth(5f);
            pulse.setColor(Theme.alpha(Theme.CLAY, 0.7f));
            c.drawCircle(0f, 0f, Theme.RIM - 3f, pulse);
        } else if (alarm) {
            ring(c, up, 2200L, 0L);
        } else {
            ring(c, up, 1600L, 0L);
            ring(c, up, 1600L, 800L);
        }
        c.restore();

        if (alarm) {
            c.drawText(top, 0f, -165.8f, label);
            c.drawText(big, 0f, -121.2f, time);
            if (sub != null) c.drawText(sub, 0f, -97.6f, hint);
        } else {
            c.drawText(top, 0f, -157.8f, label);
            c.drawText(big, 0f, -111.2f, time);
        }

        float r = stopRadius();
        if (!alarm) c.drawCircle(0f, 0f, r + 4f, halo);
        c.drawCircle(0f, 0f, r, stopFill);
        c.drawText(stop, 0f, Theme.baseline(0f, Theme.DISPLAY_M), stopText);

        if (alarm) {
            rect.set(-snoozeW / 2f, SNOOZE_Y0, snoozeW / 2f, SNOOZE_Y1);
            c.drawRoundRect(rect, 26f, 26f, pillFill);
            rect.inset(1f, 1f);
            c.drawRoundRect(rect, 25f, 25f, pillLine);
            c.drawText(snooze, 0f, Theme.baseline((SNOOZE_Y0 + SNOOZE_Y1) / 2f, Theme.TEXT), pillText);
            if (hint1 != null) c.drawText(hint1, 0f, 173.2f, hint);
        } else {
            if (hint1 != null) c.drawText(hint1, 0f, 128.9f, say);
            if (hint2 != null) c.drawText(hint2, 0f, 153.2f, hint);
        }
        f.animate();
    }

    /** CSS-like pulse: a Clay ring from 55 % to 100 % of the screen, fading out (ease-out). */
    private void ring(Canvas c, long up, long period, long offset) {
        float p = ((up + period - offset) % period) / (float) period;
        float e = 1f - (1f - p) * (1f - p);
        float s = 0.55f + 0.45f * e;
        pulse.setStrokeWidth(6f * s);
        pulse.setColor(Theme.alpha(Theme.CLAY, 0.7f * (1f - e)));
        c.drawCircle(0f, 0f, (Theme.RIM - 3f) * s, pulse);
    }

    private void prepare(Frame f, boolean isAlarm, String wake, Weather.Data w) {
        alarm = isAlarm;
        boolean voice = !wake.isEmpty() || VoiceLink.isInstalled(ctx);
        stop = FacePainter.fit(ctx.getString(R.string.ring_stop), stopText, 2 * stopRadius() - 24f);
        if (isAlarm) {
            String days = AlarmMath.repeatLabel(Timers.alarmRepeat(ctx), ctx.getString(R.string.repeat_daily),
                    ctx.getString(R.string.days_short).split(","));
            top = days.isEmpty() ? ctx.getString(R.string.ring_alarm)
                    : ctx.getString(R.string.ring_alarm_days, days.toUpperCase(f.locale));
            big = f.hhmm(f.now);
            int g = UiText.greeting(f.hour);
            String greet = ctx.getString(g == 0 ? R.string.greeting_morning : g == 1 ? R.string.greeting_day : R.string.greeting_evening);
            sub = w == null ? greet : ctx.getString(R.string.ring_greeting_weather, greet, (int) Math.round(w.temp),
                    ctx.getString(Weather.label(w.code)).toLowerCase(f.locale));
            sub = FacePainter.fit(sub, hint, 300f);
            snooze = FacePainter.fit(ctx.getString(R.string.ring_snooze_min, Timers.DEFAULT_SNOOZE_MIN), pillText, 240f);
            snoozeW = Math.max(180f, pillText.measureText(snooze) + 40f);
            hint1 = !wake.isEmpty() ? ctx.getString(R.string.ring_alarm_voice, wake)
                    : voice ? ctx.getString(R.string.ring_button_stops) : null;
            if (hint1 != null) hint1 = FacePainter.fit(hint1, hint, 320f);
            hint2 = null;
        } else {
            String len = UiText.timerLength(Timers.lastTimerTotal, ctx.getString(R.string.dur_sec),
                    ctx.getString(R.string.dur_min_sec), ctx.getString(R.string.dur_min),
                    ctx.getString(R.string.dur_hours), ctx.getString(R.string.dur_hours_min));
            top = len.isEmpty() ? ctx.getString(R.string.ring_timer) : ctx.getString(R.string.ring_timer_len, len);
            big = UiText.remaining(0);
            sub = null;
            hint1 = FacePainter.fit(wake.isEmpty() ? ctx.getString(R.string.ring_tap_stop)
                    : ctx.getString(R.string.ring_say_stop, wake), say, 320f);
            hint2 = voice ? FacePainter.fit(ctx.getString(R.string.ring_or_button), hint, 300f) : null;
        }
        top = FacePainter.fit(top, label, 300f);
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }
}
