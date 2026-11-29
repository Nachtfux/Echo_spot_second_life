package ai.pocket.spotclock;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Host self-test for {@link AlarmMath}, run by apps/clock/test.sh; exits 1 on a failure. */
public final class AlarmMathTest {
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final String[] DE = {"Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"};
    private static int failed;
    private static int passed;

    public static void main(String[] args) {
        onceTodayTomorrow();
        midnight();
        repeatMasks();
        springForward();
        fallBack();
        dayOffsets();
        labels();
        System.out.println("AlarmMathTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** Epoch ms of a Berlin time with its offset ("2026-10-25T02:30:00+02:00" = first 02:30). */
    private static long at(String local) {
        return ZonedDateTime.parse(local + "[Europe/Berlin]").toInstant().toEpochMilli();
    }

    private static String show(long ms) {
        return ms < 0 ? String.valueOf(ms) : java.time.Instant.ofEpochMilli(ms).atZone(BERLIN).toOffsetDateTime().toString();
    }

    private static void eq(String what, long want, long got) {
        if (want == got) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + what + ": want " + show(want) + ", got " + show(got));
        }
    }

    private static void eq(String what, String want, String got) {
        if (want.equals(got)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + what + ": want '" + want + "', got '" + got + "'");
        }
    }

    private static void onceTodayTomorrow() {
        long morning = at("2026-11-30T05:00:00+01:00");
        eq("once later today", at("2026-11-30T06:30:00+01:00"), AlarmMath.next(morning, 6, 30, 0, BERLIN));
        long late = at("2026-11-30T07:00:00+01:00");
        eq("once passed -> tomorrow", at("2026-12-01T06:30:00+01:00"), AlarmMath.next(late, 6, 30, 0, BERLIN));
        long exact = at("2026-11-30T06:30:00+01:00");
        eq("once exactly now -> tomorrow", at("2026-12-01T06:30:00+01:00"), AlarmMath.next(exact, 6, 30, 0, BERLIN));
        eq("invalid hour", -1, AlarmMath.next(morning, 24, 0, 0, BERLIN));
        eq("invalid minute", -1, AlarmMath.next(morning, 6, 60, 0, BERLIN));
    }

    private static void midnight() {
        long beforeMidnight = at("2026-12-31T23:59:00+01:00");
        eq("00:00 at 23:59 -> next year", at("2027-01-01T00:00:00+01:00"), AlarmMath.next(beforeMidnight, 0, 0, 0, BERLIN));
        long midnight = at("2027-01-01T00:00:00+01:00");
        eq("23:59 at 00:00 -> same day", at("2027-01-01T23:59:00+01:00"), AlarmMath.next(midnight, 23, 59, 0, BERLIN));
        eq("00:00 at 00:00 -> next day", at("2027-01-02T00:00:00+01:00"), AlarmMath.next(midnight, 0, 0, 0, BERLIN));
        eq("00:00 at 23:59 offset", 1, AlarmMath.dayOffset(beforeMidnight, at("2027-01-01T00:00:00+01:00"), BERLIN));
    }

    private static void repeatMasks() {
        // 2026-11-27 is a Friday, 2026-11-30 a Monday.
        long friMorning = at("2026-11-27T08:00:00+01:00");
        eq("weekdays from Friday after the time -> Monday",
                at("2026-11-30T06:30:00+01:00"), AlarmMath.next(friMorning, 6, 30, AlarmMath.WEEKDAYS, BERLIN));
        long friEarly = at("2026-11-27T05:00:00+01:00");
        eq("weekdays on Friday before the time -> today",
                at("2026-11-27T06:30:00+01:00"), AlarmMath.next(friEarly, 6, 30, AlarmMath.WEEKDAYS, BERLIN));
        long mon = at("2026-11-30T12:00:00+01:00");
        eq("weekends from Monday -> Saturday",
                at("2026-12-05T09:00:00+01:00"), AlarmMath.next(mon, 9, 0, AlarmMath.WEEKENDS, BERLIN));
        long wed = at("2026-12-02T07:00:00+01:00");
        int wedOnly = AlarmMath.bit(3);
        eq("Wednesday only, passed -> next week",
                at("2026-12-09T06:30:00+01:00"), AlarmMath.next(wed, 6, 30, wedOnly, BERLIN));
        long wedEarly = at("2026-12-02T06:00:00+01:00");
        eq("Wednesday only, ahead -> today",
                at("2026-12-02T06:30:00+01:00"), AlarmMath.next(wedEarly, 6, 30, wedOnly, BERLIN));
        long sunNight = at("2026-11-29T23:00:00+01:00");
        eq("Sunday only at Sunday 23:00 for 22:00 -> next Sunday",
                at("2026-12-06T22:00:00+01:00"), AlarmMath.next(sunNight, 22, 0, AlarmMath.bit(7), BERLIN));
        eq("daily after the time -> tomorrow",
                at("2026-12-01T06:30:00+01:00"), AlarmMath.next(mon, 6, 30, AlarmMath.DAILY, BERLIN));
        eq("bits above Sunday are ignored",
                at("2026-12-01T06:30:00+01:00"), AlarmMath.next(mon, 6, 30, 0x80 | AlarmMath.DAILY, BERLIN));
        eq("only bits above Sunday = once",
                at("2026-12-01T06:30:00+01:00"), AlarmMath.next(mon, 6, 30, 0x80, BERLIN));
        // After a repeating alarm rang: the next one is a day later, not the same instant.
        long rang = at("2026-12-01T06:30:00+01:00");
        eq("repeat after ringing -> next day",
                at("2026-12-02T06:30:00+01:00"), AlarmMath.next(rang, 6, 30, AlarmMath.DAILY, BERLIN));
    }

    /** 2026-03-29: 02:00 CET -> 03:00 CEST, 02:00–02:59 does not exist. */
    private static void springForward() {
        long sat = at("2026-03-28T23:00:00+01:00");
        eq("02:30 in the gap -> 03:30 CEST", at("2026-03-29T03:30:00+02:00"), AlarmMath.next(sat, 2, 30, 0, BERLIN));
        long satMorning = at("2026-03-28T08:00:00+01:00");
        long sun7 = AlarmMath.next(satMorning, 7, 0, AlarmMath.DAILY, BERLIN);
        eq("daily 07:00 across spring forward", at("2026-03-29T07:00:00+02:00"), sun7);
        eq("07:00 to 07:00 over spring forward is 23 h",
                23L * 3600_000L, sun7 - at("2026-03-28T07:00:00+01:00"));
        long sunAfter = at("2026-03-29T03:10:00+02:00");
        eq("02:30 asked at 03:10 CEST -> moved instance 03:30 today",
                at("2026-03-29T03:30:00+02:00"), AlarmMath.next(sunAfter, 2, 30, AlarmMath.DAILY, BERLIN));
        long sunLater = at("2026-03-29T04:00:00+02:00");
        eq("02:30 after the moved instance -> Monday 02:30 CEST",
                at("2026-03-30T02:30:00+02:00"), AlarmMath.next(sunLater, 2, 30, AlarmMath.DAILY, BERLIN));
        eq("gap day offset", 1, AlarmMath.dayOffset(sat, at("2026-03-29T03:30:00+02:00"), BERLIN));
    }

    /** 2026-10-25: 03:00 CEST -> 02:00 CET, 02:00–02:59 exists twice. */
    private static void fallBack() {
        long sat = at("2026-10-25T00:00:00+02:00");
        long first = at("2026-10-25T02:30:00+02:00");
        eq("02:30 in the overlap -> first instance (CEST)", first, AlarmMath.next(sat, 2, 30, 0, BERLIN));
        eq("daily 02:30 rings once in the overlap",
                at("2026-10-26T02:30:00+01:00"), AlarmMath.next(first, 2, 30, AlarmMath.DAILY, BERLIN));
        long between = at("2026-10-25T02:10:00+01:00");   // second pass through 02:xx (CET)
        eq("asked during the repeated hour -> tomorrow",
                at("2026-10-26T02:30:00+01:00"), AlarmMath.next(between, 2, 30, 0, BERLIN));
        long satMorning = at("2026-10-24T08:00:00+02:00");
        long sun7 = AlarmMath.next(satMorning, 7, 0, AlarmMath.DAILY, BERLIN);
        eq("daily 07:00 across fall back", at("2026-10-25T07:00:00+01:00"), sun7);
        eq("07:00 to 07:00 over fall back is 25 h", 25L * 3600_000L, sun7 - at("2026-10-24T07:00:00+02:00"));
    }

    private static void dayOffsets() {
        long now = at("2026-11-29T22:00:00+01:00");
        eq("same day", 0, AlarmMath.dayOffset(now, at("2026-11-29T23:30:00+01:00"), BERLIN));
        eq("tomorrow", 1, AlarmMath.dayOffset(now, at("2026-11-30T06:30:00+01:00"), BERLIN));
        eq("in three days", 3, AlarmMath.dayOffset(now, at("2026-12-02T06:30:00+01:00"), BERLIN));
    }

    private static void labels() {
        eq("once", "", AlarmMath.repeatLabel(0, "täglich", DE));
        eq("daily", "täglich", AlarmMath.repeatLabel(0x7F, "täglich", DE));
        eq("weekdays", "Mo–Fr", AlarmMath.repeatLabel(0x1F, "täglich", DE));
        eq("weekends", "Sa, So", AlarmMath.repeatLabel(0x60, "täglich", DE));
        eq("Mon Wed Fri", "Mo, Mi, Fr", AlarmMath.repeatLabel(0x15, "täglich", DE));
        eq("Mon-Thu", "Mo–Do", AlarmMath.repeatLabel(0x0F, "täglich", DE));
        eq("Mon Tue", "Mo, Di", AlarmMath.repeatLabel(0x03, "täglich", DE));
        eq("Mon + Fri-Sun", "Mo, Fr–So", AlarmMath.repeatLabel(0x71, "täglich", DE));
        eq("single day", "So", AlarmMath.repeatLabel(AlarmMath.bit(7), "täglich", DE));
    }
}
