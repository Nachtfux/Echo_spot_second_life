package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.clock.MediaOp
import ai.pocket.heyclaude.clock.NowPlayingInfo
import ai.pocket.heyclaude.command.SearchKind
import android.media.session.PlaybackState
import java.net.URLEncoder

/** What [SpotifyPlayer] needs from Android (main thread); [AndroidSpotifyEnv] is the real one. */
internal interface SpotifyEnv {
    /** Monotonic milliseconds. */
    fun now(): Long
    fun schedule(delayMs: Long, r: Runnable)
    fun cancel(r: Runnable)
    /** Spotify's last now_playing report, if any. */
    fun lastSpotify(): NowPlayingInfo?
    /** The clock has reported now_playing at all (else only [musicActive] tells success). */
    fun eventsSeen(): Boolean
    fun addListener(l: (NowPlayingInfo) -> Unit)
    fun removeListener(l: (NowPlayingInfo) -> Unit)
    /** Some app other than our radio plays music. */
    fun musicActive(): Boolean
    /** Clock media controller for Spotify; false when there is none. */
    fun clockMedia(op: MediaOp, query: String? = null, focus: String? = null, uri: String? = null): Boolean
    fun mediaKeyPlay()
    fun killSpotify()
    fun startPlayFromSearch(query: String, kind: SearchKind): Boolean
    fun startView(uri: String): Boolean
    /** MusicBrainz lookup off the main thread; [cb] on the main thread. */
    fun lookupArtistId(name: String, cb: (String?) -> Unit)
    fun a11yAvailable(): Boolean
    /**
     * Starts the accessibility taps in Spotify; [cb] runs once (not after a cancel). Returns the
     * handle that stops these taps; a new tap replaces a running one.
     */
    fun a11yTap(query: String, timeoutMs: Long, cb: (Boolean) -> Unit): () -> Unit
    /** null = unknown (no accessibility service). */
    fun spotifyInFront(): Boolean?
    fun goHome()
    fun log(strategy: String, result: String, ms: Long)
}

/**
 * Starts a Spotify search with a chain of strategies ([Strategy], order from [MediaPrefs]) and
 * checks that it really plays: a now_playing report of Spotify in state PLAYING with metadata
 * that changed since the request (or by the requested artist), or, without clock reports,
 * music active for [ACTIVE_NO_EVENTS_MS]. Spotify that loaded the result but waits (PAUSED with
 * new metadata) gets one play nudge per attempt. After [BUDGET_MS] the chain fails.
 * The accessibility taps of an attempt stop when the next strategy starts and when the chain
 * ends (any outcome). S4 asks MusicBrainz only when it runs, and only for an artist
 * ([SearchKind.ARTIST], e.g. a name [ArtistMatcher] recognised), never for other play queries.
 * Everything runs on the main thread.
 */
internal class SpotifyPlayer(private val env: SpotifyEnv) {

    data class Request(val query: String, val kind: SearchKind, val strategies: List<Strategy>)

    enum class Outcome { PLAYING, FAILED, CANCELLED }

    companion object {
        const val BUDGET_MS = 22_000L
        /** A strategy only starts with at least this much budget left. */
        const val MIN_ATTEMPT_MS = 1_500L
        val WAIT_MS = mapOf(Strategy.S1 to 4_000L, Strategy.S2 to 9_000L, Strategy.S3 to 16_000L, Strategy.S4 to 10_000L)
        const val POLL_MS = 250L
        const val ACTIVE_NO_EVENTS_MS = 1_000L
        const val ACTIVE_WITH_EVENTS_MS = 3_000L
        const val KILL_SETTLE_MS = 400L
        const val S3_TAP_DELAY_MS = 1_500L
        const val BLIND_NUDGE_MS = 5_000L
        const val SPOTIFY = "com.spotify.music"

        /** MediaStore.EXTRA_MEDIA_FOCUS for a search kind. */
        fun focusFor(kind: SearchKind): String = when (kind) {
            SearchKind.ARTIST -> "vnd.android.cursor.item/artist"
            SearchKind.ALBUM -> "vnd.android.cursor.item/album"
            SearchKind.SONG -> "vnd.android.cursor.item/audio"
            SearchKind.PLAYLIST -> "vnd.android.cursor.item/playlist"
            SearchKind.ANY -> "vnd.android.cursor.item/*"
        }

        fun searchUri(query: String) = "spotify:search:" + URLEncoder.encode(query, "UTF-8")
        fun artistUri(id: String) = "spotify:artist:$id"
    }

    private var run: Run? = null

    val busy: Boolean get() = run != null

    /** Starts [req]; a chain still running ends as CANCELLED first. [done] runs once. */
    fun play(req: Request, done: (Outcome) -> Unit) {
        run?.finish(Outcome.CANCELLED)
        val r = Run(req, done)
        run = r
        r.start()
    }

    /** Stops a running chain silently (e.g. "Pause" while Spotify starts). */
    fun cancel() {
        run?.finish(Outcome.CANCELLED)
    }

    private inner class Run(private val req: Request, private val done: (Outcome) -> Unit) {
        private val startedAt = env.now()
        private val baseline: NowPlayingInfo? = env.lastSpotify()
        private val queue = req.strategies.toMutableList()
        /** Only a name meant as an artist goes to MusicBrainz (privacy, and its rate limit). */
        private val artistLookup = req.kind == SearchKind.ARTIST
        private var current: Strategy? = null
        private var attemptAt = startedAt
        private var nudged = false
        private var launchedUi = false
        private var finished = false
        private var activeSince = -1L
        /** Spotify's last report during this run. */
        private var lastInfo: NowPlayingInfo? = null
        private var artistAsked = false
        private var artistDone = false
        private var artistId: String? = null
        private var waitingForArtist = false
        private val pending = ArrayList<Runnable>()
        /** Stops the accessibility taps of the current attempt. */
        private var stopTaps: (() -> Unit)? = null

        private val listener: (NowPlayingInfo) -> Unit = { onInfo(it) }
        private val tick = object : Runnable {
            override fun run() {
                if (finished) return
                onTick()
                if (!finished) env.schedule(POLL_MS, this)
            }
        }
        private val attemptTimeout = Runnable {
            if (!finished) {
                log("timeout")
                next()
            }
        }

        fun start() {
            env.addListener(listener)
            env.schedule(POLL_MS, tick)
            next()
        }

        private fun later(ms: Long, block: () -> Unit) {
            val r = object : Runnable {
                override fun run() {
                    pending.remove(this)
                    if (!finished) block()
                }
            }
            pending += r
            env.schedule(ms, r)
        }

        private fun log(result: String) = env.log(current?.name ?: "chain", result, env.now() - attemptAt)

        private fun next() {
            if (finished) return
            env.cancel(attemptTimeout)
            pending.toList().forEach { env.cancel(it) }
            pending.clear()
            cancelTaps()
            waitingForArtist = false
            val left = startedAt + BUDGET_MS - env.now()
            if (queue.isEmpty() || left < MIN_ATTEMPT_MS) {
                finish(Outcome.FAILED)
                return
            }
            val s = queue.removeAt(0)
            current = s
            attemptAt = env.now()
            nudged = false
            env.schedule(minOf(WAIT_MS.getValue(s), left), attemptTimeout)
            when (s) {
                Strategy.S1 -> if (!env.clockMedia(MediaOp.PLAY_SEARCH, query = req.query, focus = focusFor(req.kind))) skip("unavailable")
                Strategy.S2 -> s2()
                Strategy.S3 -> s3()
                Strategy.S4 -> s4()
            }
        }

        /** The current strategy cannot run: log why and go on at once. */
        private fun skip(why: String) {
            log(why)
            next()
        }

        private fun s2() {
            val wasPlaying = env.lastSpotify()?.state == PlaybackState.STATE_PLAYING
            if (!wasPlaying) env.killSpotify()
            later(if (wasPlaying) 0 else KILL_SETTLE_MS) {
                if (!env.startPlayFromSearch(req.query, req.kind)) {
                    skip("start_failed")
                } else {
                    launchedUi = true
                    blindNudgeLater()
                }
            }
        }

        /** The MusicBrainz lookup starts here, when S4 runs, not with the chain. */
        private fun s4() {
            when {
                !artistLookup -> skip("not_artist")
                artistDone -> s4Go()
                else -> {
                    waitingForArtist = true
                    if (!artistAsked) {
                        artistAsked = true
                        env.lookupArtistId(req.query) { id ->
                            artistDone = true
                            artistId = id
                            if (waitingForArtist && !finished && current == Strategy.S4) {
                                waitingForArtist = false
                                s4Go()
                            }
                        }
                    }
                }
            }
        }

        private fun s4Go() {
            val id = artistId ?: return skip("no_artist")
            s4View(id)   // playFromUri on Spotify's session is ignored as well (measured)
        }

        /**
         * Spotify 9.x ignores ":play" and every remote play request from other apps (measured on the
         * Spot), but opens the artist page; starting its first track by accessibility works.
         */
        private fun s4View(id: String) {
            if (!env.a11yAvailable()) {
                if (!env.startView(artistUri(id) + ":play")) return skip("start_failed")
                launchedUi = true
                blindNudgeLater()
                return
            }
            if (!env.startView(artistUri(id))) return skip("start_failed")
            launchedUi = true
            tapLater("")
        }

        private fun s3() {
            if (!env.a11yAvailable()) return skip("disabled")
            if (!env.startView(searchUri(req.query))) return skip("start_failed")
            launchedUi = true
            tapLater(req.query)
        }

        /** Accessibility taps for the current attempt after [S3_TAP_DELAY_MS]; stopped by [cancelTaps]. */
        private fun tapLater(query: String) {
            val s = current
            later(S3_TAP_DELAY_MS) {
                val left = startedAt + BUDGET_MS - env.now()
                val stop = env.a11yTap(query, left) { ok ->
                    if (!finished && current == s) {
                        log(if (ok) "tapped" else "no_button")
                        if (!ok) next()
                    }
                }
                // cb may already have run (no service) and moved the chain on.
                if (!finished && current == s) stopTaps = stop else stop()
            }
        }

        private fun cancelTaps() {
            stopTaps?.invoke()
            stopTaps = null
        }

        /** Without clock reports a loaded-but-waiting Spotify cannot be seen: nudge once blindly. */
        private fun blindNudgeLater() {
            val s = current
            later(BLIND_NUDGE_MS) {
                if (current == s && !env.eventsSeen() && !env.musicActive()) nudge()
            }
        }

        private fun nudge() {
            if (nudged) return
            nudged = true
            log("nudge")
            if (!env.clockMedia(MediaOp.PLAY)) env.mediaKeyPlay()
        }

        private fun onInfo(info: NowPlayingInfo) {
            if (finished || info.pkg != SPOTIFY) return
            lastInfo = info
            if (isSuccess(info)) {
                succeed("playing")
            } else if (current != null && (info.state == PlaybackState.STATE_PAUSED || info.state == PlaybackState.STATE_STOPPED) &&
                changed(info)
            ) {
                nudge()
            }
        }

        private fun onTick() {
            if (!env.musicActive()) {
                activeSince = -1
                return
            }
            val now = env.now()
            if (activeSince < 0) activeSince = now
            val need = if (env.eventsSeen()) ACTIVE_WITH_EVENTS_MS else ACTIVE_NO_EVENTS_MS
            val old = lastInfo?.let { it.state == PlaybackState.STATE_PLAYING && !isSuccess(it) } == true
            if (now - activeSince >= need && !old) succeed("music_active")
        }

        private fun isSuccess(info: NowPlayingInfo) =
            info.state == PlaybackState.STATE_PLAYING && (changed(info) || artistMatches(info.artist))

        private fun changed(info: NowPlayingInfo): Boolean {
            val b = baseline ?: return true
            return key(info.title) != key(b.title) || key(info.artist) != key(b.artist)
        }

        private fun key(s: String?) = ArtistMatcher.normalize(s.orEmpty())

        private fun artistMatches(artist: String?): Boolean {
            val q = key(req.query)
            if (q.isEmpty() || artist.isNullOrBlank()) return false
            return ArtistStore.splitArtists(artist).any { a ->
                val k = key(a)
                k == q || (q.length >= 4 && (k.contains(q) || q.contains(k) && k.length >= 4)) ||
                    ArtistMatcher.jaroWinkler(k, q) >= 0.92
            }
        }

        private fun succeed(result: String) {
            log(result)
            env.log("chain", "playing", env.now() - startedAt)
            finish(Outcome.PLAYING)
        }

        fun finish(outcome: Outcome) {
            if (finished) return
            finished = true
            env.removeListener(listener)
            env.cancel(tick)
            env.cancel(attemptTimeout)
            pending.forEach { env.cancel(it) }
            pending.clear()
            cancelTaps()
            if (run === this) run = null
            if (outcome == Outcome.FAILED) env.log("chain", "failed", env.now() - startedAt)
            if (outcome != Outcome.CANCELLED && (env.spotifyInFront() ?: launchedUi)) env.goHome()
            done(outcome)
        }
    }
}
