package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Evt
import ai.pocket.heyclaude.R
import ai.pocket.heyclaude.media.StationStore
import ai.pocket.heyclaude.speech.Earcon
import ai.pocket.heyclaude.speech.Speech
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

/**
 * Internet radio player ("Alexa, spiel SWR3"). Exposes a MediaSession, so media keys and the
 * clock's controls (pause, play, next/previous station) work like for Spotify, and the Spot
 * clock shows station name and logo. Holds AUDIOFOCUS_GAIN: other music ends it, short
 * interruptions mute it, ducking requests lower it; [duck] lowers it while a command is heard.
 * A broken stream reconnects a few times before it gives up.
 */
class RadioService : Service() {
    companion object {
        private const val CHANNEL = "radio"
        private const val NOTIFICATION_ID = 21
        const val ACTION_PLAY = "ai.pocket.heyclaude.radio.PLAY"
        const val ACTION_STOP = "ai.pocket.heyclaude.radio.STOP"
        const val ACTION_PAUSE = "ai.pocket.heyclaude.radio.PAUSE"
        const val ACTION_RESUME = "ai.pocket.heyclaude.radio.RESUME"
        const val ACTION_SKIP = "ai.pocket.heyclaude.radio.SKIP"

        /** Player volume while a command is heard, and for ducking requests of other apps. */
        private const val CAPTURE_VOLUME = 0.15f
        private const val DUCK_VOLUME = 0.25f
        /** A transient focus loss longer than this releases the stream. */
        private const val TRANSIENT_HOLD_MS = 30_000L
        private const val PREPARE_TIMEOUT_MS = 12_000L
        private const val STALL_MS = 12_000L
        private const val PAUSED_STOP_MS = 10 * 60_000L
        private const val DUCK_MAX_MS = 30_000L
        private val RETRY_MS = longArrayOf(500, 1_500, 3_000, 5_000)

        @Volatile private var instance: RadioService? = null
        @Volatile private var ducked = false

        /** Station of the running service (also while paused), null when stopped. */
        @Volatile var current: RadioBrowser.Station? = null
            private set

        /** PlaybackState.STATE_* of our radio (STATE_NONE when not running). */
        @Volatile var state: Int = PlaybackState.STATE_NONE
            private set

        /** Playing or connecting. */
        val isPlaying: Boolean
            get() = instance != null && (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING ||
                state == PlaybackState.STATE_CONNECTING)

        /** [counted]: asked for by name (counts for "most played" in [StationStore]). */
        fun play(ctx: Context, station: RadioBrowser.Station, counted: Boolean = true) {
            current = station
            state = PlaybackState.STATE_CONNECTING
            val i = Intent(ctx, RadioService::class.java).setAction(ACTION_PLAY)
                .putExtra("name", station.name).putExtra("url", station.url).putExtra("favicon", station.favicon)
                .putExtra("country", station.country).putExtra("counted", counted)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            if (instance == null) return
            state = PlaybackState.STATE_STOPPED
            ctx.startService(Intent(ctx, RadioService::class.java).setAction(ACTION_STOP))
        }

        fun pause(ctx: Context) {
            if (instance == null) return
            ctx.startService(Intent(ctx, RadioService::class.java).setAction(ACTION_PAUSE))
        }

        /** Plays the paused station again (fresh connection). False when nothing is paused. */
        fun resume(ctx: Context): Boolean {
            if (instance == null || current == null) return false
            ctx.startService(Intent(ctx, RadioService::class.java).setAction(ACTION_RESUME))
            return true
        }

        /** Next (dir > 0) or previous station from [StationStore]; false when there is none to switch to. */
        fun skip(ctx: Context, dir: Int): Boolean {
            val next = StationStore.cycle(ctx, current?.url, dir) ?: return false
            if (next.url == current?.url) return false
            play(ctx, next, counted = false)
            return true
        }

        /**
         * Capture ducking ([ai.pocket.heyclaude.Hooks.duckForCapture]): true = lower our radio while
         * a command is heard, false = back to normal. Returns true when our radio handled it, i.e.
         * it is playing (on) or was ducked (off). Any thread.
         */
        fun duck(on: Boolean): Boolean {
            val svc = instance ?: return false.also { ducked = false }
            if (on && !isPlaying) return false
            if (!on && !ducked) return false
            ducked = on
            svc.main.post {
                svc.applyVolume()
                // Safety net: never stay quiet if the end of the capture is not reported.
                svc.main.removeCallbacks(svc.unduck)
                if (on) svc.main.postDelayed(svc.unduck, DUCK_MAX_MS)
            }
            return true
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private lateinit var session: MediaSession
    private var focus: AudioFocusRequest? = null
    private var stationName = "Radio"
    private var url: String? = null
    private var logo: Bitmap? = null
    private var retries = 0
    /** Volume factor from audio focus (1 = full, 0 = transient loss). */
    private var focusVolume = 1f
    /** Focus is away for a moment (an alarm rings): AUDIOFOCUS_GAIN plays again; a pause by the user ends it. */
    private var lostTransiently = false

    private val prepareTimeout = Runnable { reconnect("prepare timeout") }
    private val stallCheck = Runnable { reconnect("stalled") }
    private val releaseAfterLoss = Runnable {
        Log.i(Constants.TAG, "Radio: focus lost for ${TRANSIENT_HOLD_MS / 1000} s, releasing the stream")
        // Not the user's pause: the stream reconnects when the focus comes back.
        pause(byUser = false)
    }
    private val stopWhenPaused = Runnable { stopSelf() }
    private val unduck = Runnable {
        ducked = false
        applyVolume()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        session = MediaSession(this, "HeyClaudeRadio").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onStop() = stopSelf()
                override fun onSkipToNext() {
                    skip(this@RadioService, 1)
                }
                override fun onSkipToPrevious() {
                    skip(this@RadioService, -1)
                }
            })
            isActive = true
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Radio", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, notification())
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_PLAY -> {
                val name = intent.getStringExtra("name") ?: "Radio"
                val u = intent.getStringExtra("url") ?: return START_NOT_STICKY
                val station = RadioBrowser.Station(name, u, intent.getStringExtra("favicon"), 0, intent.getStringExtra("country"))
                current = station
                StationStore.remember(this, station, intent.getBooleanExtra("counted", true))
                val sameLogo = url == u && logo != null
                stationName = name
                url = u
                if (!sameLogo) logo = null
                retries = 0
                startStream()
                if (!sameLogo) station.favicon?.takeIf { it.startsWith("http") }?.let { loadLogo(it, u) }
            }
        }
        return START_NOT_STICKY
    }

    private fun startStream() {
        val u = url ?: return
        releasePlayer()
        main.removeCallbacks(stopWhenPaused)
        if (!requestFocus()) Log.w(Constants.TAG, "Radio: no audio focus")
        setState(PlaybackState.STATE_BUFFERING)
        main.postDelayed(prepareTimeout, PREPARE_TIMEOUT_MS)
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            setWakeMode(this@RadioService, PowerManager.PARTIAL_WAKE_LOCK)
            setOnPreparedListener {
                main.removeCallbacks(prepareTimeout)
                applyVolume()
                it.start()
                retries = 0
                setState(PlaybackState.STATE_PLAYING)
                Log.i(Constants.TAG, "Radio playing: $stationName")
                Evt.log("radio", "event" to "playing", "station" to stationName)
            }
            setOnInfoListener { _, what, _ ->
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> main.postDelayed(stallCheck, STALL_MS)
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> main.removeCallbacks(stallCheck)
                }
                false
            }
            setOnCompletionListener { reconnect("stream ended") }
            setOnErrorListener { _, what, extra ->
                reconnect("error $what/$extra")
                true
            }
            try {
                setDataSource(u)
                prepareAsync()
            } catch (e: Exception) {
                Log.w(Constants.TAG, "Radio: cannot open $u", e)
                main.post { reconnect("cannot open") }
            }
        }
        updateMetadata()
    }

    /** Live stream broke: try again a few times, quickly at first. */
    private fun reconnect(why: String) {
        main.removeCallbacks(prepareTimeout)
        main.removeCallbacks(stallCheck)
        if (url == null || state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_STOPPED) return
        if (retries >= RETRY_MS.size) {
            Log.w(Constants.TAG, "Radio: $why, giving up on $stationName")
            Evt.log("radio", "event" to "failed", "station" to stationName, "why" to why)
            Speech.feedback.earcon(Earcon.NACK)
            stopSelf()
            return
        }
        val delay = RETRY_MS[retries++]
        Log.i(Constants.TAG, "Radio: $why, reconnecting in $delay ms ($retries/${RETRY_MS.size})")
        Evt.log("radio", "event" to "reconnect", "station" to stationName, "why" to why, "try" to retries)
        releasePlayer()
        setState(PlaybackState.STATE_CONNECTING)
        main.postDelayed({ if (state == PlaybackState.STATE_CONNECTING) startStream() }, delay)
    }

    private fun resume() {
        // Already playing (e.g. a PLAY key after the capture): keep the stream.
        if (player != null && (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING)) return
        // Live stream: reconnect instead of resuming a stale buffer.
        retries = 0
        startStream()
    }

    /** [byUser] false: released during a transient focus loss, which still plays again on GAIN. */
    private fun pause(byUser: Boolean = true) {
        main.removeCallbacks(prepareTimeout)
        main.removeCallbacks(stallCheck)
        main.removeCallbacks(releaseAfterLoss)
        releasePlayer()
        if (byUser) lostTransiently = false
        setState(PlaybackState.STATE_PAUSED)
        main.removeCallbacks(stopWhenPaused)
        main.postDelayed(stopWhenPaused, PAUSED_STOP_MS)
    }

    private fun releasePlayer() {
        player?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        player = null
    }

    private fun applyVolume() {
        val v = minOf(focusVolume, if (ducked) CAPTURE_VOLUME else 1f)
        try {
            player?.setVolume(v, v)
        } catch (_: Exception) {
        }
    }

    private fun requestFocus(): Boolean {
        val am = getSystemService(AudioManager::class.java)
        // One request for the service's lifetime: a new request (switching stations) would send
        // AUDIOFOCUS_LOSS to the previous listener, which then paused the station just started.
        val req = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener({ change -> onFocus(change) }, main)
            .build().also { focus = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun onFocus(change: Int) {
        Log.i(Constants.TAG, "Radio: audio focus $change")
        when (change) {
            // Another app plays music now: the radio ends ("Radio an" plays it again).
            AudioManager.AUDIOFOCUS_LOSS -> {
                Evt.log("radio", "event" to "focus_lost", "station" to stationName)
                stopSelf()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                focusVolume = 0f
                lostTransiently = true
                applyVolume()
                main.removeCallbacks(releaseAfterLoss)
                main.postDelayed(releaseAfterLoss, TRANSIENT_HOLD_MS)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                focusVolume = DUCK_VOLUME
                applyVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                main.removeCallbacks(releaseAfterLoss)
                focusVolume = 1f
                if (lostTransiently && player == null && state == PlaybackState.STATE_PAUSED) startStream()
                lostTransiently = false
                applyVolume()
            }
        }
    }

    private fun setState(s: Int) {
        state = s
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
                )
                .setState(s, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
    }

    private fun updateMetadata() {
        val b = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, stationName)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "Radio")
        logo?.let { b.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
        session.setMetadata(b.build())
    }

    private fun loadLogo(link: String, forUrl: String) {
        Thread({
            try {
                val con = URL(link).openConnection() as HttpURLConnection
                con.connectTimeout = 4000
                con.readTimeout = 6000
                con.setRequestProperty("User-Agent", "SpotVoice/1.1")
                val bmp = con.inputStream.use { BitmapFactory.decodeStream(it) }
                con.disconnect()
                if (bmp != null && bmp.width >= 64) main.post {
                    if (url == forUrl) {
                        logo = bmp
                        updateMetadata()
                    }
                }
            } catch (e: Exception) {
                Log.i(Constants.TAG, "Radio logo not loaded: $e")
            }
        }, "radio-logo").start()
    }

    private fun notification(): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_spark)
            .setContentTitle(stationName)
            .setContentText("Radio")
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken))
            .build()

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        releasePlayer()
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        session.isActive = false
        session.release()
        state = PlaybackState.STATE_NONE
        current = null
        ducked = false
        instance = null
        Evt.log("radio", "event" to "stopped", "station" to stationName)
        super.onDestroy()
    }
}
