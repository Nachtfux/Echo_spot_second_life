package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Evt
import android.content.Intent
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Events from the Spot Clock (`ai.pocket.heyclaude.CLOCK_EVENT`, extra "evt"), forwarded by the
 * peer receiver of WakeWordService:
 *  - now_playing: pkg, state (PlaybackState.STATE_*), title, artist, album, at -> listeners and
 *    [lastNowPlaying] (null again when pkg is empty: nothing plays any more)
 *  - ringing: kind = "timer" | "alarm", "" = stopped -> [ringing]
 *  - alarm_changed: timer, alarm or snooze changed -> the cached clock state is dropped
 * Listeners run on the caller's thread (the main thread for broadcasts). Titles are not logged.
 */
object ClockEvents {
    /** Longer than the clock's longest ring (10 min): a lost "stopped" event cannot stick. */
    private const val RINGING_TTL_MS = 11 * 60_000L

    private val listeners = CopyOnWriteArrayList<(NowPlayingInfo) -> Unit>()
    @Volatile private var nowPlaying: NowPlayingInfo? = null
    @Volatile private var ringingKind: String? = null
    @Volatile private var ringingSince = 0L

    @Suppress("DEPRECATION")   // Bundle.get(String): plain numbers and strings
    fun onBroadcast(i: Intent) {
        val evt = i.getStringExtra("evt") ?: return
        val extras = i.extras
        handle(evt, System.currentTimeMillis()) { extras?.get(it) }
    }

    /** One event; [get] reads its extras. */
    internal fun handle(evt: String, nowMs: Long, get: (String) -> Any?) {
        when (evt) {
            "now_playing" -> {
                val info = NowPlayingInfo(
                    pkg = get("pkg") as? String ?: "",
                    state = (get("state") as? Number)?.toInt() ?: 0,
                    title = get("title") as? String,
                    artist = get("artist") as? String,
                    album = get("album") as? String,
                    atMs = (get("at") as? Number)?.toLong() ?: nowMs,
                )
                nowPlaying = info.takeIf { it.pkg.isNotEmpty() }
                Evt.log("clock", "evt" to evt, "pkg" to info.pkg, "state" to info.state)
                for (l in listeners) {
                    try {
                        l(info)
                    } catch (e: Exception) {
                        Log.w(Constants.TAG, "now-playing listener failed", e)
                    }
                }
            }
            "ringing" -> {
                setRinging(get("kind") as? String, nowMs)
                invalidateClient()
                Evt.log("clock", "evt" to evt, "kind" to ringingKind)
            }
            "alarm_changed" -> {
                invalidateClient()
                Evt.log("clock", "evt" to evt)
            }
            else -> Log.i(Constants.TAG, "Unknown clock event '$evt'")
        }
    }

    fun addNowPlayingListener(l: (NowPlayingInfo) -> Unit) {
        listeners.addIfAbsent(l)
    }

    fun removeNowPlayingListener(l: (NowPlayingInfo) -> Unit) {
        listeners.remove(l)
    }

    val lastNowPlaying: NowPlayingInfo? get() = nowPlaying

    /** "timer" | "alarm" | null. */
    val ringing: String?
        get() {
            val k = ringingKind ?: return null
            return if (System.currentTimeMillis() - ringingSince < RINGING_TTL_MS) k else null
        }

    /** The clock's state answer is authoritative: it corrects a missed or stale event. */
    internal fun syncRinging(kind: String?) {
        if (kind != ringingKind) setRinging(kind, System.currentTimeMillis())
    }

    private fun setRinging(kind: String?, nowMs: Long) {
        ringingKind = kind?.takeIf { it.isNotEmpty() }
        ringingSince = nowMs
    }

    private fun invalidateClient() {
        (Clock.client as? ProviderClockClient)?.invalidate()
    }

    /** Tests: forget everything. */
    internal fun reset() {
        listeners.clear()
        nowPlaying = null
        ringingKind = null
        ringingSince = 0L
    }
}
