package ai.pocket.spotclock;

import java.util.Locale;

/**
 * The overlay text of Spot Voice, parsed for the info card (pure Java, host-tested by
 * test/…/UiLogicTest). Format: line1 + optional "\n" + line2; line1 may start with an icon token
 * ":&lt;name&gt;: " ({@link #ICONS}). Without a token the kind's default icon is used. Emoji are
 * never drawn: a leading one (older Spot Voice: "⏰ 06:30") becomes the matching icon, any other
 * is dropped.
 */
final class OverlayText {
    static final String LISTENING = "LISTENING";
    static final String HEARD = "HEARD";
    static final String OK = "OK";
    static final String ERROR = "ERROR";
    static final String MUSIC = "MUSIC";
    static final String VOLUME = "VOLUME";
    static final String INFO = "INFO";

    static final String[] ICONS = {
            "timer", "alarm", "snooze", "sleep", "time", "date", "weather", "rain", "music", "radio",
            "volume", "mute", "help", "question", "error", "check", "mic",
    };

    /** Icon name (one of {@link #ICONS}). */
    final String icon;
    final String line1;
    /** Second line, or null. */
    final String line2;
    /** VOLUME with a readable level: 0..10; otherwise -1. */
    final int volume;

    private OverlayText(String icon, String line1, String line2, int volume) {
        this.icon = icon;
        this.line1 = line1;
        this.line2 = line2;
        this.volume = volume;
    }

    static OverlayText parse(String text, String kind) {
        String t = text == null ? "" : text;
        String l1 = t;
        String l2 = null;
        int nl = t.indexOf('\n');
        if (nl >= 0) {
            l1 = t.substring(0, nl);
            l2 = t.substring(nl + 1).replace('\n', ' ');
        }
        l1 = l1.trim();
        String icon = null;
        if (l1.length() > 2 && l1.charAt(0) == ':') {
            int end = l1.indexOf(':', 1);
            if (end > 1) {
                String name = l1.substring(1, end).toLowerCase(Locale.ROOT);
                if (isIcon(name)) {
                    icon = name;
                    l1 = l1.substring(end + 1).trim();
                }
            }
        }
        if (icon == null) {
            int cp = l1.isEmpty() ? 0 : l1.codePointAt(0);
            String legacy = emojiIcon(cp);
            if (legacy != null) icon = legacy;
        }
        l1 = stripEmoji(l1).trim();
        if (l2 != null) {
            l2 = stripEmoji(l2).trim();
            if (l2.isEmpty()) l2 = null;
        }
        String k = normalize(kind);
        int volume = -1;
        if (VOLUME.equals(k)) {
            volume = volumeLevel(icon, l1);
            if (volume == 0 && icon == null) icon = "mute";
        }
        if (icon == null) icon = defaultIcon(k);
        return new OverlayText(icon, l1, l2, volume);
    }

    /** Unknown kinds count as INFO. */
    static String normalize(String kind) {
        if (kind == null) return INFO;
        String k = kind.trim().toUpperCase(Locale.ROOT);
        if (LISTENING.equals(k) || HEARD.equals(k) || OK.equals(k) || ERROR.equals(k)
                || MUSIC.equals(k) || VOLUME.equals(k) || INFO.equals(k)) return k;
        return INFO;
    }

    static boolean isIcon(String name) {
        for (String s : ICONS) if (s.equals(name)) return true;
        return false;
    }

    static String defaultIcon(String kind) {
        if (LISTENING.equals(kind) || HEARD.equals(kind)) return "mic";
        if (OK.equals(kind)) return "check";
        if (ERROR.equals(kind)) return "error";
        if (MUSIC.equals(kind)) return "music";
        if (VOLUME.equals(kind)) return "volume";
        return "help";
    }

    /**
     * Level 0..10 of a VOLUME text ("Lautstärke 6", "Volume 6", ":volume: 6"), 0 for mute
     * (":mute:", "Stumm", "Muted"), -1 when there is none (then it is shown as a card).
     */
    static int volumeLevel(String icon, String line1) {
        if ("mute".equals(icon)) return 0;
        String l = line1.toLowerCase(Locale.ROOT);
        if (l.equals("stumm") || l.equals("muted") || l.equals("mute") || l.equals("ton aus")) return 0;
        int i = 0;
        int n = l.length();
        while (i < n && !Character.isDigit(l.charAt(i))) i++;
        if (i == n) return -1;
        int j = i;
        while (j < n && Character.isDigit(l.charAt(j))) j++;
        if (j - i > 2) return -1;
        int v = Integer.parseInt(l.substring(i, j));
        return v <= 10 ? v : -1;
    }

    /** Icon for a leading emoji of older Spot Voice versions, else null. */
    static String emojiIcon(int cp) {
        switch (cp) {
            case 0x23F0: return "alarm";                         // ⏰
            case 0x23F1: case 0x23F2: case 0x231B: case 0x23F3: return "timer";   // ⏱ ⏲ ⌛ ⏳
            case 0x1F4A4: return "snooze";                       // 💤
            case 0x1F319: case 0x1F6CC: return "sleep";          // 🌙 🛌
            case 0x231A: return "time";                          // ⌚
            case 0x1F4C5: case 0x1F4C6: case 0x1F5D3: return "date";
            case 0x2600: case 0x1F324: case 0x26C5: case 0x2601: case 0x1F325: case 0x1F32B:
            case 0x1F321: case 0x2744:
                return "weather";
            case 0x1F326: case 0x1F327: case 0x1F328: case 0x26C8: case 0x1F329: case 0x2614:
                return "rain";
            case 0x1F3B5: case 0x1F3B6: case 0x1F3A7: return "music";
            case 0x1F4FB: return "radio";
            case 0x1F50A: case 0x1F509: case 0x1F508: return "volume";
            case 0x1F507: return "mute";
            case 0x2753: case 0x2754: return "question";
            case 0x274C: case 0x26A0: case 0x2757: return "error";
            case 0x2705: case 0x2714: case 0x2611: return "check";
            case 0x1F3A4: case 0x1F399: return "mic";
            case 0x2139: return "help";                          // ℹ
            default:
                if (cp >= 0x1F550 && cp <= 0x1F567) return "time";   // clock faces
                return null;
        }
    }

    /** Pictographs and emoji (not °, arrows, dashes or the middle dot). */
    static boolean isEmoji(int cp) {
        return cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 || cp == 0x2139
                || (cp >= 0x2300 && cp <= 0x23FF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x2B00 && cp <= 0x2BFF)
                || (cp >= 0x1F000 && cp <= 0x1FAFF)
                || (cp >= 0x1F3FB && cp <= 0x1F3FF);
    }

    static String stripEmoji(String s) {
        int n = s.length();
        int i = 0;
        while (i < n) {
            int cp = s.codePointAt(i);
            if (isEmoji(cp)) break;
            i += Character.charCount(cp);
        }
        if (i == n) return s;
        StringBuilder b = new StringBuilder(n);
        b.append(s, 0, i);
        while (i < n) {
            int cp = s.codePointAt(i);
            if (!isEmoji(cp)) b.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        // "⏰ 06:30" left a double space behind
        return b.toString().replaceAll("\\s{2,}", " ");
    }
}
