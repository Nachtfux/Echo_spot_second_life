package ai.pocket.heyclaude.ui

/**
 * Spot 1.1 design tokens of the voice app ("Spot 1.1 Oberfläche"). Sizes are px on the round
 * 480 x 480 canvas of the Echo Spot; [SpotUi] scales them to the real screen (1:1 on the Spot,
 * where wm density 120 makes 1 dp = 0.75 px, so 48 px = 64 dp). The colours live in
 * res/values/colors.xml (slate, surface, ivory, gray, clay, red, clay_dark); [SpotUi] reads them.
 */
object SpotTokens {
    const val CANVAS = 480f

    // ---- Type (px). Never smaller than 13 px. ----
    /** Display L, Noto Serif. */
    const val DISPLAY_L = 44f
    /** Display M, Noto Serif. */
    const val DISPLAY_M = 32f
    /** Value, Roboto Medium. */
    const val VALUE = 24f
    /** Text, Roboto Regular. */
    const val TEXT = 18f
    /** Label, Roboto Medium, UPPERCASE with [LABEL_TRACKING] letter spacing. */
    const val LABEL = 13f
    const val LABEL_TRACKING = 1.5f
    /** Serif status line and setup title of the voice screens (mockups U11-VoiceStart / U11-Einrichtung). */
    const val HEADLINE = 26f
    /** Row text on the start screen (U11-VoiceStart). */
    const val ROW = 16f
    /** Row text and body text on Erweitert / Einrichtung (U11-VoiceErweitert, U11-Einrichtung). */
    const val ROW_SMALL = 15f
    /** Secondary lines in lists and cards. */
    const val SECONDARY = 14f

    // ---- Opacity steps (only these). ----
    const val A100 = 1f
    const val A70 = 0.70f
    const val A40 = 0.40f
    const val A12 = 0.12f

    // ---- Round grid. ----
    /** Width of the content column: inside the circle between y = 53 and 427 (chord of r 240). */
    const val COLUMN = 300f
    /** Minimum touch target. */
    const val TOUCH = 48f
    const val ROW_HEIGHT = 48f
    const val ROW_RADIUS = 24f
    const val ROW_GAP = 8f
    const val ROW_PAD = 18f
    /** Big rows of the picker (option + hint line). */
    const val PICK_ROW_HEIGHT = 56f
    const val CARD_RADIUS = 26f
    /** Pill button: Surface with a 2 px Ivory 40 % outline. */
    const val PILL_STROKE = 2f
    const val PILL_HEIGHT = 48f
    const val PRIMARY_HEIGHT = 52f
    /** Fading edge of the scrolling column at the top and bottom of the circle. */
    const val EDGE_FADE = 48f
    /** Top / bottom padding of a screen so the first and last rows sit inside the circle. */
    const val SCREEN_TOP = 40f
    const val SCREEN_BOTTOM = 56f

    // ---- Icons: one line set, 24-unit grid, 2-unit stroke, round caps and joins. ----
    const val ICON_GRID = 24f
    const val ICON_STROKE = 2f

    // ---- Motion. ----
    const val FADE_IN_MS = 200L
    const val FADE_OUT_MS = 150L
    const val TOGGLE_MS = 150L
    /** Breathing ring: one breath (dim - bright - dim). */
    const val BREATH_MS = 1600L
    /** Lowest opacity of the breathing ring (mockup keyframes .55 - 1 - .55). */
    const val BREATH_MIN = 0.55f
    /** Redraw interval of the few animations that run continuously (about 30 fps). */
    const val FRAME_MS = 33L
}
