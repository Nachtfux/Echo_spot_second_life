package ai.pocket.spotclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Not exported: AlarmManager callbacks (FIRE, extras kind / at / snooze) and the Stop / Snooze
 * actions of the ringing notification. Only this app's PendingIntents reach it.
 */
public class AlarmFire extends BroadcastReceiver {
    static final String ACTION_FIRE = "ai.pocket.spotclock.action.FIRE";
    static final String ACTION_STOP = "ai.pocket.spotclock.action.STOP";
    static final String ACTION_SNOOZE = "ai.pocket.spotclock.action.SNOOZE";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (ACTION_FIRE.equals(a)) {
            String kind = Timers.TIMER.equals(intent.getStringExtra("kind")) ? Timers.TIMER : Timers.ALARM;
            long at = intent.getLongExtra("at", 0);
            boolean snooze = intent.getBooleanExtra("snooze", false);
            if (Timers.fired(ctx, kind, at, snooze)) RingService.start(ctx, kind, at);
            else Log.i("SpotClock", "stale " + kind + " callback ignored");
        } else if (ACTION_STOP.equals(a)) {
            RingService.stop(ctx);
        } else if (ACTION_SNOOZE.equals(a)) {
            RingService.snooze(ctx, 0);
        }
    }
}
