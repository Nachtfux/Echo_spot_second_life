package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlin.math.roundToInt

/** Stream volumes behind the [SpeechPrefs] output modes. */
internal object SpeechOutput {
    /** Accessibility volume set when it is found at 0 (share of its maximum). */
    private const val A11Y_DEFAULT_SHARE = 0.7f

    private fun audio(ctx: Context) = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * In "a11y" mode the accessibility stream has its own volume, which starts as a copy of the
     * media volume; at 0 the answers would be silent, so it is raised once. Android only lets
     * an enabled accessibility service (ours) change it, and only while it is independent.
     */
    fun ensureAudible(ctx: Context, mode: String) {
        if (mode != SpeechPrefs.MODE_A11Y) return
        try {
            val am = audio(ctx)
            if (am.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY) > 0) return
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
            setA11yVolume(ctx, (max * A11Y_DEFAULT_SHARE).roundToInt().coerceAtLeast(1))
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Speech: accessibility volume check failed", e)
        }
    }

    /** Sets the accessibility stream volume index (ignored by Android unless allowed, see above). */
    fun setA11yVolume(ctx: Context, index: Int) {
        try {
            val am = audio(ctx)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
            am.setStreamVolume(AudioManager.STREAM_ACCESSIBILITY, index.coerceIn(0, max), 0)
            Log.i(Constants.TAG, "Speech: accessibility volume -> ${am.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY)}/$max")
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Speech: cannot set the accessibility volume", e)
        }
    }

    fun describe(ctx: Context): String = try {
        val am = audio(ctx)
        "a11yVol=${am.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY)}/${am.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)} " +
            "alarmVol=${am.getStreamVolume(AudioManager.STREAM_ALARM)}/${am.getStreamMaxVolume(AudioManager.STREAM_ALARM)} " +
            "mediaVol=${am.getStreamVolume(AudioManager.STREAM_MUSIC)}/${am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}"
    } catch (e: Exception) {
        "volumes unknown"
    }
}
