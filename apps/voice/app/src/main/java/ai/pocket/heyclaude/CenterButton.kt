package ai.pocket.heyclaude

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent

/**
 * The middle button on top of the Spot (the old "mic off" button) as a talk button:
 * - short press: start a conversation, or end the running one,
 * - hold for 1 s: screen off (what the button did before).
 *
 * The kernel reports that button as KEY_POWER. `./install.sh button` (phase_button in
 * scripts/voice.sh) installs a key layout (`/data/system/devices/keylayout/mtk-kpd.kl`) that maps
 * it to F12, which Android doesn't handle itself; [VoiceModeA11yService] filters key events and
 * hands it here. Without that file the button stays the power button and this code never sees it;
 * `./install.sh button-off` removes the file again.
 *
 * With the wake modes "alexa" / "hey_jarvis" / "off" ([Prefs.wakeMode]) this button starts the
 * assistant; the word then only runs voice commands.
 */
object CenterButton {
    const val KEYCODE = KeyEvent.KEYCODE_F12
    private const val LONG_PRESS_MS = 1_000L

    private val main = Handler(Looper.getMainLooper())
    private var downAt = -1L

    /** From [VoiceModeA11yService.onKeyEvent]; true = consumed. */
    fun onKey(svc: AccessibilityService, e: KeyEvent): Boolean {
        if (e.keyCode != KEYCODE) return false
        when (e.action) {
            KeyEvent.ACTION_DOWN -> if (e.repeatCount == 0) downAt = e.eventTime
            KeyEvent.ACTION_UP -> {
                val held = if (downAt >= 0) e.eventTime - downAt else 0L
                downAt = -1L
                if (held >= LONG_PRESS_MS) screenOff(svc) else main.post { toggle(svc) }
            }
        }
        return true
    }

    private fun toggle(svc: AccessibilityService) {
        if (WakeWordService.state == WakeWordService.State.PAUSED) {
            Log.i(Constants.TAG, "Center button -> end conversation")
            EchoGuard.endFromStopWord("button")
        } else {
            Log.i(Constants.TAG, "Center button -> start conversation")
            Earcons.listenOn(svc)
            WakeWordService.triggerNow(svc)
        }
    }

    private fun screenOff(svc: AccessibilityService) {
        Log.i(Constants.TAG, "Center button held -> screen off")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        }
    }
}
