package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Evt
import ai.pocket.heyclaude.Hooks
import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockMath
import ai.pocket.heyclaude.clock.OverlayKind
import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.ActionTimeout
import ai.pocket.heyclaude.command.CommandContext
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.RadioBrowser
import ai.pocket.heyclaude.command.RadioService
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.command.SearchKind
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.speech.Earcon
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import android.content.Context
import android.content.Intent
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Music, radio, volume and sleep-timer actions. "Spiel X" goes to the radio for station-like
 * names ([PlayRouter]) and to Spotify ([SpotifyPlayer]) for everything else, after correcting
 * misheard artist names ([ArtistMatcher]). When our radio plays, Next / Previous switch the
 * station. Resume policy: NEW_PLAYBACK when we start playback, RESUME for volume, next,
 * previous, sleep timer and "what is playing", KEEP_PAUSED for pause, stop and failures.
 *
 * adb: `am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --es spotify_strategies "S2,S1"
 * --ez spotify_a11y false --es artist_favourites "A;B" --es play "<query>" --es kind artist --es match "<text>"`
 */
object MediaActions {
    const val ACTION_SET_MEDIA = "ai.pocket.heyclaude.SET_MEDIA"
    private const val OWN_PACKAGE = "ai.pocket.heyclaude"
    private const val SPOTIFY_OVERLAY_MS = 8_000

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker = Executors.newCachedThreadPool { r -> Thread(r, "media-action").apply { isDaemon = true } }
    private var spotify: SpotifyPlayer? = null

    private val ACK_KEEP = CommandResult(earcon = Earcon.ACK, resume = ResumePolicy.KEEP_PAUSED)
    private val ACK_RESUME = CommandResult(earcon = Earcon.ACK, resume = ResumePolicy.RESUME)
    private val ACK_PLAYING = CommandResult(earcon = Earcon.ACK, resume = ResumePolicy.NEW_PLAYBACK)

    /** "Spiel X" may look for a station first, then run the whole Spotify chain: both, plus a margin. */
    internal const val PLAY_TIMEOUT_MS = RadioBrowser.BUDGET_MS + SpotifyPlayer.BUDGET_MS + 3_000L

    /**
     * A play command without an answer in time: the Spotify chain stops, and the music the
     * capture paused stays paused (new playback may still be on its way).
     */
    private val MEDIA_TIMEOUT_ANSWER = CommandResult(say = Utterance.Error(ErrorKind.GENERIC), resume = ResumePolicy.KEEP_PAUSED, ok = false)
    private val PLAY_TIMEOUT = ActionTimeout(PLAY_TIMEOUT_MS, MEDIA_TIMEOUT_ANSWER) { spotify?.cancel() }
    private val RADIO_TIMEOUT = ActionTimeout(CommandExecutor.TIMEOUT_MS, MEDIA_TIMEOUT_ANSWER)

    /** Optional, at service start: loads the artist names before the first "spiel X". */
    fun preload(ctx: Context) = ArtistStore.preload(ctx)

    fun registerAll(ex: CommandExecutor) {
        NowPlaying.attach(OWN_PACKAGE)
        Hooks.duckForCapture = { on -> RadioService.duck(on) }
        Hooks.debugActions[ACTION_SET_MEDIA] = { ctx, i -> setMedia(ctx, i) }

        ex.register(Action.PlaySearch::class, PLAY_TIMEOUT) { ctx, a, cc, done ->
            playSearch(ctx.applicationContext, a as Action.PlaySearch, cc, done)
        }
        ex.register(Action.Radio::class, RADIO_TIMEOUT) { ctx, a, _, done -> radio(ctx.applicationContext, (a as Action.Radio).station, done) }
        ex.register(Action.RadioResume::class) { ctx, _, _, done -> done(radioResume(ctx.applicationContext)) }
        ex.register(Action.RadioNext::class) { ctx, _, _, done -> done(switchStation(ctx.applicationContext, 1)) }
        ex.register(Action.RadioStop::class) { ctx, _, _, done ->
            spotify?.cancel()
            RadioService.stop(ctx)
            done(ACK_KEEP)
        }
        ex.register(Action.Play::class) { ctx, _, _, done -> done(play(ctx.applicationContext)) }
        ex.register(Action.Pause::class) { ctx, _, _, done ->
            spotify?.cancel()
            if (RadioService.isPlaying) RadioService.pause(ctx) else MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
            done(ACK_KEEP)
        }
        ex.register(Action.Next::class) { ctx, _, _, done -> done(skip(ctx.applicationContext, 1)) }
        ex.register(Action.Previous::class) { ctx, _, _, done -> done(skip(ctx.applicationContext, -1)) }
        ex.register(Action.WhatsPlaying::class) { _, _, _, done -> done(whatsPlaying()) }

        ex.register(Action.Volume::class) { ctx, a, _, done -> done(volumeResult(Volume.adjust(ctx, (a as Action.Volume).steps))) }
        ex.register(Action.VolumeSet::class) { ctx, a, _, done -> done(volumeResult(Volume.set(ctx, (a as Action.VolumeSet).level))) }
        ex.register(Action.Mute::class) { ctx, _, _, done ->
            Volume.mute(ctx)
            done(CommandResult(resume = ResumePolicy.RESUME, overlay = ClockMath.muteOverlay(lang()), overlayKind = OverlayKind.VOLUME))
        }
        ex.register(Action.Unmute::class) { ctx, _, _, done -> done(volumeResult(Volume.unmute(ctx))) }

        ex.register(Action.SleepTimer::class) { ctx, a, _, done ->
            val s = (a as Action.SleepTimer).seconds
            SleepTimer.set(ctx, s)
            done(CommandResult(say = Utterance.SleepSet(s), resume = ResumePolicy.RESUME, overlay = ClockMath.sleepOverlay(s, lang())))
        }
        ex.register(Action.SleepTimerCancel::class) { ctx, _, _, done ->
            SleepTimer.cancel(ctx)
            done(CommandResult(say = Utterance.SleepCancelled, resume = ResumePolicy.RESUME, overlay = ClockMath.sleepOffOverlay(lang())))
        }
    }

    // ------------------------------------------------------------------ play X

    private fun playSearch(app: Context, a: Action.PlaySearch, cc: CommandContext, done: (CommandResult) -> Unit) {
        val parser = VoiceCommands.parser
        val stationQuery = parser.stationQuery(a.query)
        worker.execute {
            val t0 = System.nanoTime()
            val artist = if (a.kind == SearchKind.ANY || a.kind == SearchKind.ARTIST) {
                ArtistMatcher.match(listOf(a.query) + alternativeQueries(cc, a.query), ArtistStore.entries(app))
            } else {
                null
            }
            val known = StationStore.find(app, stationQuery)
            val route = PlayRouter.route(a.query, stationQuery, a.kind, known != null, artist?.score ?: 0.0)
            if (artist != null && ArtistMatcher.normalize(artist.name) != ArtistMatcher.normalize(a.query)) {
                Log.i(Constants.TAG, "Artist: '${artist.heard}' -> '${artist.name}' (%.2f)".format(Locale.ROOT, artist.score))
            }
            Log.i(Constants.TAG, "Play '${a.query}' -> $route (${(System.nanoTime() - t0) / 1_000_000} ms)")
            main.post {
                val query = artist?.name ?: a.query
                val kind = if (artist != null && a.kind == SearchKind.ANY) SearchKind.ARTIST else a.kind
                when (route) {
                    PlayRouter.Route.RADIO_RESUME -> done(radioResume(app))
                    PlayRouter.Route.RADIO ->
                        if (known != null) done(playRadio(app, known, fromStore = true))
                        else radioLookup(app, stationQuery, strict = false, orElse = null, done = done)
                    PlayRouter.Route.RADIO_OR_SPOTIFY ->
                        radioLookup(app, stationQuery, strict = true, orElse = { playSpotify(app, query, kind, done) }, done = done)
                    PlayRouter.Route.SPOTIFY -> playSpotify(app, query, kind, done)
                }
            }
        }
    }

    /** Play queries in the recognizer's alternatives (other readings of the same speech). */
    private fun alternativeQueries(cc: CommandContext, primary: String): List<String> =
        cc.alternatives.asSequence()
            .mapNotNull { (VoiceCommands.parser.parse(it) as? Action.PlaySearch)?.query }
            .filter { it != primary }
            .distinct().take(3).toList()

    private fun playSpotify(app: Context, query: String, kind: SearchKind, done: (CommandResult) -> Unit) {
        if (!spotifyInstalled(app)) {
            Log.w(Constants.TAG, "Spotify is not installed")
            done(CommandResult(say = Utterance.Error(ErrorKind.SPOTIFY_FAILED), resume = ResumePolicy.KEEP_PAUSED, ok = false))
            return
        }
        RadioService.stop(app)
        Clock.client.overlay(ClockMath.spotifyOverlay(query), OverlayKind.MUSIC, SPOTIFY_OVERLAY_MS)
        val player = spotify ?: SpotifyPlayer(AndroidSpotifyEnv(app)).also { spotify = it }
        player.play(SpotifyPlayer.Request(query, kind, MediaPrefs.strategies(app))) { outcome ->
            when (outcome) {
                SpotifyPlayer.Outcome.PLAYING -> done(CommandResult(resume = ResumePolicy.NEW_PLAYBACK))
                SpotifyPlayer.Outcome.FAILED -> done(
                    CommandResult(
                        say = Utterance.Error(ErrorKind.SPOTIFY_FAILED), resume = ResumePolicy.KEEP_PAUSED,
                        overlay = ClockMath.spotifyFailedOverlay(query, lang()), overlayKind = OverlayKind.ERROR, ok = false,
                    ),
                )
                SpotifyPlayer.Outcome.CANCELLED -> done(CommandResult(resume = ResumePolicy.KEEP_PAUSED, ok = false))
            }
        }
    }

    private fun spotifyInstalled(app: Context): Boolean = try {
        app.packageManager.getPackageInfo(SpotifyPlayer.SPOTIFY, 0)
        true
    } catch (_: Exception) {
        false
    }

    // ------------------------------------------------------------------ radio

    private fun radio(app: Context, spoken: String, done: (CommandResult) -> Unit) {
        val q = VoiceCommands.parser.stationQuery(spoken)
        val known = StationStore.find(app, q)
        if (known != null) done(playRadio(app, known, fromStore = true))
        else radioLookup(app, q, strict = false, orElse = null, done = done)
    }

    /** radio-browser.info off the main thread; [orElse] (if any) runs when no station was found. */
    private fun radioLookup(app: Context, query: String, strict: Boolean, orElse: (() -> Unit)?, done: (CommandResult) -> Unit) {
        worker.execute {
            val r = RadioBrowser.find(query, strict, radioCountry())
            main.post {
                when {
                    r is RadioBrowser.Lookup.Found -> done(playRadio(app, r.station))
                    orElse != null -> orElse()
                    else -> {
                        Log.i(Constants.TAG, "No station for '$query' ($r)")
                        val kind = if (r is RadioBrowser.Lookup.Offline) ErrorKind.NO_INTERNET else ErrorKind.STATION_NOT_FOUND
                        done(CommandResult(say = Utterance.Error(kind), resume = ResumePolicy.KEEP_PAUSED, ok = false))
                    }
                }
            }
        }
    }

    /**
     * Country of the command language, whose stations are sorted first in the one worldwide
     * radio-browser.info search (40 hits): Germany for German commands, else the locale's.
     */
    private fun radioCountry(): String? =
        if (VoiceCommands.parser.lang == "de") "DE" else Locale.getDefault().country.takeIf { it.length == 2 }

    /** [fromStore]: a stored station; its stream address is checked again in the background. */
    private fun playRadio(app: Context, station: RadioBrowser.Station, counted: Boolean = true, fromStore: Boolean = false): CommandResult {
        spotify?.cancel()
        Log.i(Constants.TAG, "Radio: ${station.name} ${station.url}")
        Evt.log("radio", "event" to "start", "station" to station.name, "stored" to fromStore)
        RadioService.play(app, station, counted)
        if (fromStore) refreshStation(app, station)
        return ACK_PLAYING.copy(overlay = ClockMath.radioOverlay(station.name), overlayKind = OverlayKind.MUSIC)
    }

    /** Stream addresses change now and then: update a stored station if the directory has a new one. */
    private fun refreshStation(app: Context, station: RadioBrowser.Station) {
        worker.execute {
            val r = RadioBrowser.find(station.name, strict = true, preferredCountry = station.country ?: radioCountry())
            if (r is RadioBrowser.Lookup.Found && r.station.url != station.url) {
                main.post {
                    StationStore.replaceUrl(app, station, r.station)
                    // Still trying the old address: switch to the new one.
                    if (RadioService.current?.url == station.url && RadioService.state != PlaybackState.STATE_PLAYING) {
                        RadioService.play(app, station.copy(url = r.station.url), counted = false)
                    }
                }
            }
        }
    }

    private fun radioResume(app: Context): CommandResult {
        if (RadioService.isPlaying) return ACK_PLAYING
        if (RadioService.current != null && RadioService.resume(app)) return ACK_PLAYING
        val last = StationStore.last(app)
            ?: return CommandResult(say = Utterance.Error(ErrorKind.STATION_NOT_FOUND), resume = ResumePolicy.KEEP_PAUSED, ok = false)
        return playRadio(app, last, counted = false, fromStore = true)
    }

    /** Next (dir > 0) or previous stored station, also when the radio is off. */
    private fun switchStation(app: Context, dir: Int): CommandResult {
        val from = RadioService.current?.url ?: StationStore.last(app)?.url
        val next = StationStore.cycle(app, from, dir)
        if (next == null || (next.url == RadioService.current?.url && RadioService.isPlaying)) {
            return CommandResult(say = Utterance.Error(ErrorKind.STATION_NOT_FOUND), resume = ResumePolicy.RESUME, ok = false)
        }
        return playRadio(app, next, counted = false).copy(resume = ResumePolicy.RESUME)
    }

    // ------------------------------------------------------------------ transport

    private fun play(app: Context): CommandResult {
        if (spotify?.busy == true || RadioService.isPlaying) return ACK_PLAYING
        if (RadioService.current != null && RadioService.resume(app)) return ACK_PLAYING
        MediaKeys.send(app, KeyEvent.KEYCODE_MEDIA_PLAY)
        return ACK_PLAYING
    }

    private fun skip(app: Context, dir: Int): CommandResult {
        if (RadioService.isPlaying) return switchStation(app, dir)
        MediaKeys.send(app, if (dir > 0) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        return ACK_RESUME
    }

    /** Title and artist (and Spotify, when it plays) on the clock, nothing spoken. */
    private fun whatsPlaying(): CommandResult {
        val station = RadioService.current
        if (station != null && RadioService.isPlaying) {
            val overlay = ClockMath.radioOverlay(station.name)
            return CommandResult(resume = ResumePolicy.RESUME, overlay = overlay, overlayKind = OverlayKind.MUSIC)
        }
        val np = NowPlaying.latest { it.pkg != OWN_PACKAGE && !it.title.isNullOrBlank() }
            ?: return CommandResult(say = Utterance.Error(ErrorKind.GENERIC), resume = ResumePolicy.RESUME, ok = false)
        val source = if (np.pkg == SpotifyPlayer.SPOTIFY) "Spotify" else null
        val text = ClockMath.nowPlayingOverlay(np.title.orEmpty(), np.artist, source)
        return CommandResult(resume = ResumePolicy.RESUME, overlay = text, overlayKind = OverlayKind.MUSIC)
    }

    // ------------------------------------------------------------------ volume

    private fun volumeResult(level: Int) = CommandResult(
        earcon = Earcon.VOLUME, resume = ResumePolicy.RESUME,
        overlay = ClockMath.volumeOverlay(level, lang()), overlayKind = OverlayKind.VOLUME,
    )

    /** Command language of the overlay texts. */
    private fun lang() = VoiceCommands.parser.lang

    // ------------------------------------------------------------------ adb

    /** SET_MEDIA debug action (adb only, see the class comment). */
    private fun setMedia(ctx: Context, i: Intent) {
        val app = ctx.applicationContext
        i.getStringExtra(MediaPrefs.KEY_STRATEGIES)?.let { MediaPrefs.setStrategies(app, it) }
        if (i.hasExtra(MediaPrefs.KEY_A11Y)) MediaPrefs.setA11yAllowed(app, i.getBooleanExtra(MediaPrefs.KEY_A11Y, true))
        i.getStringExtra("artist_favourites")?.let { ArtistStore.setFavourites(app, MediaPrefs.parseNames(it)) }
        Log.i(
            Constants.TAG,
            "Media: ${MediaPrefs.KEY_STRATEGIES}=${MediaPrefs.strategies(app).joinToString(",")} " +
                "${MediaPrefs.KEY_A11Y}=${MediaPrefs.a11yAllowed(app)} favourites=${MediaPrefs.artistFavourites(app).size}",
        )
        i.getStringExtra("match")?.let { text ->
            worker.execute {
                val m = ArtistMatcher.match(listOf(text), ArtistStore.entries(app))
                Log.i(Constants.TAG, "Media: match '$text' -> ${m?.let { "'${it.name}' %.3f margin %.3f".format(Locale.ROOT, it.score, it.margin) }}")
            }
        }
        i.getStringExtra("play")?.let { q ->
            val kind = SearchKind.entries.firstOrNull { it.name.equals(i.getStringExtra("kind"), ignoreCase = true) } ?: SearchKind.ANY
            playSpotify(app, q, kind) { r -> Log.i(Constants.TAG, "Media: play '$q' -> ok=${r.ok}") }
        }
    }
}
