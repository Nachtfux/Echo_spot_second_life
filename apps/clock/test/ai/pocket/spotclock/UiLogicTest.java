package ai.pocket.spotclock;

import java.util.Arrays;

/**
 * Host self-test for the pure UI logic: {@link OverlayText} (overlay protocol: lines, icon tokens,
 * legacy emoji, volume level), {@link UiText} and {@link RoundLayout}. Exits 1 on a failure.
 * Compile and run with: javac -d out src/.../OverlayText.java src/.../UiText.java
 * src/.../RoundLayout.java test/.../UiLogicTest.java and java -cp out ai.pocket.spotclock.UiLogicTest
 */
public final class UiLogicTest {
    private static int failed;
    private static int passed;

    public static void main(String[] args) {
        lines();
        tokens();
        emoji();
        kinds();
        volume();
        texts();
        rows();
        fit();
        System.out.println("UiLogicTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void eq(String what, Object want, Object got) {
        if (want == null ? got == null : want.equals(got)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + what + ": want <" + want + ">, got <" + got + ">");
        }
    }

    private static void lines() {
        OverlayText o = OverlayText.parse("Timer · 10:00\n„Timer zehn Minuten“", "OK");
        eq("line1", "Timer · 10:00", o.line1);
        eq("line2", "„Timer zehn Minuten“", o.line2);
        o = OverlayText.parse("Nur eine Zeile", "INFO");
        eq("single line", "Nur eine Zeile", o.line1);
        eq("no line2", null, o.line2);
        o = OverlayText.parse("Eins\n", "OK");
        eq("empty line2 dropped", null, o.line2);
        o = OverlayText.parse("A\nB\nC", "OK");
        eq("further breaks joined", "B C", o.line2);
        o = OverlayText.parse(null, null);
        eq("null text", "", o.line1);
        eq("null kind -> INFO icon", "help", o.icon);
    }

    private static void tokens() {
        OverlayText o = OverlayText.parse(":timer: Timer · 10:00\n„Timer zehn Minuten“", "OK");
        eq("token icon", "timer", o.icon);
        eq("token stripped", "Timer · 10:00", o.line1);
        o = OverlayText.parse(":ALARM: 06:30 · Mo–Fr", "OK");
        eq("token case-insensitive", "alarm", o.icon);
        eq("token text", "06:30 · Mo–Fr", o.line1);
        o = OverlayText.parse(":banana: 12", "OK");
        eq("unknown token kept as text", ":banana: 12", o.line1);
        eq("unknown token -> kind icon", "check", o.icon);
        for (String n : OverlayText.ICONS) {
            eq("token " + n, n, OverlayText.parse(":" + n + ": x", "INFO").icon);
        }
    }

    private static void emoji() {
        OverlayText o = OverlayText.parse("⏰ 06:30 Mo–Fr", "INFO");
        eq("legacy alarm emoji -> icon", "alarm", o.icon);
        eq("legacy alarm emoji stripped", "06:30 Mo–Fr", o.line1);
        o = OverlayText.parse("⏱ 10:00", "OK");
        eq("stopwatch -> timer", "timer", o.icon);
        eq("stopwatch stripped", "10:00", o.line1);
        o = OverlayText.parse("☀️ 12° ↑14° ↓4°", "INFO");
        eq("sun with VS16 -> weather", "weather", o.icon);
        eq("degree and arrows kept", "12° ↑14° ↓4°", o.line1);
        o = OverlayText.parse("🌧 ↑9° ↓3°", "INFO");
        eq("rain emoji", "rain", o.icon);
        o = OverlayText.parse("💤 9 Min.", "OK");
        eq("snooze emoji", "snooze", o.icon);
        o = OverlayText.parse("Gut 👍 gemacht", "OK");
        eq("inner emoji dropped", "Gut gemacht", o.line1);
        eq("inner emoji no icon", "check", o.icon);
        eq("middle dot is no emoji", "a · b – c … „d“", OverlayText.stripEmoji("a · b – c … „d“"));
    }

    private static void kinds() {
        eq("LISTENING default", "mic", OverlayText.parse("…", "LISTENING").icon);
        eq("HEARD default", "mic", OverlayText.parse("timer zehn minuten", "HEARD").icon);
        eq("OK default", "check", OverlayText.parse("Erledigt", "OK").icon);
        eq("ERROR default", "error", OverlayText.parse("Nicht verstanden", "ERROR").icon);
        eq("MUSIC default", "music", OverlayText.parse("Spotify: Queen", "MUSIC").icon);
        eq("INFO default", "help", OverlayText.parse("Hallo", "INFO").icon);
        eq("unknown kind", "INFO", OverlayText.normalize("whatever"));
        eq("kind case", "ERROR", OverlayText.normalize(" error "));
    }

    private static void volume() {
        eq("Lautstärke 6", 6, OverlayText.parse("Lautstärke 6", "VOLUME").volume);
        eq("Volume 10", 10, OverlayText.parse("Volume 10", "VOLUME").volume);
        eq("token + level", 3, OverlayText.parse(":volume: 3", "VOLUME").volume);
        OverlayText m = OverlayText.parse("Stumm", "VOLUME");
        eq("Stumm = 0", 0, m.volume);
        eq("Stumm icon", "mute", m.icon);
        eq("Muted = 0", 0, OverlayText.parse("Muted", "VOLUME").volume);
        eq(":mute: = 0", 0, OverlayText.parse(":mute: Ton aus", "VOLUME").volume);
        eq("no level -> card", -1, OverlayText.parse("Lauter", "VOLUME").volume);
        eq("out of range -> card", -1, OverlayText.parse("Lautstärke 60", "VOLUME").volume);
        eq("only for VOLUME", -1, OverlayText.parse("Lautstärke 6", "INFO").volume);
    }

    private static void texts() {
        eq("4:20", "4:20", UiText.remaining(259_001));
        eq("rounds up", "0:01", UiText.remaining(1));
        eq("zero", "0:00", UiText.remaining(0));
        eq("negative", "0:00", UiText.remaining(-5000));
        eq("hours", "1:02:03", UiText.remaining(3723_000));
        eq("10 MIN", "10 MIN", UiText.timerLength(600_000, "%d SEK", "%d MIN %d SEK", "%d MIN", "%d STD", "%d STD %d MIN"));
        eq("2 STD", "2 STD", UiText.timerLength(7200_000, "%d SEK", "%d MIN %d SEK", "%d MIN", "%d STD", "%d STD %d MIN"));
        eq("1 STD 30 MIN", "1 STD 30 MIN", UiText.timerLength(5400_000, "%d SEK", "%d MIN %d SEK", "%d MIN", "%d STD", "%d STD %d MIN"));
        eq("90 s", "1 MIN 30 SEK", UiText.timerLength(90_000, "%d SEK", "%d MIN %d SEK", "%d MIN", "%d STD", "%d STD %d MIN"));
        eq("3 s", "3 SEK", UiText.timerLength(3_000, "%d SEK", "%d MIN %d SEK", "%d MIN", "%d STD", "%d STD %d MIN"));
        eq("unknown", "", UiText.timerLength(0, "%d SEK", "%d MIN %d SEK", "%d MIN", "%d STD", "%d STD %d MIN"));
        eq("morning", 0, UiText.greeting(6));
        eq("day", 1, UiText.greeting(12));
        eq("evening", 2, UiText.greeting(19));
    }

    private static void rows() {
        eq("0", "[]", Arrays.toString(RoundLayout.rows(0)));
        eq("1", "[1]", Arrays.toString(RoundLayout.rows(1)));
        eq("2", "[2]", Arrays.toString(RoundLayout.rows(2)));
        eq("3", "[2, 1]", Arrays.toString(RoundLayout.rows(3)));
        eq("8 = 2/3/3", "[2, 3, 3]", Arrays.toString(RoundLayout.rows(8)));
        eq("9", "[2, 3, 3, 1]", Arrays.toString(RoundLayout.rows(9)));
        eq("11", "[2, 3, 3, 3]", Arrays.toString(RoundLayout.rows(11)));
        int sum = 0;
        for (int n : RoundLayout.rows(31)) sum += n;
        eq("31 apps all placed", 31, sum);
    }

    private static void fit() {
        eq("centre fits", 1f, RoundLayout.fit(0f, 152f, 240f, 16f));
        eq("row of 2 at the top fits", 1f, RoundLayout.fit(-155f, 97f, 240f, 16f));
        float k = RoundLayout.fit(-200f, 152f, 240f, 16f);
        eq("row of 3 near the top shrinks", true, k < 1f && k >= RoundLayout.MIN_SCALE);
        eq("outside the circle -> min", RoundLayout.MIN_SCALE, RoundLayout.fit(-260f, 152f, 240f, 16f));
    }
}
