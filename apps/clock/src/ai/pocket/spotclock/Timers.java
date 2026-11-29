package ai.pocket.spotclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import java.time.ZoneId;
import java.util.Locale;

/**
 * One countdown timer, one alarm (optionally repeating) and one snooze, stored in the prefs and
 * fired through AlarmManager (AlarmFire). Spot Voice uses ClockApi; these broadcasts stay for adb
 * (the receiver needs android.permission.DUMP; TimersPeer takes the same ones from SPOT holders):
 *   am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 600            (0 = cancel)
 *   am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour 6 --ei minute 30 [--ei repeat 31]  (hour -1 = cancel)
 *   am broadcast -a ai.pocket.spotclock.STOP_RINGING -p ai.pocket.spotclock
 *   am broadcast -a ai.pocket.spotclock.SNOOZE -p ai.pocket.spotclock [--ei minutes 9]
 * All handlers are idempotent: the same broadcast twice leaves the same state.
 */
public class Timers extends BroadcastReceiver {
    static final String ACTION_TIMER = "ai.pocket.spotclock.TIMER";
    static final String ACTION_ALARM = "ai.pocket.spotclock.ALARM";
    static final String ACTION_STOP = "ai.pocket.spotclock.STOP_RINGING";
    static final String ACTION_SNOOZE = "ai.pocket.spotclock.SNOOZE";
    /** v1.0 AlarmManager callback (to Timers); replaced by AlarmFire, only cancelled now. */
    private static final String LEGACY_FIRE = "ai.pocket.spotclock.FIRE";

    static final String TIMER = "timer";
    static final String ALARM = "alarm";
    static final int DEFAULT_SNOOZE_MIN = 9;
    /** Length of the timer that fired last (ms, 0 = unknown, e.g. a snoozed timer): "TIMER · 10 MIN" while it rings. */
    static volatile long lastTimerTotal;
    /** How long "MISSED 06:30" stays on the face. */
    private static final long MISSED_SHOW_MS = 6 * 3600_000L;

    private static final int RC_TIMER = 1;
    private static final int RC_ALARM = 2;
    private static final int RC_SNOOZE = 3;

    private static final String TAG = "SpotClock";

    static SharedPreferences prefs(Context c) {
        return Weather.prefs(c);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (ACTION_TIMER.equals(a)) {
            long s = intent.getLongExtra("seconds", 0);
            if (s > 0) setTimer(ctx, s);
            else cancelTimer(ctx);
        } else if (ACTION_ALARM.equals(a)) {
            int h = intent.getIntExtra("hour", -1);
            int m = intent.getIntExtra("minute", 0);
            if (AlarmMath.validTime(h, m)) setAlarm(ctx, h, m, intent.getIntExtra("repeat", 0));
            else cancelAlarm(ctx);
        } else if (ACTION_STOP.equals(a)) {
            RingService.stop(ctx);
        } else if (ACTION_SNOOZE.equals(a)) {
            RingService.snooze(ctx, intent.getIntExtra("minutes", 0));
        }
    }

    // ---------------------------------------------------------------- state --

    /** End of the running timer (wall clock ms), 0 = none. */
    static long timerEnd(Context c) {
        long end = prefs(c).getLong("timer_end", 0);
        return end > System.currentTimeMillis() ? end : 0;
    }

    /** Length of the running timer in ms. */
    static long timerTotal(Context c) {
        return prefs(c).getLong("timer_total", 0);
    }

    /** Next ring of the alarm (wall clock ms), 0 = none. */
    static long alarmAt(Context c) {
        long at = prefs(c).getLong("alarm_at", 0);
        return at > System.currentTimeMillis() ? at : 0;
    }

    /** -1 = no alarm. */
    static int alarmHour(Context c) {
        migrate(c);
        return alarmAt(c) > 0 ? prefs(c).getInt("alarm_hour", -1) : -1;
    }

    static int alarmMinute(Context c) {
        return prefs(c).getInt("alarm_minute", 0);
    }

    static int alarmRepeat(Context c) {
        return prefs(c).getInt("alarm_repeat", 0);
    }

    /** End of a snooze (wall clock ms), 0 = none. */
    static long snoozeAt(Context c) {
        long at = prefs(c).getLong("snooze_at", 0);
        return at > System.currentTimeMillis() ? at : 0;
    }

    static String snoozeKind(Context c) {
        return prefs(c).getString("snooze_kind", ALARM);
    }

    /** Time of an alarm missed while the Spot was off (shown for a while), 0 = none. */
    static long missedAt(Context c) {
        SharedPreferences p = prefs(c);
        return p.getLong("missed_until", 0) > System.currentTimeMillis() ? p.getLong("missed_at", 0) : 0;
    }

    /** v1.0 stored only alarm_at: derive hour and minute from it. */
    private static synchronized void migrate(Context c) {
        SharedPreferences p = prefs(c);
        long at = p.getLong("alarm_at", 0);
        if (at <= 0 || p.contains("alarm_hour")) return;
        java.time.ZonedDateTime z = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        p.edit().putInt("alarm_hour", z.getHour()).putInt("alarm_minute", z.getMinute()).putInt("alarm_repeat", 0).apply();
    }

    // -------------------------------------------------------------- changes --

    static synchronized void setTimer(Context ctx, long seconds) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        SharedPreferences.Editor e = prefs(ctx).edit().putLong("timer_end", end).putLong("timer_total", seconds * 1000L);
        if (TIMER.equals(snoozeKind(ctx))) clearSnooze(ctx, e);
        e.apply();
        scheduleExact(ctx, RC_TIMER, TIMER, end, false);
        Log.i(TAG, "timer set: " + seconds + " s");
        VoiceLink.alarmChanged(ctx);
    }

    /** Also ends a snoozed timer. Returns whether there was one. */
    static synchronized boolean cancelTimer(Context ctx) {
        boolean had = timerEnd(ctx) > 0;
        SharedPreferences.Editor e = prefs(ctx).edit().remove("timer_end").remove("timer_total");
        if (snoozeAt(ctx) > 0 && TIMER.equals(snoozeKind(ctx))) {
            clearSnooze(ctx, e);
            had = true;
        }
        e.apply();
        cancel(ctx, RC_TIMER, TIMER);
        Log.i(TAG, "timer cancelled");
        VoiceLink.alarmChanged(ctx);
        return had;
    }

    /** repeat = day mask (bit0 = Monday … bit6 = Sunday), 0 = once. False for an invalid time. */
    static synchronized boolean setAlarm(Context ctx, int hour, int minute, int repeat) {
        repeat &= AlarmMath.DAILY;
        long at = AlarmMath.next(System.currentTimeMillis(), hour, minute, repeat, ZoneId.systemDefault());
        if (at <= 0) return false;
        SharedPreferences.Editor e = prefs(ctx).edit()
                .putInt("alarm_hour", hour).putInt("alarm_minute", minute).putInt("alarm_repeat", repeat)
                .putLong("alarm_at", at).remove("missed_at").remove("missed_until");
        if (ALARM.equals(snoozeKind(ctx))) clearSnooze(ctx, e);   // the new alarm replaces the old one
        e.apply();
        scheduleAlarmClock(ctx, RC_ALARM, ALARM, at, false);
        Log.i(TAG, String.format(Locale.ROOT, "alarm set: %02d:%02d repeat 0x%02x", hour, minute, repeat));
        VoiceLink.alarmChanged(ctx);
        return true;
    }

    /**
     * While an alarm is snoozed only the snooze ends (a repeating alarm keeps its days);
     * otherwise the alarm is deleted. Returns whether there was something to cancel.
     */
    static synchronized boolean cancelAlarm(Context ctx) {
        SharedPreferences.Editor e = prefs(ctx).edit();
        boolean had;
        if (snoozeAt(ctx) > 0 && ALARM.equals(snoozeKind(ctx))) {
            clearSnooze(ctx, e);
            had = true;
            Log.i(TAG, "alarm snooze cancelled");
        } else {
            had = alarmAt(ctx) > 0;
            e.remove("alarm_at").remove("alarm_hour").remove("alarm_minute").remove("alarm_repeat");
            cancel(ctx, RC_ALARM, ALARM);
            Log.i(TAG, "alarm cancelled");
        }
        e.remove("missed_at").remove("missed_until").apply();
        VoiceLink.alarmChanged(ctx);
        return had;
    }

    /** Rings {@code kind} again in {@code minutes}. */
    static synchronized void snooze(Context ctx, String kind, int minutes) {
        long at = System.currentTimeMillis() + minutes * 60_000L;
        prefs(ctx).edit().putLong("snooze_at", at).putString("snooze_kind", kind).apply();
        scheduleAlarmClock(ctx, RC_SNOOZE, kind, at, true);
        Log.i(TAG, "snooze: " + kind + " in " + minutes + " min");
        VoiceLink.alarmChanged(ctx);
    }

    private static void clearSnooze(Context ctx, SharedPreferences.Editor e) {
        e.remove("snooze_at").remove("snooze_kind");
        cancel(ctx, RC_SNOOZE, ALARM);
    }

    /**
     * AlarmFire callback: true if {@code kind} should ring now. A callback whose time no longer
     * matches the stored one (cancelled or replaced meanwhile, or delivered twice) is ignored.
     * A repeating alarm is scheduled for its next day here.
     */
    static synchronized boolean fired(Context ctx, String kind, long at, boolean snooze) {
        SharedPreferences p = prefs(ctx);
        if (snooze) {
            if (p.getLong("snooze_at", 0) != at) return false;
            p.edit().remove("snooze_at").remove("snooze_kind").apply();
            if (TIMER.equals(kind)) lastTimerTotal = 0;
        } else if (TIMER.equals(kind)) {
            if (p.getLong("timer_end", 0) != at) return false;
            lastTimerTotal = p.getLong("timer_total", 0);
            p.edit().remove("timer_end").remove("timer_total").apply();
        } else {
            if (p.getLong("alarm_at", 0) != at) return false;
            int repeat = p.getInt("alarm_repeat", 0);
            if (repeat != 0) {
                long next = AlarmMath.next(Math.max(System.currentTimeMillis(), at),
                        p.getInt("alarm_hour", 0), p.getInt("alarm_minute", 0), repeat, ZoneId.systemDefault());
                p.edit().putLong("alarm_at", next).apply();
                scheduleAlarmClock(ctx, RC_ALARM, ALARM, next, false);
            } else {
                p.edit().remove("alarm_at").remove("alarm_hour").remove("alarm_minute").remove("alarm_repeat").apply();
            }
        }
        VoiceLink.alarmChanged(ctx);
        return true;
    }

    /** An alarm rang unanswered or was missed while the Spot was off: show "MISSED HH:mm". */
    static void markMissed(Context ctx, long at) {
        prefs(ctx).edit().putLong("missed_at", at)
                .putLong("missed_until", System.currentTimeMillis() + MISSED_SHOW_MS).apply();
        VoiceLink.alarmChanged(ctx);
    }

    /**
     * After boot, an app update or a clock / time zone change: AlarmManager entries are gone or
     * stale. Timer and snooze come back if still ahead (else they are dropped); the alarm keeps
     * its time, or moves to its next occurrence. A one-off alarm that passed while the Spot was
     * off is dropped and shown as missed. A time zone change recomputes the alarm's wall time.
     */
    static synchronized void reschedule(Context ctx, String reason) {
        migrate(ctx);
        long now = System.currentTimeMillis();
        SharedPreferences p = prefs(ctx);
        SharedPreferences.Editor e = p.edit();
        cancelLegacy(ctx);

        long end = p.getLong("timer_end", 0);
        if (end > now) scheduleExact(ctx, RC_TIMER, TIMER, end, false);
        else if (end > 0) e.remove("timer_end").remove("timer_total");

        long snoozeAt = p.getLong("snooze_at", 0);
        if (snoozeAt > now) scheduleAlarmClock(ctx, RC_SNOOZE, p.getString("snooze_kind", ALARM), snoozeAt, true);
        else if (snoozeAt > 0) e.remove("snooze_at").remove("snooze_kind");

        long at = p.getLong("alarm_at", 0);
        if (at > 0) {
            int h = p.getInt("alarm_hour", 0);
            int m = p.getInt("alarm_minute", 0);
            int repeat = p.getInt("alarm_repeat", 0);
            boolean zoneChanged = Intent.ACTION_TIMEZONE_CHANGED.equals(reason);
            if (at <= now) {
                e.putLong("missed_at", at).putLong("missed_until", now + MISSED_SHOW_MS);
                Log.i(TAG, "alarm missed while off");
            }
            if (at <= now && repeat == 0) {
                e.remove("alarm_at").remove("alarm_hour").remove("alarm_minute").remove("alarm_repeat");
                cancel(ctx, RC_ALARM, ALARM);
            } else {
                long next = at > now && !zoneChanged ? at : AlarmMath.next(now, h, m, repeat, ZoneId.systemDefault());
                e.putLong("alarm_at", next);
                scheduleAlarmClock(ctx, RC_ALARM, ALARM, next, false);
            }
        }
        e.apply();
        Log.i(TAG, "rescheduled after " + reason);
        VoiceLink.alarmChanged(ctx);
    }

    // ------------------------------------------------------- AlarmManager --

    private static PendingIntent fireIntent(Context ctx, int rc, String kind, long at, boolean snooze) {
        Intent i = new Intent(ctx, AlarmFire.class).setAction(AlarmFire.ACTION_FIRE)
                .putExtra("kind", kind).putExtra("at", at).putExtra("snooze", snooze);
        return PendingIntent.getBroadcast(ctx, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static AlarmManager alarms(Context ctx) {
        return (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
    }

    private static void scheduleExact(Context ctx, int rc, String kind, long at, boolean snooze) {
        alarms(ctx).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fireIntent(ctx, rc, kind, at, snooze));
    }

    /** Alarm-clock entries are the most reliable kind and are never deferred by idle modes. */
    private static void scheduleAlarmClock(Context ctx, int rc, String kind, long at, boolean snooze) {
        PendingIntent show = PendingIntent.getActivity(ctx, 0, new Intent(ctx, ClockActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms(ctx).setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), fireIntent(ctx, rc, kind, at, snooze));
    }

    /** PendingIntents match by action and component, not extras: kind/at do not matter here. */
    private static void cancel(Context ctx, int rc, String kind) {
        alarms(ctx).cancel(fireIntent(ctx, rc, kind, 0, false));
    }

    private static void cancelLegacy(Context ctx) {
        for (int rc = 1; rc <= 2; rc++) {
            Intent i = new Intent(ctx, Timers.class).setAction(LEGACY_FIRE);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, rc, i, PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pi != null) {
                alarms(ctx).cancel(pi);
                pi.cancel();
            }
        }
    }
}
