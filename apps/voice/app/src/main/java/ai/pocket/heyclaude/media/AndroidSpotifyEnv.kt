package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Evt
import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.MediaOp
import ai.pocket.heyclaude.clock.NowPlayingInfo
import ai.pocket.heyclaude.command.RadioService
import ai.pocket.heyclaude.command.SearchKind
import ai.pocket.heyclaude.launch.VoiceModeA11yService
import android.app.ActivityManager
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import java.util.concurrent.Executors

/** [SpotifyEnv] on the device. */
internal class AndroidSpotifyEnv(ctx: Context) : SpotifyEnv {
    private val app = ctx.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val spotify = SpotifyPlayer.SPOTIFY

    override fun now() = SystemClock.elapsedRealtime()

    override fun schedule(delayMs: Long, r: Runnable) {
        main.postDelayed(r, delayMs)
    }

    override fun cancel(r: Runnable) {
        main.removeCallbacks(r)
    }

    override fun lastSpotify(): NowPlayingInfo? = NowPlaying.last(spotify)

    override fun eventsSeen() = NowPlaying.seen

    override fun addListener(l: (NowPlayingInfo) -> Unit) = NowPlaying.addListener(l)

    override fun removeListener(l: (NowPlayingInfo) -> Unit) = NowPlaying.removeListener(l)

    override fun musicActive() = MediaKeys.audio(app).isMusicActive && !RadioService.isPlaying

    override fun clockMedia(op: MediaOp, query: String?, focus: String?, uri: String?): Boolean = try {
        Clock.client.media(op, query = query, focus = focus, uri = uri, pkg = spotify)
    } catch (e: Exception) {
        Log.w(Constants.TAG, "clock media $op failed", e)
        false
    }

    override fun mediaKeyPlay() = MediaKeys.send(app, KeyEvent.KEYCODE_MEDIA_PLAY)

    override fun killSpotify() {
        try {
            app.getSystemService(ActivityManager::class.java).killBackgroundProcesses(spotify)
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Spotify: kill failed: $e")
        }
    }

    override fun startPlayFromSearch(query: String, kind: SearchKind): Boolean {
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(spotify)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, SpotifyPlayer.focusFor(kind))
            // A fresh task, so the intent reaches Spotify instead of only bringing its task to the front.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        when (kind) {
            SearchKind.ARTIST -> i.putExtra(MediaStore.EXTRA_MEDIA_ARTIST, query)
            SearchKind.ALBUM -> i.putExtra(MediaStore.EXTRA_MEDIA_ALBUM, query)
            SearchKind.SONG -> i.putExtra(MediaStore.EXTRA_MEDIA_TITLE, query)
            SearchKind.PLAYLIST -> i.putExtra(EXTRA_PLAYLIST, query)
            SearchKind.ANY -> {}
        }
        return start(i)
    }

    override fun startView(uri: String): Boolean =
        start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(spotify).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun start(i: Intent): Boolean = try {
        app.startActivity(i)
        true
    } catch (e: Exception) {
        Log.w(Constants.TAG, "Spotify: ${i.action} not started: $e")
        false
    }

    override fun lookupArtistId(name: String, cb: (String?) -> Unit) {
        worker.execute {
            val id = MusicBrainz.spotifyArtistId(name)
            main.post { cb(id) }
        }
    }

    override fun a11yAvailable() = MediaPrefs.a11yAllowed(app) && VoiceModeA11yService.isConnected

    override fun a11yTap(query: String, timeoutMs: Long, cb: (Boolean) -> Unit): () -> Unit =
        VoiceModeA11yService.tapSpotifyPlay(query, timeoutMs, cb)

    override fun spotifyInFront(): Boolean? = VoiceModeA11yService.spotifyInFront()

    override fun goHome() {
        if (VoiceModeA11yService.isConnected) {
            VoiceModeA11yService.goHome()
            return
        }
        try {
            app.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Spotify: cannot go home: $e")
        }
    }

    override fun log(strategy: String, result: String, ms: Long) {
        Evt.log("spotify", "strategy" to strategy, "result" to result, "ms" to ms)
    }

    companion object {
        /** MediaStore.EXTRA_MEDIA_PLAYLIST (deprecated constant, same value). */
        private const val EXTRA_PLAYLIST = "android.intent.extra.playlist"
        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "spotify-lookup").apply { isDaemon = true } }
    }
}
