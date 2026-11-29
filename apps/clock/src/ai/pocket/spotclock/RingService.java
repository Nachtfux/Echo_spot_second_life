package ai.pocket.spotclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

/**
 * Rings when a timer or alarm fires. Takes transient audio focus (music pauses and resumes by
 * itself afterwards), ramps the volume from 25 % to 100 % over 30 s and ducks to 15 % while
 * Spot Voice listens to a command (STATE "active", at most 15 s, see VoiceLink.ducksRinging).
 * Stops after 10 min (alarm, then shown as
 * missed) or 3 min (timer), on Stop / Snooze (face, notification, ClockApi, broadcasts).
 */
public class RingService extends Service {
    /** "timer" | "alarm" | null. */
    static volatile String ringing;
    /** Scheduled time of what rings (wall clock ms). */
    static volatile long ringAt;
    /** Counts start() calls, so a late onDestroy of a stopped instance cannot end a new ring. */
    private static int generation;
    /**
     * An instance runs in the foreground. Before that, stop() must not call stopService (Android
     * 11 would crash the app for a foreground start without startForeground); onStartCommand
     * then sees ringing == null and stops itself.
     */
    private static boolean running;
    /** ClockActivity is resumed (it shows Stop / Snooze itself). Main thread only. */
    private static boolean faceInFront;
    /** The running instance, for re-posting the notification when the face comes or goes. */
    private static RingService self;

    private static final long MAX_ALARM_MS = 10 * 60_000L;
    private static final long MAX_TIMER_MS = 3 * 60_000L;
    private static final long RAMP_MS = 30_000L;
    private static final long RAMP_STEP_MS = 250L;
    private static final float START_VOLUME = 0.25f;
    private static final float DUCK_VOLUME = 0.15f;
    private static final String CHANNEL = "ringing";
    /** Same notification while the ringing face is in front: low importance, so no heads-up covers Stop. */
    private static final String FACE_CHANNEL = "ringing_face";
    private static final String OLD_CHANNEL = "ring";
    private static final int NOTIFICATION_ID = 7;
    private static final String TAG = "SpotClock";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private ToneGenerator tones;
    private PowerManager.WakeLock wake;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private long startedAt;            // uptimeMillis
    private int restoreAlarmVolume = -1;
    private String kind;
    private int myGeneration = -1;

    private final Runnable ramp = new Runnable() {
        @Override
        public void run() {
            applyVolume();
            if (SystemClock.uptimeMillis() - startedAt < RAMP_MS) handler.postDelayed(this, RAMP_STEP_MS);
        }
    };

    private final Runnable beep = new Runnable() {
        @Override
        public void run() {
            ToneGenerator t = tones;
            if (t == null) return;
            if (!VoiceLink.ducksRinging()) t.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600);
            handler.postDelayed(this, 1500);
        }
    };

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            Log.i(TAG, "ringing unanswered, stopping");
            if (Timers.ALARM.equals(kind)) Timers.markMissed(RingService.this, ringAt);
            stop(RingService.this);
        }
    };

    private final Runnable onChange = new Runnable() {
        @Override
        public void run() {
            applyVolume();
        }
    };

    static synchronized void start(Context ctx, String kind, long at) {
        ringing = kind;
        ringAt = at;
        generation++;
        Intent i = new Intent(ctx, RingService.class).putExtra("kind", kind).putExtra("at", at);
        if (running) ctx.startService(i);          // already in the foreground
        else ctx.startForegroundService(i);
        VoiceLink.ringing(ctx, kind);
    }

    /** Idempotent. Returns whether something was ringing. */
    static synchronized boolean stop(Context ctx) {
        boolean was = ringing != null;
        ringing = null;
        if (running) {
            running = false;
            ctx.stopService(new Intent(ctx, RingService.class));
        }
        if (was) {
            Log.i(TAG, "ringing stopped");
            VoiceLink.ringing(ctx, "");
        }
        return was;
    }

    /** Snoozes what rings for {@code minutes} (0 = 9). False if nothing rings. */
    static synchronized boolean snooze(Context ctx, int minutes) {
        String k = ringing;
        if (k == null) return false;
        Timers.snooze(ctx, k, minutes > 0 ? minutes : Timers.DEFAULT_SNOOZE_MIN);
        stop(ctx);
        return true;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String k = intent != null && Timers.TIMER.equals(intent.getStringExtra("kind")) ? Timers.TIMER : Timers.ALARM;
        self = this;
        startForeground(NOTIFICATION_ID, notification(k));   // required after startForegroundService
        synchronized (RingService.class) {
            if (ringing == null) {                             // stopped before we got here
                running = false;
                stopSelf();
                return START_NOT_STICKY;
            }
            running = true;
            myGeneration = generation;
        }
        kind = k;
        long max = Timers.TIMER.equals(k) ? MAX_TIMER_MS : MAX_ALARM_MS;
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, max);
        if (wake == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            //noinspection deprecation
            wake = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "SpotClock:ring");
            wake.acquire(MAX_ALARM_MS + 5000);
        }
        if (player == null && tones == null) startSound();
        Changes.add(onChange);
        // Bring the clock to the front so the ringing face (Stop / Snooze) is visible.
        try {
            startActivity(new Intent(this, ClockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Log.w(TAG, "cannot show clock", e);
        }
        Log.i(TAG, "ringing: " + k);
        return START_NOT_STICKY;
    }

    private void startSound() {
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener() {
                    @Override
                    public void onAudioFocusChange(int change) {
                        // Keep ringing whatever another app does; only Stop / Snooze end it.
                    }
                }, handler)
                .build();
        audio.requestAudioFocus(focus);
        try {
            if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {   // a muted alarm is no alarm
                restoreAlarmVolume = 0;
                audio.setStreamVolume(AudioManager.STREAM_ALARM, Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) / 2), 0);
            }
        } catch (Exception e) {
            Log.w(TAG, "alarm volume", e);
        }
        startedAt = SystemClock.uptimeMillis();
        int[] types = {RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION};
        for (int type : types) {
            Uri uri = RingtoneManager.getDefaultUri(type);
            if (uri == null) continue;
            MediaPlayer p = new MediaPlayer();
            try {
                p.setAudioAttributes(attrs);
                p.setDataSource(this, uri);
                p.setLooping(true);
                p.prepare();
                p.setVolume(START_VOLUME, START_VOLUME);
                p.start();
                player = p;
                break;
            } catch (Exception e) {
                Log.w(TAG, "alarm sound " + type + " failed: " + e);
                p.release();
            }
        }
        if (player == null) {
            // No usable ringtone on the device: plain beeps on the alarm stream.
            try {
                tones = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
                handler.post(beep);
            } catch (Exception e) {
                Log.w(TAG, "alarm tones failed", e);
            }
        }
        handler.post(ramp);
    }

    /** Ramp position, ducked while Spot Voice listens. */
    private void applyVolume() {
        MediaPlayer p = player;
        if (p == null) return;
        float f = Math.min(1f, (SystemClock.uptimeMillis() - startedAt) / (float) RAMP_MS);
        float v = START_VOLUME + (1f - START_VOLUME) * f;
        if (VoiceLink.ducksRinging()) v = Math.min(v, DUCK_VOLUME);
        try {
            p.setVolume(v, v);
        } catch (IllegalStateException ignored) {
        }
    }

    /**
     * ClockActivity resumed / paused (main thread). While the face is in front the notification
     * moves to a low-importance channel, which also takes down a heads-up that already shows.
     */
    static void setFaceInFront(boolean inFront) {
        if (faceInFront == inFront) return;
        faceInFront = inFront;
        MAIN.removeCallbacks(REPOST);
        // Leaving the face: wait a moment. onNewIntent (ringing starts while the clock is in front)
        // pauses and resumes the activity, and a high-importance post in between would pop up.
        if (inFront) REPOST.run();
        else MAIN.postDelayed(REPOST, FACE_LEFT_DELAY_MS);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long FACE_LEFT_DELAY_MS = 800;
    private static final Runnable REPOST = new Runnable() {
        @Override
        public void run() {
            repost();
        }
    };

    private static void repost() {
        RingService s = self;
        if (s == null || s.kind == null || ringing == null) return;
        try {
            ((NotificationManager) s.getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID, s.notification(s.kind));
        } catch (Exception e) {
            Log.w(TAG, "ring notification update failed", e);
        }
    }

    private Notification notification(String k) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.deleteNotificationChannel(OLD_CHANNEL);
        // High importance for the full-screen intent; silent, the service plays the sound.
        NotificationChannel ch = new NotificationChannel(CHANNEL, getString(R.string.ring_channel), NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.enableVibration(false);
        nm.createNotificationChannel(ch);
        NotificationChannel quiet = new NotificationChannel(FACE_CHANNEL, getString(R.string.ring_channel), NotificationManager.IMPORTANCE_LOW);
        quiet.setSound(null, null);
        quiet.enableVibration(false);
        nm.createNotificationChannel(quiet);
        boolean face = faceInFront;

        PendingIntent show = PendingIntent.getActivity(this, 1,
                new Intent(this, ClockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getBroadcast(this, 10,
                new Intent(this, AlarmFire.class).setAction(AlarmFire.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        String wake = VoiceLink.wakeWord(this);
        Notification.Builder b = new Notification.Builder(this, face ? FACE_CHANNEL : CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(Timers.TIMER.equals(k) ? R.string.ring_timer_title : R.string.ring_alarm_title))
                .setContentText(wake.isEmpty() ? getString(R.string.ring_tap_to_stop) : getString(R.string.ring_hint_wake, wake))
                .setCategory(Notification.CATEGORY_ALARM)
                .setOngoing(true)
                .setContentIntent(show)
                .addAction(new Notification.Action.Builder(null, getString(R.string.ring_stop), stop).build());
        if (!face) b.setFullScreenIntent(show, true);
        if (Timers.ALARM.equals(k)) {
            PendingIntent snooze = PendingIntent.getBroadcast(this, 11,
                    new Intent(this, AlarmFire.class).setAction(AlarmFire.ACTION_SNOOZE), PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(null, getString(R.string.ring_snooze), snooze).build());
        }
        return b.build();
    }

    @Override
    public void onDestroy() {
        if (self == this) self = null;
        handler.removeCallbacksAndMessages(null);
        Changes.remove(onChange);
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
        if (tones != null) {
            tones.release();
            tones = null;
        }
        if (audio != null) {
            if (focus != null) audio.abandonAudioFocusRequest(focus);
            if (restoreAlarmVolume >= 0) {
                try {
                    audio.setStreamVolume(AudioManager.STREAM_ALARM, restoreAlarmVolume, 0);
                } catch (Exception ignored) {
                }
            }
        }
        if (wake != null && wake.isHeld()) wake.release();
        synchronized (RingService.class) {
            if (myGeneration == generation) running = false;
            if (ringing != null && myGeneration == generation) {   // destroyed without stop()
                ringing = null;
                VoiceLink.ringing(this, "");
            }
        }
        super.onDestroy();
    }
}
