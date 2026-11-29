package ai.pocket.spotclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Link to Spot Voice (ai.pocket.heyclaude).
 * In: the STATE broadcast (extras "state" = off | listening | active, optional "wake" = command
 * word shown on the ringing screen, "" = none; "assistant" is ignored), received for the whole
 * process from {@link #init}.
 * Out: CLOCK_EVENT broadcasts to that package, only for holders of ai.pocket.permission.SPOT:
 * evt = now_playing (pkg, state, title, artist, album, at; debounced 500 ms), ringing (kind,
 * "" = stopped; at once), alarm_changed (timer, alarm or snooze changed; debounced 500 ms).
 */
final class VoiceLink {
    static final String VOICE_PKG = "ai.pocket.heyclaude";
    static final String ACTION_STATE = "ai.pocket.heyclaude.STATE";
    static final String ACTION_QUERY = "ai.pocket.heyclaude.QUERY_STATE";
    static final String ACTION_EVENT = "ai.pocket.heyclaude.CLOCK_EVENT";
    static final String PERMISSION_SPOT = "ai.pocket.permission.SPOT";

    private static final String PREF_WAKE = "wake_word";
    private static final long DEBOUNCE_MS = 500;

    /** off | listening | active (last STATE broadcast). */
    static volatile String state = "off";

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context app;
    private static String lastNowPlaying;

    private static final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            onState(context, intent);
        }
    };

    private VoiceLink() {}

    /** Registers the STATE receiver once per process (called from ClockApi.onCreate and the faces). */
    static synchronized void init(Context c) {
        if (app != null) return;
        app = c.getApplicationContext();
        try {
            app.registerReceiver(stateReceiver, new IntentFilter(ACTION_STATE));
        } catch (Exception e) {
            Log.w("SpotClock", "state receiver failed", e);
        }
    }

    static void onState(Context c, Intent intent) {
        if (intent.hasExtra("wake")) saveWake(c, intent.getStringExtra("wake"));
        String s = intent.getStringExtra("state");
        if (s != null && !s.equals(state)) {
            state = s;
            Changes.fire();
        }
    }

    /** Asks Spot Voice to send its state (if it is installed). */
    static void queryState(Context c) {
        if (!isInstalled(c)) return;
        try {
            c.sendBroadcast(new Intent(ACTION_QUERY).setPackage(VOICE_PKG));
        } catch (Exception e) {
            Log.w("SpotClock", "state query failed", e);
        }
    }

    static boolean isActive() {
        return "active".equals(state);
    }

    /** Command word for "<wake>, stopp" ("Alexa"), or "" when Spot Voice uses none or never said. */
    static String wakeWord(Context c) {
        return Weather.prefs(c).getString(PREF_WAKE, "");
    }

    private static void saveWake(Context c, String word) {
        String w = word == null ? "" : word.trim();
        if (w.length() > 24) return;                 // broadcast input: keep it sane
        if (!w.equals(Weather.prefs(c).getString(PREF_WAKE, null))) {
            Weather.prefs(c).edit().putString(PREF_WAKE, w).apply();
            Changes.fire();
        }
    }

    // ------------------------------------------------------------- events --

    private static final Runnable sendNowPlaying = new Runnable() {
        @Override
        public void run() {
            Context c = app;
            if (c == null) return;
            String pkg = NowPlaying.pkg == null ? "" : NowPlaying.pkg;
            int st = NowPlaying.state;
            String title = NowPlaying.title;
            String artist = NowPlaying.artist;
            String album = NowPlaying.album;
            String sig = pkg + '\u0001' + st + '\u0001' + title + '\u0001' + artist + '\u0001' + album;
            if (sig.equals(lastNowPlaying)) return;
            lastNowPlaying = sig;
            send(c, new Intent(ACTION_EVENT).putExtra("evt", "now_playing")
                    .putExtra("pkg", pkg).putExtra("state", st)
                    .putExtra("title", title).putExtra("artist", artist).putExtra("album", album)
                    .putExtra("at", System.currentTimeMillis()));
        }
    };

    private static final Runnable sendAlarmChanged = new Runnable() {
        @Override
        public void run() {
            Context c = app;
            if (c != null) send(c, new Intent(ACTION_EVENT).putExtra("evt", "alarm_changed"));
        }
    };

    static void nowPlayingChanged(Context c) {
        init(c);
        main.removeCallbacks(sendNowPlaying);
        main.postDelayed(sendNowPlaying, DEBOUNCE_MS);
    }

    static void alarmChanged(Context c) {
        init(c);
        Changes.fire();
        main.removeCallbacks(sendAlarmChanged);
        main.postDelayed(sendAlarmChanged, DEBOUNCE_MS);
    }

    /** kind = "timer" | "alarm", "" = stopped. Sent at once. */
    static void ringing(Context c, String kind) {
        init(c);
        Changes.fire();
        send(c, new Intent(ACTION_EVENT).putExtra("evt", "ringing").putExtra("kind", kind == null ? "" : kind));
    }

    private static void send(Context c, Intent i) {
        try {
            c.sendBroadcast(i.setPackage(VOICE_PKG), PERMISSION_SPOT);
        } catch (Exception e) {
            Log.w("SpotClock", "event broadcast failed", e);
        }
    }

    private static boolean isInstalled(Context c) {
        try {
            c.getPackageManager().getPackageInfo(VOICE_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
