package ai.pocket.heyclaude.clock

import android.content.Intent

/**
 * Events from the Spot Clock (`ai.pocket.heyclaude.CLOCK_EVENT`, extra "evt" = now_playing |
 * ringing | alarm_changed), forwarded by the peer receiver of WakeWordService.
 * Interim: stores nothing, so [lastNowPlaying] and [ringing] stay null.
 */
object ClockEvents {
    fun onBroadcast(i: Intent) {}

    fun addNowPlayingListener(l: (NowPlayingInfo) -> Unit) {}

    fun removeNowPlayingListener(l: (NowPlayingInfo) -> Unit) {}

    val lastNowPlaying: NowPlayingInfo? get() = null

    /** "timer" | "alarm" | null. */
    val ringing: String? get() = null
}
