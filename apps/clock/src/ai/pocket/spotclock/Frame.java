package ai.pocket.spotclock;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Time of the frame being drawn, the date formats, and when the next frame is due. One instance
 * per view, reused for every frame (no allocation per frame). Formats follow the system locale
 * and time zone; both are checked once a minute.
 */
final class Frame {
    /** Wall clock ms. */
    long now;
    /** SystemClock.uptimeMillis(). */
    long up;
    int hour;       // 0..23
    int hour12;     // 0..11
    int minute;
    int second;
    /** Changes every minute: painters re-render cached texts when it moves. */
    long minuteKey = Long.MIN_VALUE;
    Locale locale;
    /** Earliest uptime at which a painter needs the next frame (Long.MAX_VALUE = none). */
    long wake;

    private final Calendar cal = Calendar.getInstance();
    private final Date date = new Date();
    private TimeZone zone;
    private SimpleDateFormat hhmm;
    private SimpleDateFormat weekday;
    private SimpleDateFormat month;

    void begin(long now, long up) {
        this.now = now;
        this.up = up;
        wake = Long.MAX_VALUE;
        long mk = now / 60000L;
        if (mk != minuteKey) {
            minuteKey = mk;
            ensureFormats();
        }
        cal.setTimeInMillis(now);
        hour = cal.get(Calendar.HOUR_OF_DAY);
        hour12 = cal.get(Calendar.HOUR);
        minute = cal.get(Calendar.MINUTE);
        second = cal.get(Calendar.SECOND);
    }

    /** Re-reads locale and time zone (once a minute; the zone lookup allocates). */
    void ensureFormats() {
        Locale l = Locale.getDefault();
        TimeZone tz = TimeZone.getDefault();
        if (l.equals(locale) && tz.equals(zone)) return;
        locale = l;
        zone = tz;
        cal.setTimeZone(tz);
        hhmm = new SimpleDateFormat("HH:mm", l);
        weekday = new SimpleDateFormat("EE", l);
        month = new SimpleDateFormat("MMM", l);
    }

    /** "06:30" (24 h in every language). Allocates: callers cache the result. */
    String hhmm(long ms) {
        date.setTime(ms);
        return hhmm.format(date);
    }

    /** "SO", "MON" (no dot, upper case). Allocates. */
    String weekday(long ms) {
        date.setTime(ms);
        return weekday.format(date).replace(".", "").toUpperCase(locale);
    }

    /** "NOV" (no dot, upper case). Allocates. */
    String month(long ms) {
        date.setTime(ms);
        return month.format(date).replace(".", "").toUpperCase(locale);
    }

    int dayOfMonth() {
        return cal.get(Calendar.DAY_OF_MONTH);
    }

    /** The next frame is needed at uptime {@code at}. */
    void wakeAt(long at) {
        if (at < wake) wake = at;
    }

    /** Something visible animates: next frame in {@link Theme#FRAME_MS}. */
    void animate() {
        wakeAt(up + Theme.FRAME_MS);
    }
}
