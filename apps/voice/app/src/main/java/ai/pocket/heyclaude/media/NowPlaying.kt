package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockEvents
import ai.pocket.heyclaude.clock.NowPlayingInfo
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The clock's now_playing reports ([ClockEvents]), kept per app and handed to our listeners on
 * the main thread. Artists that play are learned for [ArtistMatcher] ([ArtistStore]).
 */
object NowPlaying {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val last = HashMap<String, NowPlayingInfo>()
    private val listeners = CopyOnWriteArrayList<(NowPlayingInfo) -> Unit>()
    @Volatile private var attached = false

    /** At least one report arrived since start. */
    @Volatile var seen = false
        private set

    private val fromClock: (NowPlayingInfo) -> Unit = { info ->
        if (Looper.myLooper() == Looper.getMainLooper()) deliver(info) else main.post { deliver(info) }
    }

    /** Our own package: our radio's reports teach no artists. */
    @Volatile private var own = ""

    fun attach(ownPackage: String) {
        if (attached) return
        attached = true
        own = ownPackage
        ClockEvents.addNowPlayingListener(fromClock)
    }

    private fun deliver(info: NowPlayingInfo) {
        seen = true
        synchronized(last) { last[info.pkg] = info }
        if (info.pkg != own && info.state == PlaybackState.STATE_PLAYING) ArtistStore.learn(info.artist)
        for (l in listeners) l(info)
    }

    /** Last report of [pkg]; falls back to the clock's state or [ClockEvents.lastNowPlaying]. */
    fun last(pkg: String): NowPlayingInfo? {
        synchronized(last) { last[pkg] }?.let { return it }
        val fromState = try {
            Clock.client.state()?.nowPlaying
        } catch (_: Exception) {
            null
        }
        return (fromState ?: ClockEvents.lastNowPlaying)?.takeIf { it.pkg == pkg }
    }

    /** The most recent report that passes [filter]. */
    fun latest(filter: (NowPlayingInfo) -> Boolean): NowPlayingInfo? =
        synchronized(last) { last.values.filter(filter).maxByOrNull { it.atMs } } ?: ClockEvents.lastNowPlaying?.takeIf(filter)

    fun addListener(l: (NowPlayingInfo) -> Unit) {
        listeners += l
    }

    fun removeListener(l: (NowPlayingInfo) -> Unit) {
        listeners -= l
    }
}
