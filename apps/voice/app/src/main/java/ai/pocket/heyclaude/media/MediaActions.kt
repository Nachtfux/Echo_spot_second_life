package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.RadioBrowser
import ai.pocket.heyclaude.command.RadioService
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.launch.VoiceModeA11yService
import ai.pocket.heyclaude.speech.Earcon
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import java.util.Locale
import kotlin.math.abs

/**
 * Music, radio and volume actions. Music paused by the capture plays again only after
 * Next / Previous / Volume (as in v1.0). Interim: WhatsPlaying, RadioResume, RadioNext,
 * VolumeSet, Mute, Unmute and the sleep timer are not supported yet.
 */
object MediaActions {
    private const val SPOTIFY = "com.spotify.music"
    private val main by lazy { Handler(Looper.getMainLooper()) }

    private val ACK_KEEP = CommandResult(earcon = Earcon.ACK, resume = ResumePolicy.KEEP_PAUSED)
    private val ACK_RESUME = CommandResult(earcon = Earcon.ACK, resume = ResumePolicy.RESUME)
    private val ACK_PLAYING = CommandResult(earcon = Earcon.ACK, resume = ResumePolicy.NEW_PLAYBACK)

    fun registerAll(ex: CommandExecutor) {
        ex.register(Action.PlaySearch::class) { ctx, a, _, done ->
            a as Action.PlaySearch
            // A station with exactly this name ("SWR3") -> radio, else Spotify.
            lookup(VoiceCommands.parser.stationQuery(a.query), strict = true) { station ->
                done(if (station != null) playRadio(ctx, station) else spotify(ctx, a.query))
            }
        }
        ex.register(Action.Radio::class) { ctx, a, _, done ->
            a as Action.Radio
            lookup(VoiceCommands.parser.stationQuery(a.station), strict = false) { station ->
                if (station != null) {
                    done(playRadio(ctx, station))
                } else {
                    Log.i(Constants.TAG, "No station for '${a.station}'")
                    done(CommandResult(say = Utterance.Error(ErrorKind.STATION_NOT_FOUND), resume = ResumePolicy.KEEP_PAUSED, ok = false))
                }
            }
        }
        ex.register(Action.RadioStop::class) { ctx, _, _, done ->
            RadioService.stop(ctx)
            done(ACK_KEEP)
        }
        ex.register(Action.Play::class) { ctx, _, _, done ->
            MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
            done(ACK_PLAYING)
        }
        ex.register(Action.Pause::class) { ctx, _, _, done ->
            Clock.client.stopRinging()                       // "stopp" also ends a ringing timer
            MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
            done(ACK_KEEP)
        }
        ex.register(Action.Next::class) { ctx, _, _, done ->
            MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
            done(ACK_RESUME)
        }
        ex.register(Action.Previous::class) { ctx, _, _, done ->
            MediaKeys.send(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            done(ACK_RESUME)
        }
        ex.register(Action.Volume::class) { ctx, a, _, done ->
            a as Action.Volume
            val audio = MediaKeys.audio(ctx)
            repeat(abs(a.steps)) {
                audio.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (a.steps > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI,
                )
            }
            done(CommandResult(earcon = Earcon.VOLUME, resume = ResumePolicy.RESUME))
        }
        val notYet = listOf(
            Action.WhatsPlaying::class, Action.RadioResume::class, Action.RadioNext::class,
            Action.VolumeSet::class, Action.Mute::class, Action.Unmute::class,
            Action.SleepTimer::class, Action.SleepTimerCancel::class,
        )
        for (type in notYet) {
            ex.register(type) { _, _, _, done ->
                done(CommandResult(say = Utterance.Error(ErrorKind.NOT_SUPPORTED), ok = false))
            }
        }
    }

    /** radio-browser.info lookup off the main thread; [then] runs on the main thread. */
    private fun lookup(query: String, strict: Boolean, then: (RadioBrowser.Station?) -> Unit) {
        Thread({
            val station = RadioBrowser.find(query, strict, radioCountry())
            main.post { then(station) }
        }, "radio-lookup").start()
    }

    /** Country searched first on radio-browser.info: Germany for German commands, else the locale's. */
    private fun radioCountry(): String? =
        if (VoiceCommands.parser.lang == "de") "DE" else Locale.getDefault().country.takeIf { it.length == 2 }

    private fun playRadio(ctx: Context, station: RadioBrowser.Station): CommandResult {
        Log.i(Constants.TAG, "Radio: ${station.name} (${station.votes} votes) ${station.url}")
        RadioService.play(ctx, station)
        return ACK_PLAYING
    }

    private fun spotify(ctx: Context, query: String): CommandResult {
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(SPOTIFY)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            RadioService.stop(ctx)
            ctx.startActivity(i)
            // Spotify comes to the front to start playback; show the clock again afterwards.
            main.postDelayed({ VoiceModeA11yService.goHome() }, 6_000)
            ACK_PLAYING
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Spotify search failed", e)
            CommandResult(say = Utterance.Error(ErrorKind.SPOTIFY_FAILED), resume = ResumePolicy.KEEP_PAUSED, ok = false)
        }
    }
}
