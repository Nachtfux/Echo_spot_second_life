package ai.pocket.spotclock;

/** Geometry of the apps screen on the round display (pure Java, host-tested by UiLogicTest). */
final class RoundLayout {
    /** Smallest scale of a row at the top or bottom edge. */
    static final float MIN_SCALE = 0.6f;

    private RoundLayout() {}

    /** Apps per row: two at the top (where the circle is narrow), then three; the last row takes the rest. */
    static int[] rows(int count) {
        if (count <= 0) return new int[0];
        if (count <= 2) return new int[]{count};
        int rest = count - 2;
        int n = 1 + (rest + 2) / 3;
        int[] r = new int[n];
        r[0] = 2;
        for (int i = 1; i < n; i++) {
            r[i] = Math.min(3, rest);
            rest -= r[i];
        }
        return r;
    }

    /**
     * Scale for a row {@code halfWidth} wide (half) whose centre is {@code y} above or below the
     * middle, so it stays inside the circle of radius {@code r} minus {@code margin}:
     * 1 where it fits, down to {@link #MIN_SCALE} at the edge.
     */
    static float fit(float y, float halfWidth, float r, float margin) {
        if (halfWidth <= 0) return 1f;
        float room = halfChord(r, y) - margin;
        float s = room / halfWidth;
        if (s >= 1f) return 1f;
        return Math.max(MIN_SCALE, s);
    }

    /** Half the width of a circle of radius r at height y from its centre. */
    private static float halfChord(float r, float y) {
        float d = r * r - y * y;
        return d <= 0 ? 0f : (float) Math.sqrt(d);
    }
}
