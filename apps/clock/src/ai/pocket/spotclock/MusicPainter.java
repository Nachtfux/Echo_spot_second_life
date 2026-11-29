package ai.pocket.spotclock;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.text.TextPaint;
import android.util.Log;

import java.util.HashMap;

/**
 * Now playing (board U11-Musik): the cover masked as a circle with the reading gradient, the
 * progress on the rim, the time (or the running timer) at the top, title and "ARTIST · APP" at
 * the bottom. A tap shows the three round controls for 4 s, then they fade. The cover, mask and
 * gradient are composed into one bitmap off the UI thread whenever the cover or size changes.
 */
final class MusicPainter {
    static final float SIDE_X = 96f;
    static final float SIDE_R = 28f;
    static final float PLAY_R = 40f;
    private static final long CONTROLS_MS = 4000;
    private static final long FLASH_MS = 300;

    private final Context ctx;
    private final Icons icons;
    private final Runnable onCover;
    private final Handler main = new Handler(Looper.getMainLooper());

    private Bitmap coverSource;
    private int coverPx;
    private Bitmap cover;
    private int generation;

    private long controlsFrom = -1;
    private long controlsUntil = -1;
    private String flashZone;
    private long flashAt = -1;

    private String keyTitle;
    private String keyArtist;
    private String keyPkg;
    private long keyMinute = Long.MIN_VALUE;
    private String title = "";
    private String artist = "";
    private String time = "";
    private String paused;
    private final HashMap<String, String> appNames = new HashMap<>();

    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint track = Theme.stroke(4f);
    /** Dark band under track and progress: the arc stays visible on light covers. */
    private final Paint under = Theme.stroke(8f);
    private final TextPaint pausedText = Theme.text(Theme.SANS_MEDIUM, Theme.TEXT, Theme.IVORY, Paint.Align.CENTER);
    private final Paint progress = Theme.arc(4f);
    private final Paint button = Theme.fill();
    private final Paint flash = Theme.stroke(2f);
    private final TextPaint clock = Theme.text(Theme.SANS_MEDIUM, Theme.VALUE, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint titleText = Theme.text(Theme.SERIF, Theme.DISPLAY_M, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint artistText = Theme.label(Theme.alpha(Theme.IVORY, Theme.A70), Paint.Align.CENTER);
    private final RectF full = new RectF(-Theme.RIM, -Theme.RIM, Theme.RIM, Theme.RIM);
    private final RectF arcRect = new RectF(-224f, -224f, 224f, 224f);

    MusicPainter(Context ctx, Icons icons, Runnable onCover) {
        this.ctx = ctx;
        this.icons = icons;
        this.onCover = onCover;
        track.setColor(Theme.alpha(Theme.IVORY, Theme.COVER_TRACK));
        progress.setColor(Theme.IVORY);
        under.setColor(Theme.alpha(Theme.SLATE, 0.6f));
        // Safety net for light covers (the scrim does most of the work).
        int shade = Theme.alpha(Theme.SLATE, Theme.A70);
        clock.setShadowLayer(6f, 0f, 1f, shade);
        titleText.setShadowLayer(6f, 0f, 1f, shade);
        artistText.setShadowLayer(6f, 0f, 1f, shade);
        pausedText.setShadowLayer(6f, 0f, 1f, shade);
    }

    // ------------------------------------------------------------ controls --

    boolean controlsShown(long up) {
        return up >= controlsFrom && up < controlsUntil;
    }

    void showControls(long up) {
        if (!controlsShown(up)) controlsFrom = up;
        controlsUntil = up + CONTROLS_MS;
    }

    void hideControls(long up) {
        controlsUntil = Math.min(controlsUntil, up + Theme.FADE_MS);
    }

    /** A control was tapped: short ring around it, the controls stay for another 4 s. */
    void pressed(String zone, long up) {
        flashZone = zone;
        flashAt = up;
        showControls(up);
    }

    /** Zone of a tap at (x, y) while the controls are shown, or null (empty space). */
    static String controlAt(float x, float y) {
        float side = SIDE_R + 10f;
        float play = PLAY_R + 6f;
        if (sq(x + SIDE_X) + sq(y) <= side * side) return ClockView.TAP_PREVIOUS;
        if (sq(x - SIDE_X) + sq(y) <= side * side) return ClockView.TAP_NEXT;
        if (sq(x) + sq(y) <= play * play) return ClockView.TAP_PLAY_PAUSE;
        return null;
    }

    private static float sq(float v) {
        return v * v;
    }

    // ---------------------------------------------------------------- draw --

    void draw(Canvas c, Frame f, float scale, TimerLayer timer) {
        ensureCover(Math.max(1, Math.round(2 * Theme.RIM * scale)));
        updateTexts(f);
        boolean playing = NowPlaying.playing;
        if (cover != null) {
            // Paused: the cover steps back, so playing and paused differ from across the room.
            bitmapPaint.setAlpha(playing ? 255 : Math.round(255 * Theme.A40));
            c.drawBitmap(cover, null, full, bitmapPaint);
        } else {
            icons.draw(c, R.drawable.icon_music, 0f, -40f, 120f, Theme.alpha(Theme.IVORY, Theme.A12));
        }

        c.drawCircle(0f, 0f, 224f, under);
        c.drawCircle(0f, 0f, 224f, track);
        long dur = NowPlaying.duration;
        if (dur > 0) {
            float p = Math.max(0f, Math.min(1f, NowPlaying.currentPosition() / (float) dur));
            if (p > 0f) c.drawArc(arcRect, -90f, 360f * p, false, progress);
        }

        if (timer.timer) timer.drawTop(c);
        else c.drawText(time, 0f, -177.5f, clock);

        c.drawText(title, 0f, 106f, titleText);
        if (!artist.isEmpty()) c.drawText(artist, 0f, 133f, artistText);
        if (!playing && !controlsShown(f.up)) {
            icons.draw(c, R.drawable.icon_play, 0f, 0f, 48f, Theme.alpha(Theme.IVORY, Theme.A70));
            c.drawText(paused, 0f, 170f, pausedText);
        }

        drawControls(c, f);
    }

    private void drawControls(Canvas c, Frame f) {
        long up = f.up;
        if (!controlsShown(up)) return;
        float in = Math.min(1f, (up - controlsFrom) / (float) Theme.FADE_MS);
        float out = Math.min(1f, (controlsUntil - up) / (float) Theme.FADE_MS);
        float a = Math.max(0f, Math.min(in, out));
        if (a < 1f || up - flashAt < FLASH_MS) f.animate();
        else f.wakeAt(controlsUntil - Theme.FADE_MS);

        button.setColor(Theme.alpha(Theme.SLATE, Theme.BUTTON_SECONDARY * a));
        c.drawCircle(-SIDE_X, 0f, SIDE_R, button);
        c.drawCircle(SIDE_X, 0f, SIDE_R, button);
        int glyph = Theme.alpha(Theme.IVORY, a);
        icons.draw(c, R.drawable.icon_prev, -SIDE_X, 0f, 24f, glyph);
        icons.draw(c, R.drawable.icon_next, SIDE_X, 0f, 24f, glyph);
        button.setColor(Theme.alpha(Theme.IVORY, a));
        c.drawCircle(0f, 0f, PLAY_R, button);
        icons.draw(c, NowPlaying.playing ? R.drawable.icon_pause : R.drawable.icon_play, 0f, 0f, 30f,
                Theme.alpha(Theme.SLATE, a));

        long ft = up - flashAt;
        if (flashZone != null && ft >= 0 && ft < FLASH_MS) {
            float fa = 1f - ft / (float) FLASH_MS;
            boolean big = ClockView.TAP_PLAY_PAUSE.equals(flashZone);
            float x = ClockView.TAP_PREVIOUS.equals(flashZone) ? -SIDE_X : ClockView.TAP_NEXT.equals(flashZone) ? SIDE_X : 0f;
            flash.setColor(Theme.alpha(Theme.IVORY, Theme.A40 * fa * a));
            c.drawCircle(x, 0f, (big ? PLAY_R : SIDE_R) + 4f + 6f * (1f - fa), flash);
        }
    }

    private void updateTexts(Frame f) {
        String t = NowPlaying.title;
        String ar = NowPlaying.artist;
        String pkg = NowPlaying.pkg;
        if (!eq(t, keyTitle) || !eq(ar, keyArtist) || !eq(pkg, keyPkg)) {
            keyTitle = t;
            keyArtist = ar;
            keyPkg = pkg;
            title = FacePainter.fit(t == null ? "" : t, titleText, 340f);
            String app = appName(pkg);
            String a = ar == null ? "" : ar.trim();
            String line = a.isEmpty() ? app : app.isEmpty() ? a : a + " · " + app;
            artist = FacePainter.fit(line.toUpperCase(f.locale), artistText, 300f);
        }
        if (f.minuteKey != keyMinute) {
            keyMinute = f.minuteKey;
            time = f.hhmm(f.now);
            paused = ctx.getString(R.string.now_playing_paused);
        }
    }

    private String appName(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "";
        String n = appNames.get(pkg);
        if (n != null) return n;
        try {
            PackageManager pm = ctx.getPackageManager();
            n = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            n = "";
        }
        appNames.put(pkg, n);
        return n;
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    // --------------------------------------------------------------- cover --

    private void ensureCover(int px) {
        final Bitmap art = NowPlaying.art;
        if (art == coverSource && px == coverPx) return;
        coverSource = art;
        coverPx = px;
        final int gen = ++generation;
        if (art == null) {
            cover = null;
            return;
        }
        final int size = px;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                final Bitmap out = compose(art, size);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != generation) return;
                        cover = out;
                        onCover.run();
                    }
                });
            }
        }, "spotclock-cover");
        t.start();
    }

    /** Centre-cropped cover as a circle of {@code size} px with the gradient for the texts baked in. */
    static Bitmap compose(Bitmap art, int size) {
        try {
            Bitmap src = art;
            if (src.getConfig() == Bitmap.Config.HARDWARE) src = src.copy(Bitmap.Config.ARGB_8888, false);
            if (src == null) return null;
            int side = Math.min(src.getWidth(), src.getHeight());
            if (side <= 0) return null;
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(out);
            float k = size / (float) side;
            Matrix m = new Matrix();
            m.setTranslate(-(src.getWidth() - side) / 2f, -(src.getHeight() - side) / 2f);
            m.postScale(k, k);
            BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(m);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setShader(shader);
            float r = size / 2f;
            cv.drawCircle(r, r, r, p);
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setShader(new LinearGradient(0f, 0f, 0f, size,
                    // ~70 % Slate behind the time at the top, so it reads on white covers too.
                    new int[]{Theme.alpha(Theme.SLATE, 0.85f), Theme.alpha(Theme.SLATE, 0.62f),
                            Theme.alpha(Theme.SLATE, 0.10f), Theme.alpha(Theme.SLATE, 0.45f),
                            Theme.alpha(Theme.SLATE, 0.92f)},
                    new float[]{0f, 0.17f, 0.32f, 0.55f, 0.80f}, Shader.TileMode.CLAMP));
            cv.drawCircle(r, r, r, g);
            return out;
        } catch (Throwable e) {
            Log.w("SpotClock", "cover failed: " + e);
            return null;
        }
    }
}
