package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.content.Intent
import android.util.Log

/** Spot Voice's view of the Spot Clock app: timers, alarm, overlay text, media control. */
interface ClockClient {
    /** null = clock missing or too old (no API). */
    fun state(): ClockState?
    fun setTimer(seconds: Long): Boolean
    fun cancelTimer(): Boolean
    /** [repeat] = [ai.pocket.heyclaude.command.Repeat] day bitmask, 0 = once. */
    fun setAlarm(hour: Int, minute: Int, repeat: Int): Boolean
    fun cancelAlarm(): Boolean
    fun stopRinging(): Boolean
    fun snooze(minutes: Int): Boolean
    fun overlay(text: String, kind: OverlayKind, ms: Int = 3500)
    fun media(op: MediaOp, query: String? = null, focus: String? = null, uri: String? = null, pkg: String? = null): Boolean
}

enum class OverlayKind { LISTENING, HEARD, OK, ERROR, MUSIC, VOLUME, INFO }

enum class MediaOp { PLAY_SEARCH, PLAY_URI, PLAY, PAUSE, NEXT, PREVIOUS }

data class ClockState(
    val timerEndMs: Long,
    val timerTotalS: Long,
    val alarmAtMs: Long,
    val alarmHour: Int,
    val alarmMinute: Int,
    val alarmRepeat: Int,
    val snoozeAtMs: Long,
    /** "timer" | "alarm" | null */
    val ringing: String?,
    val weather: WeatherInfo?,
    val nowPlaying: NowPlayingInfo?,
    /** What the snooze at [snoozeAtMs] rings again: "timer" | "alarm"; null = no snooze (or an older clock: alarm). */
    val snoozeKind: String? = null,
)

/** [days] [0] = today, [1] = tomorrow. */
data class WeatherInfo(val fetchedAtMs: Long, val tempNow: Int?, val wmoNow: Int?, val days: List<WeatherDay>)

data class WeatherDay(val tempMax: Int, val tempMin: Int, val wmo: Int, val rainProbMax: Int?)

/** [state] = PlaybackState.STATE_*. */
data class NowPlayingInfo(
    val pkg: String,
    val state: Int,
    val title: String?,
    val artist: String?,
    val album: String?,
    val atMs: Long,
)

/** The active [ClockClient]; [init] binds it to the app context. */
object Clock {
    @Volatile var client: ClockClient = Unbound

    fun init(ctx: Context) {
        if (client === Unbound) client = ProviderClockClient(ctx.applicationContext)
    }

    /** Before [init]: no clock. */
    private object Unbound : ClockClient {
        override fun state(): ClockState? = null
        override fun setTimer(seconds: Long) = false
        override fun cancelTimer() = false
        override fun setAlarm(hour: Int, minute: Int, repeat: Int) = false
        override fun cancelAlarm() = false
        override fun stopRinging() = false
        override fun snooze(minutes: Int) = false
        override fun overlay(text: String, kind: OverlayKind, ms: Int) {}
        override fun media(op: MediaOp, query: String?, focus: String?, uri: String?, pkg: String?) = false
    }
}

/**
 * Fallback when the clock has no provider (older Spot Clock): the broadcasts TIMER (seconds,
 * 0 = cancel), ALARM (hour/minute/repeat, hour -1 = cancel; an old clock ignores repeat),
 * SNOOZE (minutes) and STOP_RINGING. No state, overlay or media.
 */
class BroadcastClockClient(private val app: Context) : ClockClient {
    private val clockPkg = Constants.CLOCK_PACKAGE

    override fun state(): ClockState? = null

    override fun setTimer(seconds: Long) = send(Intent("$clockPkg.TIMER").putExtra("seconds", seconds))

    override fun cancelTimer() = send(Intent("$clockPkg.TIMER").putExtra("seconds", 0L))

    override fun setAlarm(hour: Int, minute: Int, repeat: Int) =
        send(Intent("$clockPkg.ALARM").putExtra("hour", hour).putExtra("minute", minute).putExtra("repeat", repeat))

    override fun cancelAlarm() = send(Intent("$clockPkg.ALARM").putExtra("hour", -1))

    override fun stopRinging() = send(Intent("$clockPkg.STOP_RINGING"))

    override fun snooze(minutes: Int) = send(Intent("$clockPkg.SNOOZE").putExtra("minutes", minutes))

    override fun overlay(text: String, kind: OverlayKind, ms: Int) {}

    override fun media(op: MediaOp, query: String?, focus: String?, uri: String?, pkg: String?) = false

    private fun send(i: Intent): Boolean = try {
        app.sendBroadcast(i.setPackage(clockPkg))
        true
    } catch (e: Exception) {
        Log.w(Constants.TAG, "clock broadcast ${i.action} failed", e)
        false
    }
}
