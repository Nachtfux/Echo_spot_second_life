package ai.pocket.spotclock;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;

/**
 * The light ring at the rim (r 232-240, glowing inwards): what Spot is doing, on every face.
 * Mapping (shared contract with Spot Voice's overlays):
 * LISTENING = Clay ring breathes (1.6 s); HEARD = rotating Clay segment ("working");
 * OK / MUSIC / VOLUME / INFO = a short run of the segment that fades out; ERROR = one red
 * pulse, then gone; no overlay but voice state "active" (assistant conversation) = slow Clay
 * pulse; otherwise no ring. A failed tap command gets the red pulse too ({@link #error}).
 * Dimmed on the night face. Shaders are created once; a frame only rotates and sets alphas.
 */
final class RingPainter {
    /** Segment run of OK-like overlays: the card's time, at most this long; the second half fades. */
    private static final long RUN_MS = 4000;
    private static final long SPIN_MS = 1400;
    private static final long PULSE_MS = 3200;
    private static final long ERROR_IN = 150;
    private static final long ERROR_HOLD = 650;
    private static final long ERROR_OUT = 1450;

    private final Paint clayGlow = Theme.fill();
    private final Paint redGlow = Theme.fill();
    private final Paint band = Theme.stroke(8f);
    private final Paint segment = Theme.stroke(9f);
    private long errorAt = -1;

    RingPainter() {
        clayGlow.setShader(glow(Theme.CLAY));
        redGlow.setShader(glow(Theme.RED));
        int c0 = Theme.alpha(Theme.CLAY, 0f);
        segment.setShader(new SweepGradient(0f, 0f,
                new int[]{c0, Theme.alpha(Theme.CLAY, 0.25f), Theme.CLAY_LIGHT, Theme.CLAY, c0},
                new float[]{0f, 200f / 360f, 300f / 360f, 340f / 360f, 1f}));
    }

    /** Inset glow: transparent at r 190, half the colour from r 226 to the rim. */
    private static Shader glow(int color) {
        int c0 = Theme.alpha(color, 0f);
        int c5 = Theme.alpha(color, 0.5f);
        return new RadialGradient(0f, 0f, Theme.RIM, new int[]{c0, c0, c5, c5},
                new float[]{0f, 190f / Theme.RIM, 226f / Theme.RIM, 1f}, Shader.TileMode.CLAMP);
    }

    /** One red pulse now (e.g. a media tap that found no player). */
    void error(long up) {
        errorAt = up;
    }

    void draw(Canvas c, Frame f, Overlay.Item item, boolean active, boolean night) {
        float dim = night ? Theme.A70 : 1f;
        long up = f.up;
        boolean motion = Theme.motion();
        if (errorAt >= 0) {
            long t = up - errorAt;
            if (t < ERROR_OUT) {
                glowBand(c, Theme.RED, errorAlpha(t) * dim, 6f, 1f);
                f.animate();
                return;
            }
            errorAt = -1;
        }
        if (item != null) {
            long t = Math.max(0L, up - item.since);
            String k = item.kind;
            if (Overlay.LISTENING.equals(k)) {
                float b = !motion ? 1f
                        : 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * (t % Theme.BREATHE_MS) / Theme.BREATHE_MS);
                glowBand(c, Theme.CLAY, (0.55f + 0.45f * b) * dim, 8f, 1f);
                if (motion) f.animate();
            } else if (Overlay.HEARD.equals(k)) {
                if (motion) {
                    spin(c, t, dim);
                    f.animate();
                } else {
                    glowBand(c, Theme.CLAY, 0.8f * dim, 8f, 1f);
                }
            } else if (Overlay.VOLUME.equals(k)) {
                // The dial and its level arc are the feedback (U11-Lautstaerke); no ring on the same band.
            } else if (Overlay.ERROR.equals(k)) {
                if (t < ERROR_OUT) {
                    glowBand(c, Theme.RED, errorAlpha(t) * dim, 6f, 1f);
                    f.animate();
                }
            } else {
                long run = Math.min(item.duration(), RUN_MS);
                if (t < run) {
                    float half = run / 2f;
                    float a = t < half ? 1f : 1f - (t - half) / half;
                    if (motion) spin(c, t, a * dim);
                    else glowBand(c, Theme.CLAY, 0.8f * a * dim, 8f, 1f);
                    f.animate();
                }
            }
            return;
        }
        if (active) {
            float b = !motion ? 0.6f : 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * (up % PULSE_MS) / PULSE_MS);
            glowBand(c, Theme.CLAY, (0.2f + 0.45f * b) * dim, 4f, 0.6f);
            f.wakeAt(up + (motion ? Theme.SLOW_FRAME_MS : 1000L));
        }
    }

    private static float errorAlpha(long t) {
        if (t < ERROR_IN) return t / (float) ERROR_IN;
        if (t < ERROR_HOLD) return 1f;
        return Math.max(0f, 1f - (t - ERROR_HOLD) / (float) (ERROR_OUT - ERROR_HOLD));
    }

    private void glowBand(Canvas c, int color, float a, float width, float glowAmount) {
        if (a <= 0f) return;
        Paint g = color == Theme.RED ? redGlow : clayGlow;
        g.setAlpha(Math.round(255 * Math.min(1f, a * glowAmount)));
        c.drawCircle(0f, 0f, Theme.RIM, g);
        band.setColor(Theme.alpha(color, Math.min(1f, a)));
        band.setStrokeWidth(width);
        c.drawCircle(0f, 0f, Theme.RIM - width / 2f, band);
    }

    private void spin(Canvas c, long t, float a) {
        if (a <= 0f) return;
        segment.setAlpha(Math.round(255 * Math.min(1f, a)));
        c.save();
        c.rotate(360f * (t % SPIN_MS) / SPIN_MS);
        c.drawCircle(0f, 0f, Theme.RIM - 4.5f, segment);
        c.restore();
    }
}
