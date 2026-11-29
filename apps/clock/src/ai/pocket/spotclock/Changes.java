package ai.pocket.spotclock;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Tells the faces and the ring service that shared state changed (overlay, timer, alarm,
 * ringing, voice state, now playing). Listeners run on the main thread; fire() is callable
 * from any thread and coalesces bursts into one pass.
 */
final class Changes {
    private static final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile boolean pending;

    private static final Runnable dispatch = new Runnable() {
        @Override
        public void run() {
            pending = false;
            for (Runnable r : listeners) r.run();
        }
    };

    private Changes() {}

    static void add(Runnable r) {
        listeners.addIfAbsent(r);
    }

    static void remove(Runnable r) {
        listeners.remove(r);
    }

    static void fire() {
        if (pending) return;
        pending = true;
        main.post(dispatch);
    }
}
