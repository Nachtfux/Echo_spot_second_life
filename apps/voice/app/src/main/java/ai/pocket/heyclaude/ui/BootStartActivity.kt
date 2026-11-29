package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.WakeWordService
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager

/**
 * Starts the listener after boot / an app update without showing anything (BootReceiver).
 *
 * Android 11 gives a microphone foreground service started from the background only silence, so
 * the service must be started while the app is in the foreground. This activity is that
 * foreground: fully transparent (Theme.HeyClaude.Invisible), not touchable, in its own task (so
 * the settings screen is never brought along), without animation and not in the recents. It
 * starts the service, waits until the service is in the foreground itself, then closes.
 */
class BootStartActivity : Activity() {
    companion object {
        /** Time the activity stays (invisibly) in front so the service gets microphone access. */
        private const val HOLD_MS = 1_000L
    }

    private val main = Handler(Looper.getMainLooper())
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Touches go to whatever is visible below (the clock).
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
    }

    override fun onResume() {
        super.onResume()
        if (started) return
        started = true
        if (!Checks.hasMic(this)) {
            Log.w(Constants.TAG, "Boot: no microphone permission, listener not started")
            close()
            return
        }
        Prefs.setServiceEnabled(this, true)
        WakeWordService.start(this)
        main.postDelayed({ close() }, HOLD_MS)
    }

    private fun close() {
        if (isFinishing) return
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
