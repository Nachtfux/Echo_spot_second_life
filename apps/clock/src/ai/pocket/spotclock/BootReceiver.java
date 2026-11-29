package ai.pocket.spotclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Puts timer, alarm and snooze back into AlarmManager after boot, an update or a clock change. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
            Timers.reschedule(ctx, a);
        }
    }
}
