package ai.pocket.spotclock;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/**
 * Spot Voice's interface to the clock: ContentProvider "ai.pocket.spotclock.api", methods only
 * (call()). Callers need ai.pocket.permission.SPOT (Spot Voice) or android.permission.DUMP
 * (adb shell). Parameters come as extras (any number type or a string) or as the string arg:
 *   state
 *   timer_set      seconds                  timer_cancel
 *   alarm_set      hour, minute, repeat (day mask, bit0 = Monday, 0 = once; arg "06:30" or "06:30,31")
 *   alarm_cancel   (while snoozed: ends only the snooze)
 *   stop_ringing   snooze  minutes (0 = 9)
 *   overlay        text, kind (LISTENING|HEARD|OK|ERROR|MUSIC|VOLUME|INFO), ms
 *   media          op (PLAY_SEARCH|PLAY_URI|PLAY|PAUSE|NEXT|PREVIOUS), query, focus, uri, pkg
 *   weather_refresh  max_age_ms (blocks up to ~10 s; call it off the main thread)
 * Every result has "ok" (boolean) and "api" (int); all but overlay and media also carry the
 * state fields (see {@link #putState}). Example:
 *   adb shell content call --uri content://ai.pocket.spotclock.api --method state
 *   adb shell content call --uri content://ai.pocket.spotclock.api --method timer_set --arg 600
 */
public class ClockApi extends ContentProvider {
    static final String AUTHORITY = "ai.pocket.spotclock.api";
    static final int API_VERSION = 1;
    private static final String PERMISSION_SPOT = "ai.pocket.permission.SPOT";
    private static final String PERMISSION_DUMP = "android.permission.DUMP";
    private static final long WEATHER_MAX_AGE_MS = 15 * 60_000L;

    @Override
    public boolean onCreate() {
        VoiceLink.init(getContext());
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c.checkCallingPermission(PERMISSION_SPOT) != PackageManager.PERMISSION_GRANTED
                && c.checkCallingPermission(PERMISSION_DUMP) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("ClockApi needs " + PERMISSION_SPOT);
        }
        Bundle in = extras == null ? Bundle.EMPTY : extras;
        Bundle out = new Bundle();
        boolean ok;
        boolean withState = true;
        String m = method == null ? "" : method;
        if ("state".equals(m)) {
            ok = true;
        } else if ("timer_set".equals(m)) {
            long s = longArg(in, "seconds", arg, 0);
            ok = s > 0;
            if (ok) Timers.setTimer(c, s);
        } else if ("timer_cancel".equals(m)) {
            out.putBoolean("had", Timers.cancelTimer(c));
            ok = true;
        } else if ("alarm_set".equals(m)) {
            int[] hm = parseTime(arg);
            int h = intArg(in, "hour", null, hm[0]);
            int min = intArg(in, "minute", null, hm[1]);
            int repeat = intArg(in, "repeat", null, hm[2]);
            ok = Timers.setAlarm(c, h, min, repeat);
        } else if ("alarm_cancel".equals(m)) {
            out.putBoolean("had", Timers.cancelAlarm(c));
            ok = true;
        } else if ("stop_ringing".equals(m)) {
            out.putBoolean("was", RingService.stop(c));
            ok = true;
        } else if ("snooze".equals(m)) {
            int min = intArg(in, "minutes", arg, 0);
            ok = RingService.snooze(c, min);
            out.putInt("minutes", min > 0 ? min : Timers.DEFAULT_SNOOZE_MIN);
        } else if ("overlay".equals(m)) {
            String text = strArg(in, "text", arg);
            Overlay.show(text, strArg(in, "kind", null), intArg(in, "ms", null, Overlay.DEFAULT_MS));
            ok = true;
            withState = false;
        } else if ("media".equals(m)) {
            ok = NowPlayingService.media(strArg(in, "op", arg), strArg(in, "query", null),
                    strArg(in, "focus", null), strArg(in, "uri", null), strArg(in, "pkg", null));
            withState = false;
        } else if ("weather_refresh".equals(m)) {
            ok = Weather.refreshNow(c, longArg(in, "max_age_ms", arg, WEATHER_MAX_AGE_MS));
        } else {
            Log.w("SpotClock", "ClockApi: unknown method " + m);
            ok = false;
            withState = false;
        }
        out.putBoolean("ok", ok);
        out.putInt("api", API_VERSION);
        if (withState) putState(c, out);
        return out;
    }

    /**
     * now, timer_end (ms, 0 = none), timer_total_s, alarm_at (ms, 0 = none), alarm_hour (-1 =
     * none), alarm_minute, alarm_repeat, snooze_at, snooze_kind, missed_at, ringing ("timer" |
     * "alarm" | ""), weather_at, temp_now, wmo_now, days (0–2) with day0_* (today) and day1_*
     * (tomorrow): _max, _min, _wmo, _rain (-1 = unknown); np_pkg, np_state, np_title, np_artist,
     * np_album, np_at while a media session is known.
     */
    static void putState(Context c, Bundle b) {
        b.putLong("now", System.currentTimeMillis());
        long end = Timers.timerEnd(c);
        b.putLong("timer_end", end);
        b.putLong("timer_total_s", end > 0 ? Timers.timerTotal(c) / 1000L : 0);
        long at = Timers.alarmAt(c);
        int hour = at > 0 ? Timers.alarmHour(c) : -1;
        b.putLong("alarm_at", hour >= 0 ? at : 0);
        b.putInt("alarm_hour", hour);
        b.putInt("alarm_minute", hour >= 0 ? Timers.alarmMinute(c) : 0);
        b.putInt("alarm_repeat", hour >= 0 ? Timers.alarmRepeat(c) : 0);
        long snooze = Timers.snoozeAt(c);
        b.putLong("snooze_at", snooze);
        if (snooze > 0) b.putString("snooze_kind", Timers.snoozeKind(c));
        b.putLong("missed_at", Timers.missedAt(c));
        String r = RingService.ringing;
        b.putString("ringing", r == null ? "" : r);

        Weather.load(c);
        Weather.maybeFetch(c, null);
        Weather.Data w = Weather.data;
        if (w != null) {
            b.putLong("weather_at", w.fetchedAt);
            b.putInt("temp_now", (int) Math.round(w.temp));
            b.putInt("wmo_now", w.code);
            int days = 0;
            for (int off = 0; off < 2; off++) {
                int i = w.day(off);
                if (i < 0) break;
                String k = "day" + off + "_";
                b.putInt(k + "max", (int) Math.round(w.dayMax[i]));
                b.putInt(k + "min", (int) Math.round(w.dayMin[i]));
                b.putInt(k + "wmo", w.dayCode[i]);
                b.putInt(k + "rain", w.dayRain[i]);
                days++;
            }
            b.putInt("days", days);
        }

        String pkg = NowPlaying.pkg;
        if (pkg != null) {
            b.putString("np_pkg", pkg);
            b.putInt("np_state", NowPlaying.state);
            b.putString("np_title", NowPlaying.title);
            b.putString("np_artist", NowPlaying.artist);
            b.putString("np_album", NowPlaying.album);
            b.putLong("np_at", NowPlaying.changedAt);
        }
    }

    // ------------------------------------------------------------ arguments --

    private static String strArg(Bundle b, String key, String fallback) {
        Object v = b.get(key);
        return v != null ? v.toString() : fallback;
    }

    private static long longArg(Bundle b, String key, String fallback, long def) {
        Object v = b.get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        String s = v != null ? v.toString() : fallback;
        if (s == null) return def;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int intArg(Bundle b, String key, String fallback, int def) {
        long v = longArg(b, key, fallback, def);
        return v > Integer.MAX_VALUE || v < Integer.MIN_VALUE ? def : (int) v;
    }

    /** "06:30" or "06:30,31" -> {hour, minute, repeat}; {-1, 0, 0} when absent or unreadable. */
    static int[] parseTime(String arg) {
        int[] r = {-1, 0, 0};
        if (arg == null) return r;
        String[] parts = arg.trim().split(",");
        String[] hm = parts[0].trim().split(":");
        try {
            r[0] = Integer.parseInt(hm[0].trim());
            r[1] = hm.length > 1 ? Integer.parseInt(hm[1].trim()) : 0;
            r[2] = parts.length > 1 ? Integer.decode(parts[1].trim()) : 0;
        } catch (NumberFormatException e) {
            return new int[]{-1, 0, 0};
        }
        return r;
    }

    // ------------------------------------------------------- no table access --

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
