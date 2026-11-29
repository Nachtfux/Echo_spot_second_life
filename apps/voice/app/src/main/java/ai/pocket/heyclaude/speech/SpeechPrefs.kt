package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Prefs
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager

/**
 * Settings of the spoken answers (prefs "speech_on", "speech_mode", "speech_gain").
 * Output modes, so answers stay audible when the media volume is 0:
 * - "a11y" (default): accessibility stream; its own volume once the accessibility service
 *   declares flagEnableAccessibilityVolume (res/xml/accessibility_service_config.xml)
 * - "alarm": alarm stream, scaled by the media volume (at least [ALARM_MIN_GAIN])
 * - "assistant": assistant usage, follows the media volume
 */
object SpeechPrefs {
    const val MODE_A11Y = "a11y"
    const val MODE_ALARM = "alarm"
    const val MODE_ASSISTANT = "assistant"
    val MODES = listOf(MODE_A11Y, MODE_ALARM, MODE_ASSISTANT)

    const val DEFAULT_GAIN = 1.0f
    const val MAX_GAIN = 2.0f
    const val ALARM_MIN_GAIN = 0.3f

    private const val KEY_ON = "speech_on"
    private const val KEY_MODE = "speech_mode"
    private const val KEY_GAIN = "speech_gain"

    /** Spoken answers on; off = earcons only. */
    fun on(ctx: Context): Boolean = Prefs.sp(ctx).getBoolean(KEY_ON, true)

    fun setOn(ctx: Context, on: Boolean) {
        Prefs.sp(ctx).edit().putBoolean(KEY_ON, on).apply()
    }

    fun mode(ctx: Context): String = Prefs.sp(ctx).getString(KEY_MODE, null)?.takeIf { it in MODES } ?: MODE_A11Y

    fun setMode(ctx: Context, mode: String) {
        require(mode in MODES) { "unknown speech mode '$mode'" }
        Prefs.sp(ctx).edit().putString(KEY_MODE, mode).apply()
    }

    /** Sample gain of speech and earcons, 0 .. [MAX_GAIN]. */
    fun gain(ctx: Context): Float = Prefs.sp(ctx).getFloat(KEY_GAIN, DEFAULT_GAIN).coerceIn(0f, MAX_GAIN)

    fun setGain(ctx: Context, gain: Float) {
        Prefs.sp(ctx).edit().putFloat(KEY_GAIN, gain.coerceIn(0f, MAX_GAIN)).apply()
    }

    fun usage(mode: String): Int = when (mode) {
        MODE_ALARM -> AudioAttributes.USAGE_ALARM
        MODE_ASSISTANT -> AudioAttributes.USAGE_ASSISTANT
        else -> AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY
    }

    fun attributes(mode: String, speech: Boolean): AudioAttributes = AudioAttributes.Builder()
        .setUsage(usage(mode))
        .setContentType(if (speech) AudioAttributes.CONTENT_TYPE_SPEECH else AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * Sample gain for [mode]: [prefGain], and in "alarm" mode also the media volume share
     * ([mediaIndex] / [mediaMax], at least [ALARM_MIN_GAIN]) so the alarm stream follows it.
     */
    fun effectiveGain(mode: String, prefGain: Float, mediaIndex: Int, mediaMax: Int): Float {
        if (mode != MODE_ALARM) return prefGain
        val share = if (mediaMax > 0) mediaIndex.toFloat() / mediaMax else 1f
        return prefGain * share.coerceIn(ALARM_MIN_GAIN, 1f)
    }

    fun effectiveGain(ctx: Context): Float {
        val mode = mode(ctx)
        if (mode != MODE_ALARM) return gain(ctx)
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return effectiveGain(mode, gain(ctx), am.getStreamVolume(AudioManager.STREAM_MUSIC), am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
    }

    fun describe(ctx: Context): String = "on=${on(ctx)} mode=${mode(ctx)} gain=${gain(ctx)}"
}
