package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.command.RadioService
import android.app.AlarmManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

/**
 * "Musik in 30 Minuten aus": after the time the music fades out over [FADE_MS], stops (our
 * radio) or pauses (Spotify), and the volume goes back to where it was for the next time.
 * Uses an AlarmManager listener, so it also fires while the CPU sleeps; it lives as long as
 * the app process (the voice service keeps it running).
 */
object SleepTimer {
    private const val TAG_ALARM = "spot:sleep"
    const val FADE_MS = 6_000L
    private const val FADE_STEPS = 12
    private const val RESTORE_AFTER_MS = 1_500L

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var listener: AlarmManager.OnAlarmListener? = null

    /** elapsedRealtime when the music stops, 0 = no sleep timer. */
    @Volatile var endsAt = 0L
        private set

    val active: Boolean get() = endsAt > 0

    /** Main thread. */
    fun set(ctx: Context, seconds: Long) {
        val app = ctx.applicationContext
        cancel(app)
        val at = SystemClock.elapsedRealtime() + seconds * 1000
        val l = AlarmManager.OnAlarmListener { fire(app) }
        listener = l
        endsAt = at
        // The Spot is always plugged in, so there is no Doze to work around.
        app.getSystemService(AlarmManager::class.java).setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, TAG_ALARM, l, main)
        Log.i(Constants.TAG, "Sleep timer: music stops in $seconds s")
    }

    /** Main thread; false when none was set. */
    fun cancel(ctx: Context): Boolean {
        val l = listener ?: return false
        ctx.applicationContext.getSystemService(AlarmManager::class.java).cancel(l)
        listener = null
        endsAt = 0
        Log.i(Constants.TAG, "Sleep timer cancelled")
        return true
    }

    private fun fire(app: Context) {
        listener = null
        endsAt = 0
        val am = MediaKeys.audio(app)
        val start = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        Log.i(Constants.TAG, "Sleep timer: fading out")
        val levels = fadeLevels(start, FADE_STEPS)
        levels.forEachIndexed { i, v ->
            main.postDelayed({ am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }, (i + 1) * FADE_MS / FADE_STEPS)
        }
        main.postDelayed({
            RadioService.stop(app)
            MediaKeys.send(am, KeyEvent.KEYCODE_MEDIA_PAUSE)
            main.postDelayed({ am.setStreamVolume(AudioManager.STREAM_MUSIC, start, 0) }, RESTORE_AFTER_MS)
            Log.i(Constants.TAG, "Sleep timer: music stopped")
        }, FADE_MS + 200)
    }

    /** Volume indexes of a fade from [start] down to 0 in [steps] steps. */
    internal fun fadeLevels(start: Int, steps: Int): List<Int> =
        if (start <= 0 || steps <= 0) emptyList() else (1..steps).map { k -> start * (steps - k) / steps }
}
