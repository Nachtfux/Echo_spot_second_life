package ai.pocket.spotclock;

import android.content.Context;
import android.graphics.Canvas;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * The clock for the round 480x480 Spot display (design "Spot 1.1 Oberfläche", boards U11-*),
 * drawn in a 480-unit space centred on the screen. This view picks the face and stacks the
 * layers; the painters draw them:
 * <pre>
 *   face      FacePainter (day) | NightPainter | MusicPainter | RingingPainter
 *   timer     TimerLayer (below the hands; inside the day and night faces)
 *   scrim+card CardPainter (info card, listening pill, volume dial; never while ringing)
 *   ring      RingPainter (light ring at the rim, on every face)
 * </pre>
 * It ticks once a second (day), once a minute (night) and at 30 fps only while something
 * visible animates, and not at all while the window is not visible. Nothing is allocated per
 * frame. Brightness follows the room light ({@link NightListener}); a dark room gives the
 * night face. Texts come from res/values*; weekday and month names follow the system locale.
 */
public class ClockView extends View {
    /** What a tap at the last touch position means ({@link #tapZone}). */
    static final String TAP_APPS = "apps";
    static final String TAP_STOP = "stop";
    static final String TAP_SNOOZE = "snooze";
    static final String TAP_PREVIOUS = "previous";
    static final String TAP_NEXT = "next";
    static final String TAP_PLAY_PAUSE = "play_pause";
    /** Now playing: show / hide the three controls. */
    static final String TAP_CONTROLS = "controls";
    static final String TAP_HIDE_CONTROLS = "hide_controls";
    /** Night: show the time big for 3 s. */
    static final String TAP_NIGHT_TIME = "night_time";
    /** Ringing, first second: a stray tap outside Stop / Snooze does nothing. */
    static final String TAP_NONE = "none";

    private static final int FACE_DAY = 0;
    private static final int FACE_NIGHT = 1;
    private static final int FACE_NOW_PLAYING = 2;
    private static final int FACE_RINGING = 3;
    /** Stray taps while ringing count as Stop only after this long (avoids an accidental stop). */
    private static final long RING_GRACE_MS = 1000;

    /** Brightness follows the room light: [night] = dark face, [brightness] 0..1 or -1 = system setting. */
    interface NightListener {
        void onNightChanged(boolean night, float brightness);
    }

    // Room-light levels (lux bucket boundaries) and the screen brightness used for each.
    private static final float[] LUX_BOUNDS = {4f, 30f, 250f};
    private static final float[] BRIGHTNESS = {0.05f, 0.25f, 0.6f, -1f};
    private static final long BUCKET_SETTLE_MS = 4000;

    private final Frame frame = new Frame();
    private final Icons icons;
    private final FacePainter day;
    private final NightPainter nightFace = new NightPainter();
    private final MusicPainter music;
    private final RingingPainter ringingFace;
    private final TimerLayer timer;
    private final RingPainter ring = new RingPainter();
    private final CardPainter card;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean night;
    private int face = FACE_DAY;
    private boolean visible;
    private float brightness = -1f;
    private NightListener nightListener;
    private SensorManager sensors;
    private Sensor lightSensor;
    private boolean sensorOn;
    private volatile float lux = -1f;
    /** adb test hook (VoiceLink DEBUG_LUX, needs DUMP): room light in lux instead of the sensor, -1 = sensor. */
    static volatile float debugLux = -1f;
    private int lightBucket = -1;
    private int reportedBucket = -2;
    private int pendingBucket = -1;
    private long pendingSince;
    private float downX = -1f;
    private float downY = -1f;
    private boolean swiped;
    private long ringingSince;
    private long lastWeatherCheck;

    private final SensorEventListener lightListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent e) {
            float v = e.values[0];
            lux = lux < 0 ? v : lux * 0.6f + v * 0.4f;
            postInvalidate();   // react quickly even while the night face ticks only every minute
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    /** Next frame; the watchdog re-post keeps the clock going if a frame is skipped. onDraw reschedules. */
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!visible) return;
            invalidate();
            handler.postDelayed(this, 1000);
        }
    };

    /** Overlay, ringing, timer/alarm, voice state or now playing changed: redraw now. */
    private final Runnable changed = new Runnable() {
        @Override
        public void run() {
            if (!visible) return;
            handler.removeCallbacks(tick);
            invalidate();
            handler.postDelayed(tick, 1000);
        }
    };

    private final Runnable weatherDone = new Runnable() {
        @Override
        public void run() {
            postInvalidate();
        }
    };

    private final Runnable coverReady = new Runnable() {
        @Override
        public void run() {
            invalidate();
        }
    };

    public ClockView(Context context) {
        super(context);
        icons = new Icons(context);
        day = new FacePainter(context, icons);
        music = new MusicPainter(context, icons, coverReady);
        ringingFace = new RingingPainter(context);
        timer = new TimerLayer(context, icons);
        card = new CardPainter(context, icons);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void setNightListener(NightListener l) {
        nightListener = l;
        reportedBucket = -2;
    }

    /** Screen brightness the clock uses right now (-1 = system setting), for the apps screen. */
    float brightness() {
        return brightness;
    }

    /** A new weather location: the complications show it at once. */
    void locationChanged() {
        day.invalidate();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Context c = getContext();
        VoiceLink.init(c);
        Changes.add(changed);
        Weather.load(c);
        lastWeatherCheck = 0;
        sensors = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        lightSensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
    }

    @Override
    protected void onDetachedFromWindow() {
        setTicking(false);
        Changes.remove(changed);
        super.onDetachedFromWindow();
    }

    /** Ticks and the light sensor run only while the face is on screen. */
    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        setTicking(isVisible);
    }

    private void setTicking(boolean on) {
        visible = on;
        handler.removeCallbacks(tick);
        if (lightSensor != null && on != sensorOn) {
            sensorOn = on;
            if (on) sensors.registerListener(lightListener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL);
            else sensors.unregisterListener(lightListener);
        }
        if (on) {
            VoiceLink.queryState(getContext());   // Spot Voice answers with its STATE
            invalidate();
            handler.postDelayed(tick, 1000);
        }
    }

    /** After a frame: the next one when a painter needs it, else on the next second (day) or minute (night). */
    private void schedule(long now, long up) {
        if (!visible) return;
        long next = night && face == FACE_NIGHT ? 60000 - (now % 60000) + 20 : 1000 - (now % 1000);
        long delay = Math.min(next, frame.wake - up);
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, Math.max(16, delay));
    }

    // ---------------------------------------------------------------- taps --

    /** A tap is a touch that did not move more than {@link Theme#SWIPE} units; swipes do nothing. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float scale = Math.max(0.01f, Math.min(getWidth(), getHeight()) / 480f);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                swiped = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!swiped) {
                    float dx = e.getX() - downX;
                    float dy = e.getY() - downY;
                    if (dx * dx + dy * dy > Theme.SWIPE * Theme.SWIPE * scale * scale) swiped = true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!swiped) performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                swiped = true;
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Zone of the last touch-down on the face that is on screen (TAP_*). */
    String tapZone() {
        boolean ringing = RingService.ringing != null;
        float scale = Math.min(getWidth(), getHeight()) / 480f;
        if (scale <= 0 || downX < 0) return ringing ? TAP_STOP : face == FACE_NIGHT ? TAP_NIGHT_TIME : TAP_APPS;
        float x = (downX - getWidth() / 2f) / scale;
        float y = (downY - getHeight() / 2f) / scale;
        long up = SystemClock.uptimeMillis();
        if (ringing) {
            if (face == FACE_RINGING) {
                if (ringingFace.onSnooze(x, y)) return TAP_SNOOZE;
                if (ringingFace.onStop(x, y)) return TAP_STOP;
            }
            // Anywhere else (or on a face drawn before the ringing one): Stop, but not in the first second.
            long since = ringingSince == 0 ? up : ringingSince;
            return up - since >= RING_GRACE_MS ? TAP_STOP : TAP_NONE;
        }
        if (face == FACE_NIGHT) return TAP_NIGHT_TIME;
        if (face == FACE_NOW_PLAYING) {
            if (y < -150f) return TAP_APPS;                   // the time at the top
            if (!music.controlsShown(up)) return TAP_CONTROLS;
            String z = MusicPainter.controlAt(x, y);
            return z != null ? z : TAP_HIDE_CONTROLS;
        }
        return TAP_APPS;
    }

    /**
     * Acts on a tap: stop / snooze while ringing, the controls on the now-playing face, the big
     * time at night. Returns false for TAP_APPS, which the host handles (apps screen, close,
     * end the dream).
     */
    boolean handleTap() {
        String zone = tapZone();
        Context c = getContext();
        long up = SystemClock.uptimeMillis();
        if (TAP_STOP.equals(zone)) {
            RingService.stop(c);
        } else if (TAP_SNOOZE.equals(zone)) {
            RingService.snooze(c, 0);
        } else if (TAP_NONE.equals(zone)) {
            return true;
        } else if (TAP_NIGHT_TIME.equals(zone)) {
            nightFace.showTime(up);
        } else if (TAP_CONTROLS.equals(zone)) {
            music.showControls(up);
        } else if (TAP_HIDE_CONTROLS.equals(zone)) {
            music.hideControls(up);
        } else if (TAP_PREVIOUS.equals(zone) || TAP_NEXT.equals(zone) || TAP_PLAY_PAUSE.equals(zone)) {
            String op = TAP_PREVIOUS.equals(zone) ? NowPlayingService.PREVIOUS
                    : TAP_NEXT.equals(zone) ? NowPlayingService.NEXT : NowPlayingService.PLAY_PAUSE;
            music.pressed(zone, up);
            if (!NowPlayingService.media(op, null, null, null, null)) {
                // Not by colour alone: the error card names it (and pulses the ring red).
                Overlay.show(":error: " + getContext().getString(R.string.media_failed), Overlay.ERROR, 2500);
            }
        } else {
            return false;
        }
        changed.run();
        return true;
    }

    // ---------------------------------------------------------------- draw --

    @Override
    protected void onDraw(Canvas c) {
        if (getWidth() == 0 || getHeight() == 0) return;
        long now = System.currentTimeMillis();
        long up = SystemClock.uptimeMillis();
        frame.begin(now, up);
        updateLightBucket(now);
        boolean ringing = RingService.ringing != null;
        updateDescription(now, ringing);
        boolean dark = lightSensor != null && lightBucket >= 0 ? lightBucket == 0 : (frame.hour >= 22 || frame.hour < 7);
        night = dark && !ringing;
        int b = ringing ? 3 : (lightSensor != null && lightBucket >= 0 ? lightBucket : (night ? 0 : 3));
        if (b != reportedBucket) {
            reportedBucket = b;
            brightness = BRIGHTNESS[b];
            if (nightListener != null) nightListener.onNightChanged(night, brightness);
        }
        if (now - lastWeatherCheck > 60000) {
            lastWeatherCheck = now;
            Weather.maybeFetch(getContext(), weatherDone);
        }
        if (ringing) {
            if (ringingSince == 0) ringingSince = up;
        } else {
            ringingSince = 0;
        }

        c.drawColor(night ? Theme.BLACK : Theme.SLATE);
        float scale = Math.min(getWidth(), getHeight()) / 480f;
        c.save();
        c.translate(getWidth() / 2f, getHeight() / 2f);
        c.scale(scale, scale);
        Overlay.Item o = Overlay.visible();
        if (!ringing) timer.update(frame);
        if (ringing) {
            face = FACE_RINGING;
            ringingFace.draw(c, frame);
        } else if (night) {
            face = FACE_NIGHT;
            nightFace.draw(c, frame, timer);
        } else if (NowPlaying.show()) {
            face = FACE_NOW_PLAYING;
            music.draw(c, frame, scale, timer);
        } else {
            face = FACE_DAY;
            day.draw(c, frame, scale, timer.timer, timer.pill);
            timer.drawDay(c);
            day.drawHands(c, frame);
        }
        // Scrim, light ring, card (boards U11-Zuhoeren / U11-Antwort). No card over the ringing
        // face, so its Stop button stays free; the light ring may still show.
        card.drawScrim(c, frame, ringing ? null : o, night);
        ring.draw(c, frame, o, VoiceLink.isActive(), night);
        card.drawContent(c, frame, night);
        c.restore();
        schedule(now, up);
    }

    private long describedMinute = Long.MIN_VALUE;
    private boolean describedRinging;

    /** Screen reader: the time, or that something rings (double-tap lands on Stop). Once a minute. */
    private void updateDescription(long now, boolean ringing) {
        if (frame.minuteKey == describedMinute && ringing == describedRinging) return;
        describedMinute = frame.minuteKey;
        describedRinging = ringing;
        setContentDescription(ringing ? getContext().getString(R.string.a11y_ringing)
                : getContext().getString(R.string.a11y_time, frame.hhmm(now)));
    }

    /** Lux -> bucket 0 (dark) .. 3 (bright), with hysteresis and a settle time against flicker. */
    private void updateLightBucket(long now) {
        float d = debugLux;
        if (d >= 0f && lightSensor != null) {   // test hook: jump straight to the level, no settle time
            int want = 0;
            for (float bound : LUX_BOUNDS) if (d >= bound) want++;
            lightBucket = want;
            pendingBucket = -1;
            return;
        }
        float l = lux;
        if (lightSensor == null || l < 0) return;
        int want = 0;
        for (float bound : LUX_BOUNDS) if (l >= bound) want++;
        if (lightBucket >= 0 && want != lightBucket) {
            // Only move when clearly past the boundary (±40 %).
            int lo = Math.min(want, lightBucket);
            float bound = LUX_BOUNDS[lo];
            boolean upwards = want > lightBucket;
            if (upwards ? l < bound * 1.4f : l > bound * 0.6f) want = lightBucket;
        }
        if (lightBucket < 0) {
            lightBucket = want;
            android.util.Log.i("SpotClock", "room light " + Math.round(l) + " lux -> level " + want);
            return;
        }
        if (want == lightBucket) {
            pendingBucket = -1;
            return;
        }
        if (want != pendingBucket) {
            pendingBucket = want;
            pendingSince = now;
        } else if (now - pendingSince >= BUCKET_SETTLE_MS) {
            lightBucket = want;
            pendingBucket = -1;
            android.util.Log.i("SpotClock", "room light " + Math.round(l) + " lux -> level " + want);
        }
    }
}
