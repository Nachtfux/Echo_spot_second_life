package ai.pocket.spotclock;

import android.graphics.Bitmap;
import android.os.SystemClock;

/** What is playing right now (any app with a media session: Spotify, the Spot Voice radio, …). */
final class NowPlaying {
    static volatile String pkg;
    static volatile String title;
    static volatile String artist;
    static volatile String album;
    static volatile Bitmap art;
    static volatile boolean playing;
    static volatile int state;           // PlaybackState.STATE_*, 0 = none
    static volatile long position;       // ms at positionAt
    static volatile long positionAt;     // elapsedRealtime of the position sample
    static volatile long duration;       // ms, 0 = unknown / live stream
    static volatile float speed = 1f;
    static volatile long lastPlayingAt;  // elapsedRealtime
    static volatile long changedAt;      // wall clock ms of the last change

    /** Keep the cover on screen a little after a pause, so "Pause" does not flip the face instantly. */
    private static final long LINGER_MS = 20_000;

    private NowPlaying() {}

    static boolean show() {
        return title != null && (playing || SystemClock.elapsedRealtime() - lastPlayingAt < LINGER_MS);
    }

    static long currentPosition() {
        if (!playing) return position;
        return position + (long) ((SystemClock.elapsedRealtime() - positionAt) * speed);
    }

    static void clear() {
        pkg = null;
        title = null;
        artist = null;
        album = null;
        art = null;
        playing = false;
        state = 0;
        duration = 0;
    }
}
