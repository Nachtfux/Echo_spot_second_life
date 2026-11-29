package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.clock.Clock
import android.content.Context
import android.media.AudioManager
import kotlin.math.abs

/**
 * Music volume (STREAM_MUSIC) on the 0..10 scale of the voice commands. "Stumm" remembers the
 * level ([MediaPrefs.premuteIndex]) for "Ton an". The system volume panel only shows when the
 * clock cannot show its own overlay.
 */
object Volume {
    private const val STREAM = AudioManager.STREAM_MUSIC
    /** Level after "Ton an" when nothing was remembered. */
    const val DEFAULT_UNMUTE_LEVEL = 4

    /** 0..10 -> stream index (rounded, at least 1 for level 1). */
    fun levelToIndex(level: Int, max: Int): Int {
        if (max <= 0) return 0
        val l = level.coerceIn(0, 10)
        return ((l * max + 5) / 10).coerceIn(if (l > 0) 1 else 0, max)
    }

    /** Stream index -> 0..10 (rounded; anything above 0 is at least 1). */
    fun indexToLevel(index: Int, max: Int): Int {
        if (max <= 0 || index <= 0) return 0
        return ((index * 10 + max / 2) / max).coerceIn(1, 10)
    }

    fun level(ctx: Context): Int {
        val am = MediaKeys.audio(ctx)
        return indexToLevel(am.getStreamVolume(STREAM), am.getStreamMaxVolume(STREAM))
    }

    /** Relative key steps; returns the new level. */
    fun adjust(ctx: Context, steps: Int): Int {
        val am = MediaKeys.audio(ctx)
        val dir = if (steps > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(abs(steps)) { am.adjustStreamVolume(STREAM, dir, flags()) }
        MediaPrefs.setPremuteIndex(ctx, -1)
        return level(ctx)
    }

    /** Absolute 0..10; returns the level set. */
    fun set(ctx: Context, level: Int): Int {
        val am = MediaKeys.audio(ctx)
        am.setStreamVolume(STREAM, levelToIndex(level, am.getStreamMaxVolume(STREAM)), flags())
        MediaPrefs.setPremuteIndex(ctx, -1)
        return level(ctx)
    }

    fun mute(ctx: Context) {
        val am = MediaKeys.audio(ctx)
        val now = am.getStreamVolume(STREAM)
        if (now > 0) MediaPrefs.setPremuteIndex(ctx, now)
        am.setStreamVolume(STREAM, 0, flags())
    }

    /** Back to the level before [mute] (or [DEFAULT_UNMUTE_LEVEL]); returns the level. */
    fun unmute(ctx: Context): Int {
        val am = MediaKeys.audio(ctx)
        val max = am.getStreamMaxVolume(STREAM)
        val remembered = MediaPrefs.premuteIndex(ctx)
        MediaPrefs.setPremuteIndex(ctx, -1)
        if (am.getStreamVolume(STREAM) == 0) {
            am.setStreamVolume(STREAM, if (remembered in 1..max) remembered else levelToIndex(DEFAULT_UNMUTE_LEVEL, max), flags())
        }
        return level(ctx)
    }

    private fun flags(): Int {
        val clockOverlay = try {
            Clock.client.state() != null
        } catch (_: Exception) {
            false
        }
        return if (clockOverlay) 0 else AudioManager.FLAG_SHOW_UI
    }
}
