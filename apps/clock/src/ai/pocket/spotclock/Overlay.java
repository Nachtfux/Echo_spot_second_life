package ai.pocket.spotclock;

import android.os.SystemClock;

/**
 * Short status band on the face (ClockApi "overlay": what Spot Voice heard and did). One at a
 * time; a new one replaces the old. The text is never logged.
 */
final class Overlay {
    static final String LISTENING = "LISTENING";
    static final String HEARD = "HEARD";
    static final String OK = "OK";
    static final String ERROR = "ERROR";
    static final String MUSIC = "MUSIC";
    static final String VOLUME = "VOLUME";
    static final String INFO = "INFO";

    static final int MIN_MS = 500;
    static final int MAX_MS = 15000;
    static final int DEFAULT_MS = 3500;
    private static final int MAX_CHARS = 120;

    static final class Item {
        final String text;
        final String kind;
        final long until;   // uptimeMillis

        Item(String text, String kind, long until) {
            this.text = text;
            this.kind = kind;
            this.until = until;
        }
    }

    private static volatile Item current;

    private Overlay() {}

    /** Unknown kinds show as INFO; ms is clamped to 0.5–15 s. */
    static void show(String text, String kind, int ms) {
        String t = text == null ? "" : text.replace('\n', ' ').trim();
        if (t.length() > MAX_CHARS) t = t.substring(0, MAX_CHARS);
        String k = normalize(kind);
        int d = ms <= 0 ? DEFAULT_MS : Math.max(MIN_MS, Math.min(MAX_MS, ms));
        current = new Item(t, k, SystemClock.uptimeMillis() + d);
        Changes.fire();
    }

    static void hide() {
        current = null;
        Changes.fire();
    }

    /** The visible item, or null. */
    static Item visible() {
        Item i = current;
        if (i == null) return null;
        if (SystemClock.uptimeMillis() >= i.until) {
            current = null;
            return null;
        }
        return i;
    }

    static String normalize(String kind) {
        if (kind == null) return INFO;
        String k = kind.trim().toUpperCase(java.util.Locale.ROOT);
        if (LISTENING.equals(k) || HEARD.equals(k) || OK.equals(k) || ERROR.equals(k)
                || MUSIC.equals(k) || VOLUME.equals(k) || INFO.equals(k)) return k;
        return INFO;
    }
}
