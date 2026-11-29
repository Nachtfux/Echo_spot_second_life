package ai.pocket.heyclaude

import android.content.Context
import android.content.Intent
import java.util.concurrent.ConcurrentHashMap

/**
 * Extension points between the areas of the app, so each area can plug in without editing
 * another area's files. Registered from Speech.init, Clock.init and the handler registrars,
 * which all run before the service registers its receivers.
 */
object Hooks {
    /**
     * Extra adb-only debug actions (action -> handler, main thread). [DebugReceiver.filter]
     * includes their names, so they are protected by android.permission.DUMP like the others.
     */
    val debugActions: MutableMap<String, (Context, Intent) -> Unit> = ConcurrentHashMap()

    /**
     * Quiets our own playback while a command is captured (true) and restores it afterwards
     * (false). Returns true if it handled the playback; then no media-key pause is sent.
     */
    @Volatile var duckForCapture: (Boolean) -> Boolean = { false }
}
