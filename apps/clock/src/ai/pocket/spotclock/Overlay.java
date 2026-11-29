package ai.pocket.spotclock;

import android.os.SystemClock;

/**
 * Short info card on the face (ClockApi "overlay": what Spot Voice heard and did). One at a
 * time; a new one replaces the old. Text = line1 + optional "\n" + line2, line1 may start with
 * an icon token ":timer: " (see {@link OverlayText}). The text is never logged.
 */
final class Overlay {
    static final String LISTENING = OverlayText.LISTENING;
    static final String HEARD = OverlayText.HEARD;
    static final String OK = OverlayText.OK;
    static final String ERROR = OverlayText.ERROR;
    static final String MUSIC = OverlayText.MUSIC;
    static final String VOLUME = OverlayText.VOLUME;
    static final String INFO = OverlayText.INFO;

    static final int MIN_MS = 500;
    static final int MAX_MS = 15000;
    static final int DEFAULT_MS = 3500;
    private static final int MAX_CHARS = 120;

    static final class Item {
        /** line1, or line1 + "\n" + line2. */
        final String text;
        final String kind;
        /** uptimeMillis when shown. */
        final long since;
        /** uptimeMillis when it disappears. */
        final long until;

        Item(String text, String kind, long since, long until) {
            this.text = text;
            this.kind = kind;
            this.since = since;
            this.until = until;
        }

        long duration() {
            return until - since;
        }
    }

    private static volatile Item current;

    private Overlay() {}

    /** Unknown kinds show as INFO; ms is clamped to 0.5–15 s. Keeps the first line break. */
    static void show(String text, String kind, int ms) {
        String t = text == null ? "" : text.trim();
        int nl = t.indexOf('\n');
        if (nl >= 0) {
            String l1 = t.substring(0, nl).trim();
            String l2 = t.substring(nl + 1).replace('\n', ' ').trim();
            t = l2.isEmpty() ? l1 : l1 + "\n" + l2;
        }
        if (t.length() > MAX_CHARS) t = t.substring(0, MAX_CHARS);
        String k = normalize(kind);
        int d = ms <= 0 ? DEFAULT_MS : Math.max(MIN_MS, Math.min(MAX_MS, ms));
        long now = SystemClock.uptimeMillis();
        current = new Item(t, k, now, now + d);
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
        return OverlayText.normalize(kind);
    }
}
