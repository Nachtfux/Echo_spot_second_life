package ai.pocket.spotclock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Alarm times without Android: next occurrence of a wall-clock time with a repeat mask
 * (bit0 = Monday … bit6 = Sunday, 0 = once), day offsets and the repeat label.
 * Host-tested by apps/clock/test.sh.
 */
final class AlarmMath {
    static final int ONCE = 0;
    static final int DAILY = 0x7F;
    static final int WEEKDAYS = 0x1F;
    static final int WEEKENDS = 0x60;

    private AlarmMath() {}

    /** Bit of an ISO weekday (1 = Monday … 7 = Sunday). */
    static int bit(int isoDay) {
        return 1 << (isoDay - 1);
    }

    static boolean validTime(int hour, int minute) {
        return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59;
    }

    /**
     * First instant strictly after {@code afterMs} at which the local time is hour:minute on a
     * day of {@code repeat} (0 = any day). A time that does not exist (spring forward) moves
     * forward by the gap (02:30 -> 03:30); a time that exists twice (fall back) counts once,
     * at its first instance. Returns -1 for an invalid time.
     */
    static long next(long afterMs, int hour, int minute, int repeat, ZoneId zone) {
        if (!validTime(hour, minute)) return -1;
        repeat &= DAILY;
        LocalTime t = LocalTime.of(hour, minute);
        LocalDate d = Instant.ofEpochMilli(afterMs).atZone(zone).toLocalDate();
        for (int i = 0; i <= 8; i++) {
            LocalDate day = d.plusDays(i);
            if (repeat != ONCE && (repeat & bit(day.getDayOfWeek().getValue())) == 0) continue;
            long ms = ZonedDateTime.of(day, t, zone).toInstant().toEpochMilli();
            if (ms > afterMs) return ms;
        }
        return -1;
    }

    /** Calendar days from the local date of nowMs to that of atMs (0 = today, 1 = tomorrow). */
    static int dayOffset(long nowMs, long atMs, ZoneId zone) {
        LocalDate a = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate();
        LocalDate b = Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate();
        return (int) ChronoUnit.DAYS.between(a, b);
    }

    /**
     * Short label of a repeat mask: "" for once, {@code daily} for every day, otherwise runs
     * of days ("Mo–Fr", "Sa, So", "Mo, Mi, Fr"). {@code days} = 7 short names, Monday first.
     */
    static String repeatLabel(int repeat, String daily, String[] days) {
        repeat &= DAILY;
        if (repeat == ONCE) return "";
        if (repeat == DAILY) return daily;
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < 7) {
            if ((repeat & (1 << i)) == 0) {
                i++;
                continue;
            }
            int j = i;
            while (j + 1 < 7 && (repeat & (1 << (j + 1))) != 0) j++;
            if (sb.length() > 0) sb.append(", ");
            if (j - i >= 2) {
                sb.append(days[i]).append('–').append(days[j]);
            } else {
                sb.append(days[i]);
                if (j > i) sb.append(", ").append(days[j]);
            }
            i = j + 1;
        }
        return sb.toString();
    }
}
