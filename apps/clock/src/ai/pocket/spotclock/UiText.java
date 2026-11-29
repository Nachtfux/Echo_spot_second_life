package ai.pocket.spotclock;

import java.util.Locale;

/** Texts of the faces that are computed, not translated (pure Java, host-tested by UiLogicTest). */
final class UiText {
    private UiText() {}

    /** Remaining time of a timer, rounded up to whole seconds: "4:20", "0:05", "1:02:03". */
    static String remaining(long ms) {
        long sec = Math.max(0L, (ms + 999) / 1000);
        if (sec >= 3600) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", sec / 3600, (sec / 60) % 60, sec % 60);
        }
        return String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
    }

    /**
     * Length of a timer for the ringing label: "10 MIN", "2 STD", "1 STD 30 MIN" (the units come
     * from the strings), or "1:30" when it is not whole minutes. "" for an unknown length.
     */
    static String timerLength(long totalMs, String secFmt, String minSecFmt, String minFmt,
                              String hourFmt, String hourMinFmt) {
        long sec = Math.round(totalMs / 1000.0);
        if (sec <= 0) return "";
        if (sec < 60) return String.format(Locale.ROOT, secFmt, sec);
        if (sec % 60 != 0) {
            if (sec < 3600) return String.format(Locale.ROOT, minSecFmt, sec / 60, sec % 60);
            sec = sec / 60 * 60;   // over an hour: whole minutes are enough
        }
        long min = sec / 60;
        if (min < 60) return String.format(Locale.ROOT, minFmt, min);
        if (min % 60 == 0) return String.format(Locale.ROOT, hourFmt, min / 60);
        return String.format(Locale.ROOT, hourMinFmt, min / 60, min % 60);
    }

    /** 0 = morning (until 11), 1 = day (until 17), 2 = evening. */
    static int greeting(int hourOfDay) {
        if (hourOfDay < 11) return 0;
        if (hourOfDay < 17) return 1;
        return 2;
    }
}
