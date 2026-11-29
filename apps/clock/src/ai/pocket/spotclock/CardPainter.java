package ai.pocket.spotclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;

/**
 * What Spot Voice heard and did, over a dimmed face:
 * LISTENING = pill with three breathing dots and "Ich höre zu" (U11-Zuhoeren);
 * VOLUME with a level = dial with the level of 10 (U11-Lautstaerke);
 * every other kind = info card at the bottom, x 92-388, y 306-390 (U11-Antwort, U11-Fehler):
 * icon (token or the kind's default), line 1 in Value 24 (Text 18 when it does not fit),
 * line 2 in 14 Gray. Fades in and out (200 ms); a card replacing a visible one appears at once.
 * Night palette on the night face. The text is parsed and laid out once per overlay.
 */
final class CardPainter {
    private static final int CARD = 0;
    private static final int LISTENING = 1;
    private static final int VOLUME = 2;

    /** Card geometry (centre y 108 = board y 348). */
    private static final float CARD_X0 = -148f;
    private static final float CARD_X1 = 148f;
    private static final float CARD_Y0 = 66f;
    private static final float CARD_Y1 = 150f;
    private static final float CARD_CY = 108f;
    private static final float TEXT_X = -80f;
    private static final float TEXT_W = 206f;
    private static final float ICON_X = -110f;

    private final Context ctx;
    private final Icons icons;

    /** The overlay laid out (kept while it is replaced, to skip the fade-in). */
    private Overlay.Item item;
    /** The overlay of the current frame, and its fade. */
    private Overlay.Item shown;
    private float alpha;
    private int type;
    private boolean error;
    private int icon;
    private String line1;
    private String line2;
    private boolean wrapped;
    private float size1;
    private String level;
    private String volumeOf;
    private int volume;
    private float listenW;
    private boolean fadeIn;

    private final Paint scrim = Theme.fill();
    private final Paint surface = Theme.fill();
    private final Paint outline = Theme.stroke(1f);
    private final Paint dot = Theme.fill();
    private final TextPaint title = Theme.text(Theme.SANS_MEDIUM, Theme.VALUE, Theme.IVORY, Paint.Align.LEFT);
    private final TextPaint sub = Theme.text(Theme.SANS, Theme.SECONDARY, Theme.GRAY, Paint.Align.LEFT);
    private final TextPaint listen = Theme.text(Theme.SANS, Theme.TEXT, Theme.IVORY, Paint.Align.LEFT);
    private final TextPaint levelText = Theme.text(Theme.SERIF, Theme.DISPLAY_L, Theme.IVORY, Paint.Align.CENTER);
    private final TextPaint label = Theme.label(Theme.GRAY, Paint.Align.CENTER);
    private final Paint volTrack = Theme.arc(7f);
    private final Paint volArc = Theme.arc(7f);
    private final RectF rect = new RectF();
    private final RectF volRect = new RectF(-230.5f, -230.5f, 230.5f, 230.5f);

    CardPainter(Context ctx, Icons icons) {
        this.ctx = ctx;
        this.icons = icons;
    }

    /**
     * Dims the face behind the overlay {@code it} (null = none; then nothing is drawn). The
     * light ring goes between this and {@link #drawContent}.
     */
    void drawScrim(Canvas c, Frame f, Overlay.Item it, boolean night) {
        shown = it;
        if (it == null) {
            item = null;
            return;
        }
        if (it != item) prepare(it);
        long up = f.up;
        float in = fadeIn ? Math.min(1f, (up - it.since) / (float) Theme.FADE_MS) : 1f;
        float out = Math.min(1f, (it.until - up) / (float) Theme.FADE_MS);
        alpha = Math.max(0f, Math.min(in, out));
        if (alpha < 1f || type == LISTENING) f.animate();
        else f.wakeAt(it.until - Theme.FADE_MS);

        float behind = type == LISTENING ? Theme.FACE_BEHIND_LISTENING
                : type == VOLUME ? Theme.FACE_BEHIND_VOLUME : Theme.FACE_BEHIND_CARD;
        if (night) behind = Math.max(behind, 0.75f);   // the night face behind a card stays >= 3:1
        scrim.setColor(Theme.alpha(night ? Theme.BLACK : Theme.SLATE, (1f - behind) * alpha));
        c.drawCircle(0f, 0f, Theme.RIM, scrim);
    }

    /** The card, pill or dial of the overlay passed to {@link #drawScrim} in this frame. */
    void drawContent(Canvas c, Frame f, boolean night) {
        Overlay.Item it = shown;
        if (it == null) return;
        if (type == LISTENING) drawListening(c, f.up - it.since, alpha, night);
        else if (type == VOLUME) drawVolume(c, alpha, night);
        else drawCard(c, alpha, night);
    }

    // ------------------------------------------------------------ layout --

    private void prepare(Overlay.Item it) {
        Overlay.Item prev = item;
        fadeIn = prev == null || prev.until <= it.since;
        item = it;
        OverlayText o = OverlayText.parse(it.text, it.kind);
        error = Overlay.ERROR.equals(it.kind);
        icon = Icons.res(o.icon);
        line2 = null;
        wrapped = false;
        if (Overlay.LISTENING.equals(it.kind)) {
            type = LISTENING;
            String s = o.line1;
            if (s.isEmpty() || "…".equals(s) || "...".equals(s)) s = ctx.getString(R.string.overlay_listening);
            line1 = FacePainter.fit(s, listen, 300f);
            listenW = listen.measureText(line1);
            return;
        }
        if (o.volume >= 0) {
            type = VOLUME;
            volume = o.volume;
            level = String.valueOf(o.volume);
            volumeOf = ctx.getString(R.string.volume_of);
            return;
        }
        type = CARD;
        String a = o.line1;
        String b = o.line2;
        if (a.isEmpty() && b != null) {
            a = b;
            b = null;
        }
        size1 = width(a, Theme.VALUE) <= TEXT_W ? Theme.VALUE : Theme.TEXT;
        title.setTextSize(size1);
        if (b != null) {
            line1 = FacePainter.fit(a, title, TEXT_W);
            line2 = FacePainter.fit(b, sub, TEXT_W);
        } else if (title.measureText(a) <= TEXT_W) {
            line1 = a;
        } else {
            int cut = wrapAt(a);
            line1 = a.substring(0, cut).trim();
            line2 = FacePainter.fit(a.substring(cut).trim(), title, TEXT_W);
            wrapped = true;
        }
    }

    private float width(String s, float size) {
        title.setTextSize(size);
        return title.measureText(s);
    }

    /** Where to break {@code s} (title paint, Text size) so the first part fits: the last space that fits, else by width. */
    private int wrapAt(String s) {
        int fits = title.breakText(s, true, TEXT_W, null);
        if (fits <= 0 || fits >= s.length()) return Math.max(1, Math.min(s.length(), fits));
        int space = s.lastIndexOf(' ', fits);
        return space > 0 ? space : fits;
    }

    // -------------------------------------------------------------- draw --

    private void drawCard(Canvas c, float a, boolean night) {
        rect.set(CARD_X0, CARD_Y0, CARD_X1, CARD_Y1);
        surface.setColor(Theme.alpha(night ? Theme.BLACK : Theme.SURFACE, a));
        c.drawRoundRect(rect, 26f, 26f, surface);
        int line = error ? Theme.alpha(Theme.RED, Theme.A40)
                : night ? Theme.alpha(Theme.CLAY_DARK, Theme.A40) : Theme.alpha(Theme.IVORY, Theme.A12);
        outline.setColor(Theme.alpha(line, a));
        rect.inset(-0.5f, -0.5f);
        c.drawRoundRect(rect, 26.5f, 26.5f, outline);

        int iconColor = error ? (night ? Theme.alpha(Theme.RED, Theme.A70) : Theme.RED) : Theme.CLAY;
        icons.draw(c, icon, ICON_X, CARD_CY, 32f, Theme.alpha(iconColor, a));

        title.setTextSize(wrapped ? Theme.TEXT : size1);
        title.setColor(Theme.alpha(night ? Theme.NIGHT : Theme.IVORY, a));
        if (line2 == null) {
            c.drawText(line1, TEXT_X, Theme.baseline(CARD_CY, size1), title);
        } else if (wrapped) {
            c.drawText(line1, TEXT_X, 102.8f, title);
            c.drawText(line2, TEXT_X, 125.9f, title);
        } else {
            boolean big = size1 == Theme.VALUE;
            c.drawText(line1, TEXT_X, big ? 107.3f : 105.2f, title);
            sub.setColor(Theme.alpha(night ? Theme.CLAY_DARK : Theme.GRAY, a));
            c.drawText(line2, TEXT_X, big ? 128f : 124.5f, sub);
        }
    }

    /** Pill y 318-382 with three dots (opacity .25 -> 1 -> .25 over 1.2 s, 0.2 s apart) and the text. */
    private void drawListening(Canvas c, long t, float a, boolean night) {
        float content = 3 * 10f + 2 * 10f + 16f + listenW;
        float w = Math.max(240f, content + 48f);
        rect.set(-w / 2f, 78f, w / 2f, 142f);
        surface.setColor(Theme.alpha(night ? Theme.BLACK : Theme.SURFACE, a));
        c.drawRoundRect(rect, 32f, 32f, surface);
        outline.setColor(Theme.alpha(night ? Theme.alpha(Theme.CLAY_DARK, Theme.A40) : Theme.alpha(Theme.IVORY, Theme.A12), a));
        rect.inset(-0.5f, -0.5f);
        c.drawRoundRect(rect, 32.5f, 32.5f, outline);
        float x0 = -content / 2f;
        for (int i = 0; i < 3; i++) {
            float p = (((t - i * 200L) % 1200L) + 1200L) % 1200L / 1200f;
            float da = !Theme.motion() ? 1f
                    : p < 0.4f ? 0.25f + 0.75f * ease(p / 0.4f) : 1f - 0.75f * ease((p - 0.4f) / 0.6f);
            dot.setColor(Theme.alpha(Theme.CLAY, da * a));
            c.drawCircle(x0 + 5f + i * 20f, 110f, 5f, dot);
        }
        listen.setColor(Theme.alpha(night ? Theme.NIGHT : Theme.IVORY, a));
        c.drawText(line1, x0 + 66f, Theme.baseline(110f, Theme.TEXT), listen);
    }

    private static float ease(float x) {
        float v = Math.max(0f, Math.min(1f, x));
        return v * v * (3f - 2f * v);
    }

    /** Arc from 7:30 over 270° (27° per step) and a centre disc with icon, level and "VON 10". */
    private void drawVolume(Canvas c, float a, boolean night) {
        volTrack.setColor(night ? Theme.alpha(Theme.CLAY_DARK, Theme.A40 * a) : Theme.alpha(Theme.IVORY, Theme.A12 * a));
        c.drawArc(volRect, 135f, 270f, false, volTrack);
        if (volume > 0) {
            volArc.setColor(Theme.alpha(night ? Theme.NIGHT : Theme.IVORY, a));
            c.drawArc(volRect, 135f, 27f * volume, false, volArc);
        }
        surface.setColor(Theme.alpha(night ? Theme.BLACK : Theme.SURFACE, a));
        c.drawCircle(0f, 0f, 80f, surface);
        if (night) {
            outline.setColor(Theme.alpha(Theme.alpha(Theme.CLAY_DARK, Theme.A40), a));
            c.drawCircle(0f, 0f, 80.5f, outline);
        }
        icons.draw(c, icon, 0f, -33.6f, 30f, Theme.alpha(night ? Theme.NIGHT : Theme.IVORY, a));
        levelText.setColor(Theme.alpha(night ? Theme.NIGHT : Theme.IVORY, a));
        c.drawText(level, 0f, 23f, levelText);
        label.setColor(Theme.alpha(night ? Theme.CLAY_DARK : Theme.GRAY, a));
        c.drawText(volumeOf, 0f, 45.6f, label);
    }
}
