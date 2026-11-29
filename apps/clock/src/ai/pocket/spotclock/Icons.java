package ai.pocket.spotclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.LongSparseArray;

/**
 * The one line-icon set of Spot 1.1 (res/drawable/icon_*.xml: 24 grid, 2 px strokes, round
 * caps, white), tinted when drawn. Every (icon, size) pair gets its own drawable, so the vector
 * cache is rendered once and a frame only sets the alpha: no allocation while animating.
 */
final class Icons {
    private static final class Entry {
        final Drawable d;
        int rgb = 0;
        int alpha = 255;

        Entry(Drawable d) {
            this.d = d;
        }
    }

    private final Context ctx;
    private final LongSparseArray<Entry> cache = new LongSparseArray<>();

    Icons(Context ctx) {
        this.ctx = ctx;
    }

    /** Drawable of an icon token ({@link OverlayText#ICONS}); unknown names get the help icon. */
    static int res(String name) {
        if (name == null) return R.drawable.icon_help;
        switch (name) {
            case "timer": return R.drawable.icon_timer;
            case "alarm": return R.drawable.icon_alarm;
            case "snooze": return R.drawable.icon_snooze;
            case "sleep": return R.drawable.icon_sleep;
            case "time": return R.drawable.icon_time;
            case "date": return R.drawable.icon_date;
            case "weather": return R.drawable.icon_weather;
            case "rain": return R.drawable.icon_rain;
            case "music": return R.drawable.icon_music;
            case "radio": return R.drawable.icon_radio;
            case "volume": return R.drawable.icon_volume;
            case "mute": return R.drawable.icon_mute;
            case "question": return R.drawable.icon_question;
            case "error": return R.drawable.icon_error;
            case "check": return R.drawable.icon_check;
            case "mic": return R.drawable.icon_mic;
            default: return R.drawable.icon_help;
        }
    }

    /** Draws icon {@code resId}, {@code size} units square, centred on (cx, cy), in {@code color} (with alpha). */
    void draw(Canvas c, int resId, float cx, float cy, float size, int color) {
        long key = ((long) resId << 16) | (Math.round(size * 4f) & 0xFFFF);
        Entry e = cache.get(key);
        if (e == null) {
            Drawable d = ctx.getDrawable(resId);
            if (d == null) return;
            e = new Entry(d.mutate());
            cache.put(key, e);
        }
        int a = color >>> 24;
        if (a == 0) return;
        int rgb = color | 0xFF000000;
        if (e.rgb != rgb) {
            e.rgb = rgb;
            e.d.setTint(rgb);
        }
        if (e.alpha != a) {
            e.alpha = a;
            e.d.setAlpha(a);
        }
        int half = Math.round(size / 2f);
        int x = Math.round(cx);
        int y = Math.round(cy);
        e.d.setBounds(x - half, y - half, x + half, y + half);
        e.d.draw(c);
    }
}
