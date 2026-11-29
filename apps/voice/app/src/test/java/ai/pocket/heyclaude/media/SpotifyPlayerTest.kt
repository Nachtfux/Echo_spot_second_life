package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.clock.MediaOp
import ai.pocket.heyclaude.clock.NowPlayingInfo
import ai.pocket.heyclaude.command.SearchKind
import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The strategy chain of [SpotifyPlayer] on a fake clock with fake now_playing reports. */
class SpotifyPlayerTest {

    private class FakeEnv : SpotifyEnv {
        var t = 0L
        private val timers = mutableListOf<Pair<Long, Runnable>>()
        val listeners = mutableListOf<(NowPlayingInfo) -> Unit>()
        var last: NowPlayingInfo? = null
        var seen = true
        var musicActive = false
        var clock = true
        var startOk = true
        var artistId: String? = "4gzpq5DPGxSnKTe4SA8HAU"
        var lookupMs = 0L
        var a11y = false
        var tapOk = false
        /** How long the accessibility taps run before they report. */
        var tapMs = 500L
        /** Accessibility taps still running (not reported, not stopped). */
        val runningTaps = mutableListOf<String>()
        private var tapCount = 0
        var inFront: Boolean? = null
        val calls = mutableListOf<String>()
        val logs = mutableListOf<String>()

        override fun now() = t
        override fun schedule(delayMs: Long, r: Runnable) {
            timers += (t + delayMs) to r
        }
        override fun cancel(r: Runnable) {
            timers.removeAll { it.second === r }
        }
        override fun lastSpotify() = last
        override fun eventsSeen() = seen
        override fun addListener(l: (NowPlayingInfo) -> Unit) {
            listeners += l
        }
        override fun removeListener(l: (NowPlayingInfo) -> Unit) {
            listeners -= l
        }
        override fun musicActive() = musicActive
        override fun clockMedia(op: MediaOp, query: String?, focus: String?, uri: String?): Boolean {
            calls += "clock:$op" + (query?.let { ":$it" } ?: "") + (uri?.let { ":$it" } ?: "")
            return clock
        }
        override fun mediaKeyPlay() {
            calls += "key:play"
        }
        override fun killSpotify() {
            calls += "kill"
        }
        override fun startPlayFromSearch(query: String, kind: SearchKind): Boolean {
            calls += "search:$query:$kind"
            return startOk
        }
        override fun startView(uri: String): Boolean {
            calls += "view:$uri"
            return startOk
        }
        override fun lookupArtistId(name: String, cb: (String?) -> Unit) {
            calls += "lookup:$name"
            schedule(lookupMs, Runnable { cb(artistId) })
        }
        override fun a11yAvailable() = a11y
        override fun a11yTap(query: String, timeoutMs: Long, cb: (Boolean) -> Unit): () -> Unit {
            calls += "tap:$query"
            val id = "${++tapCount}:$query"
            runningTaps += id
            val report = Runnable { if (runningTaps.remove(id)) cb(tapOk) }
            schedule(tapMs, report)
            return {
                if (runningTaps.remove(id)) {
                    cancel(report)
                    calls += "untap:$query"
                }
            }
        }
        override fun spotifyInFront() = inFront
        override fun goHome() {
            calls += "home"
        }
        override fun log(strategy: String, result: String, ms: Long) {
            logs += "$strategy:$result"
        }

        /** Runs due timers in time order up to now + [ms]. */
        fun advance(ms: Long) {
            val end = t + ms
            while (true) {
                val next = timers.filter { it.first <= end }.minByOrNull { it.first } ?: break
                timers.remove(next)
                t = next.first
                next.second.run()
            }
            t = end
        }

        fun emit(state: Int, title: String, artist: String) {
            val info = NowPlayingInfo(SpotifyPlayer.SPOTIFY, state, title, artist, null, t)
            last = info
            listeners.toList().forEach { it(info) }
        }
    }

    private val env = FakeEnv()
    private val player = SpotifyPlayer(env)
    private val outcomes = mutableListOf<SpotifyPlayer.Outcome>()

    private fun play(query: String = "Coldplay", kind: SearchKind = SearchKind.ARTIST, vararg s: Strategy) {
        // The chain mechanics are tested with every strategy, not only the default order.
        val list = if (s.isEmpty()) MediaPrefs.parseStrategies("S1,S2,S4,S3") else s.toList()
        player.play(SpotifyPlayer.Request(query, kind, list)) { outcomes += it }
    }

    private fun paused(title: String = "Old Song", artist: String = "Someone") =
        NowPlayingInfo(SpotifyPlayer.SPOTIFY, PlaybackState.STATE_PAUSED, title, artist, null, 0)

    @Test
    fun s1PlaysWhenTheClockControllerStartsNewMusic() {
        env.last = paused()
        play()
        assertEquals("clock:PLAY_SEARCH:Coldplay", env.calls.first { it.startsWith("clock") })
        env.advance(1_500)
        env.emit(PlaybackState.STATE_PLAYING, "Yellow", "Coldplay")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertTrue(env.logs.contains("S1:playing"))
        assertFalse("no cold start needed", env.calls.contains("kill"))
        assertFalse("Spotify never came to the front", env.calls.contains("home"))
        assertFalse(player.busy)
    }

    @Test
    fun withoutClockControllerS2ColdStartsAndNudgesLoadedResult() {
        env.clock = false
        env.last = paused()
        play()
        assertEquals("S1:unavailable", env.logs.first())
        assertEquals("kill", env.calls.last())
        env.advance(SpotifyPlayer.KILL_SETTLE_MS)
        assertEquals("search:Coldplay:ARTIST", env.calls.last())
        // Spotify restored its old queue first: no nudge for that.
        env.emit(PlaybackState.STATE_PAUSED, "Old Song", "Someone")
        assertFalse(env.calls.contains("key:play"))
        env.advance(2_000)
        env.emit(PlaybackState.STATE_PAUSED, "Viva la Vida", "Coldplay")
        assertTrue("loaded but waiting -> nudge", env.calls.contains("key:play"))
        env.emit(PlaybackState.STATE_PLAYING, "Viva la Vida", "Coldplay")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertTrue("Spotify was started in front -> home", env.calls.contains("home"))
    }

    @Test
    fun silentControllerTimesOutAndNextStrategyRuns() {
        play()
        env.advance(SpotifyPlayer.WAIT_MS.getValue(Strategy.S1) - 1)
        assertFalse(env.calls.contains("kill"))
        env.advance(1)
        assertEquals("S1:timeout", env.logs.first())
        assertTrue(env.calls.contains("kill"))
    }

    @Test
    fun oldQueueResumingIsNoSuccess() {
        env.last = paused("Old Song", "Someone")
        play()
        env.emit(PlaybackState.STATE_PLAYING, "Old Song", "Someone")
        assertTrue(outcomes.isEmpty())
        env.musicActive = true
        env.advance(SpotifyPlayer.ACTIVE_WITH_EVENTS_MS + 500)
        assertTrue("music of the old queue does not count", outcomes.isEmpty())
    }

    @Test
    fun sameTrackCountsWhenItIsTheRequestedArtist() {
        env.last = paused("Yellow", "Coldplay")
        play()
        env.emit(PlaybackState.STATE_PLAYING, "Yellow", "Coldplay")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
    }

    @Test
    fun withoutClockReportsActiveMusicForOneSecondIsSuccess() {
        env.seen = false
        play()
        env.musicActive = true
        env.advance(SpotifyPlayer.ACTIVE_NO_EVENTS_MS - 300)
        assertTrue(outcomes.isEmpty())
        env.advance(600)
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertTrue(env.logs.contains("S1:music_active"))
    }

    @Test
    fun withClockReportsActiveMusicNeedsLonger() {
        play()
        env.musicActive = true
        env.advance(SpotifyPlayer.ACTIVE_NO_EVENTS_MS + 500)
        assertTrue(outcomes.isEmpty())
        env.advance(SpotifyPlayer.ACTIVE_WITH_EVENTS_MS)
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
    }

    @Test
    fun blindNudgeOnlyWithoutClockReports() {
        env.seen = false
        play("Coldplay", SearchKind.ARTIST, Strategy.S2)
        env.advance(SpotifyPlayer.KILL_SETTLE_MS + SpotifyPlayer.BLIND_NUDGE_MS)
        assertTrue(env.calls.contains("key:play") || env.calls.contains("clock:PLAY"))
    }

    @Test
    fun chainFailsWithinTheBudget() {
        env.a11y = true
        play()
        env.advance(SpotifyPlayer.BUDGET_MS)
        assertEquals(listOf(SpotifyPlayer.Outcome.FAILED), outcomes)
        assertEquals("chain:failed", env.logs.last())
        assertTrue(env.logs.contains("S1:timeout"))
        assertTrue(env.logs.contains("S2:timeout"))
        assertTrue("launched Spotify -> back home", env.calls.contains("home"))
    }

    @Test
    fun orderComesFromTheRequest() {
        play("Coldplay", SearchKind.ARTIST, Strategy.S2, Strategy.S1)
        assertEquals("kill", env.calls.first { !it.startsWith("lookup") })
        assertFalse(env.calls.any { it.startsWith("clock:PLAY_SEARCH") })
    }

    @Test
    fun s2DoesNotKillPlayingSpotify() {
        env.last = NowPlayingInfo(SpotifyPlayer.SPOTIFY, PlaybackState.STATE_PLAYING, "A", "B", null, 0)
        play("Coldplay", SearchKind.ARTIST, Strategy.S2)
        env.advance(10)
        assertFalse(env.calls.contains("kill"))
        assertEquals("search:Coldplay:ARTIST", env.calls.last())
    }

    @Test
    fun s4UsesTheArtistIdFromTheLookup() {
        env.lookupMs = 1_200
        play("Coldplay", SearchKind.ARTIST, Strategy.S4)
        assertEquals("lookup:Coldplay", env.calls.single())
        env.advance(1_200)
        // Without the accessibility service only the ":play" link is left.
        assertEquals("view:spotify:artist:4gzpq5DPGxSnKTe4SA8HAU:play", env.calls.last())
        env.emit(PlaybackState.STATE_PLAYING, "Clocks", "Coldplay")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertTrue(env.logs.contains("S4:playing"))
    }

    @Test
    fun s4OpensTheArtistPageAndTapsTheFirstTrack() {
        env.a11y = true
        env.tapOk = true
        env.lookupMs = 300
        play("Coldplay", SearchKind.ARTIST, Strategy.S4)
        env.advance(300)
        assertEquals("view:spotify:artist:4gzpq5DPGxSnKTe4SA8HAU", env.calls.last())
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS)
        assertEquals("tap:", env.calls.last())
        env.advance(500)
        env.emit(PlaybackState.STATE_PLAYING, "Yellow", "Coldplay")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertTrue(env.logs.contains("S4:tapped"))
    }

    @Test
    fun s4SkipsWithoutArtist() {
        env.artistId = null
        play("Coldplay", SearchKind.ARTIST, Strategy.S4, Strategy.S2)
        env.advance(10)
        assertEquals("S4:no_artist", env.logs.first())
        assertTrue(env.calls.contains("kill"))
    }

    @Test
    fun s4IsNotForAlbums() {
        play("Thriller", SearchKind.ALBUM, Strategy.S4, Strategy.S1)
        assertFalse(env.calls.any { it.startsWith("lookup") })
        assertEquals("S4:not_artist", env.logs.first())
    }

    @Test
    fun musicBrainzNeverGetsAQueryThatIsNoArtist() {
        // ArtistMatcher found no artist: kind stays ANY and the words are no artist name.
        play("musik zum einschlafen", SearchKind.ANY, Strategy.S4, Strategy.S1)
        assertFalse(env.calls.any { it.startsWith("lookup") })
        assertEquals("S4:not_artist", env.logs.first())
    }

    @Test
    fun musicBrainzIsNotAskedWhenS3Plays() {
        env.a11y = true
        env.tapOk = true
        play("Queen", SearchKind.ARTIST, Strategy.S3, Strategy.S4)
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS + 500)
        env.emit(PlaybackState.STATE_PLAYING, "Bohemian Rhapsody", "Queen")
        env.advance(SpotifyPlayer.BUDGET_MS)
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertFalse("S4 never ran: no lookup", env.calls.any { it.startsWith("lookup") })
    }

    @Test
    fun musicBrainzIsAskedWhenS4Starts() {
        env.a11y = true
        play("Queen", SearchKind.ARTIST, Strategy.S3, Strategy.S4)
        assertFalse("not at the start of the chain", env.calls.any { it.startsWith("lookup") })
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS + 500)   // S3 finds no button -> S4
        assertEquals("S3:no_button", env.logs.first())
        assertTrue(env.calls.indexOf("lookup:Queen") > env.calls.indexOf("tap:Queen"))
        assertEquals("view:spotify:artist:4gzpq5DPGxSnKTe4SA8HAU", env.calls.last())
    }

    // ------------------------------------------------- accessibility taps --

    @Test
    fun pauseStopsTheTapsOfTheRunningChain() {
        env.a11y = true
        env.tapMs = 20_000                       // still looking for the result
        play("Queen", SearchKind.ARTIST, Strategy.S3)
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS)
        assertEquals(1, env.runningTaps.size)
        player.cancel()                          // "Alexa, stopp"
        assertEquals(listOf(SpotifyPlayer.Outcome.CANCELLED), outcomes)
        assertTrue("no tap after the cancel", env.runningTaps.isEmpty())
        assertTrue(env.calls.contains("untap:Queen"))
        env.advance(SpotifyPlayer.BUDGET_MS)
        assertFalse(env.logs.any { it.endsWith(":tapped") || it.endsWith(":no_button") })
    }

    @Test
    fun theNextStrategyStopsTheTapsOfTheLastOne() {
        env.a11y = true
        env.tapMs = 30_000
        play("Queen", SearchKind.ARTIST, Strategy.S3, Strategy.S4)
        env.advance(SpotifyPlayer.WAIT_MS.getValue(Strategy.S3))   // S3 times out
        assertTrue(env.logs.contains("S3:timeout"))
        assertTrue("S3's taps end before S4 starts", env.calls.indexOf("untap:Queen") < env.calls.indexOf("lookup:Queen"))
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS)
        assertEquals("only S4 taps now", listOf("2:"), env.runningTaps)
        env.advance(SpotifyPlayer.BUDGET_MS)
        assertEquals(listOf(SpotifyPlayer.Outcome.FAILED), outcomes)
        assertTrue("the failed chain leaves no taps behind", env.runningTaps.isEmpty())
    }

    @Test
    fun aNewRequestStopsTheOldTaps() {
        env.a11y = true
        env.tapMs = 20_000
        play("Queen", SearchKind.ARTIST, Strategy.S3)
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS)
        play("Coldplay", SearchKind.ARTIST, Strategy.S3)
        assertTrue(env.calls.contains("untap:Queen"))
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS)
        assertEquals(listOf("2:Coldplay"), env.runningTaps)
    }

    @Test
    fun successStopsTheTaps() {
        env.a11y = true
        env.tapMs = 20_000
        play("Queen", SearchKind.ARTIST, Strategy.S3)
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS)
        env.emit(PlaybackState.STATE_PLAYING, "Radio Ga Ga", "Queen")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
        assertTrue(env.runningTaps.isEmpty())
    }

    @Test
    fun s3NeedsPermissionAndTaps() {
        play("Coldplay", SearchKind.ANY, Strategy.S3)
        assertEquals("S3:disabled", env.logs.first())
        assertEquals(listOf(SpotifyPlayer.Outcome.FAILED), outcomes)

        outcomes.clear()
        env.logs.clear()
        env.a11y = true
        env.tapOk = true
        play("Kings of Leon", SearchKind.ANY, Strategy.S3)
        assertEquals("view:spotify:search:Kings+of+Leon", env.calls.last())
        env.advance(SpotifyPlayer.S3_TAP_DELAY_MS + 500)
        assertEquals("tap:Kings of Leon", env.calls.last())
        assertTrue(env.logs.contains("S3:tapped"))
        env.emit(PlaybackState.STATE_PLAYING, "Sex on Fire", "Kings of Leon")
        assertEquals(listOf(SpotifyPlayer.Outcome.PLAYING), outcomes)
    }

    @Test
    fun aNewRequestCancelsTheRunningOne() {
        play("Coldplay")
        play("Queen")
        assertEquals(listOf(SpotifyPlayer.Outcome.CANCELLED), outcomes)
        assertEquals(1, env.listeners.size)
        player.cancel()
        assertEquals(listOf(SpotifyPlayer.Outcome.CANCELLED, SpotifyPlayer.Outcome.CANCELLED), outcomes)
        assertTrue(env.listeners.isEmpty())
        env.advance(SpotifyPlayer.BUDGET_MS)
        assertEquals(2, outcomes.size)
    }

    @Test
    fun otherAppsReportsAreIgnored() {
        play()
        env.listeners.toList().forEach { it(NowPlayingInfo("other.app", PlaybackState.STATE_PLAYING, "X", "Y", null, 0)) }
        assertTrue(outcomes.isEmpty())
    }

    @Test
    fun focusAndUris() {
        assertEquals("vnd.android.cursor.item/artist", SpotifyPlayer.focusFor(SearchKind.ARTIST))
        assertEquals("vnd.android.cursor.item/*", SpotifyPlayer.focusFor(SearchKind.ANY))
        assertEquals("vnd.android.cursor.item/playlist", SpotifyPlayer.focusFor(SearchKind.PLAYLIST))
        assertEquals("spotify:search:die+%C3%A4rzte", SpotifyPlayer.searchUri("die ärzte"))
    }
}
