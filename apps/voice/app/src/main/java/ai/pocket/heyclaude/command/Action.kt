package ai.pocket.heyclaude.command

/** What Spotify should search for ("spiel das Album Thriller" -> ALBUM). */
enum class SearchKind { ANY, ARTIST, ALBUM, SONG, PLAYLIST }

/** Alarm repeat day bitmask: bit0 = Monday … bit6 = Sunday; 0 = once (next occurrence). */
object Repeat {
    const val ONCE = 0
    const val DAILY = 0x7F
    const val WEEKDAYS = 0x1F
    const val WEEKENDS = 0x60

    /** Bit of an ISO weekday (1 = Monday … 7 = Sunday). */
    fun of(isoDay: Int): Int = 1 shl (isoDay - 1)
}

/**
 * What an offline voice command asks for; produced by a [CommandParser], run by [CommandExecutor].
 * "Stopp" / "Pause" / "Ruhe" / "aus" parse to [Pause]; stopping a ringing timer or alarm is no
 * action of its own (the executor maps Pause, TimerCancel, AlarmCancel, Nevermind and RadioStop
 * to stop-ringing while something rings, and Snooze to snooze).
 */
sealed class Action {
    // Music
    data class PlaySearch(val query: String, val kind: SearchKind = SearchKind.ANY) : Action()
    object Play : Action()
    object Pause : Action()
    object Next : Action()
    object Previous : Action()
    object WhatsPlaying : Action()

    // Radio
    data class Radio(val station: String) : Action()
    /** "Radio an": the last station. */
    object RadioResume : Action()
    object RadioStop : Action()
    /** "nächster Sender". */
    object RadioNext : Action()

    // Volume
    /** Relative, in volume key steps (±2 / ±4). */
    data class Volume(val steps: Int) : Action()
    /** Absolute, 0..10. */
    data class VolumeSet(val level: Int) : Action()
    object Mute : Action()
    object Unmute : Action()

    // Timer
    data class Timer(val seconds: Long) : Action()
    object TimerCancel : Action()
    object TimerQuery : Action()

    // Alarm
    /** [repeat] = [Repeat] day bitmask, 0 = once. */
    data class Alarm(val hour: Int, val minute: Int, val repeat: Int = Repeat.ONCE) : Action()
    object AlarmCancel : Action()
    object AlarmQuery : Action()
    /** 0 = the default snooze time (9 min). */
    data class Snooze(val minutes: Int = 0) : Action()

    // Info
    object TimeQuery : Action()
    /** 0 = today, 1 = tomorrow. */
    data class DateQuery(val dayOffset: Int = 0) : Action()
    /** 0 = today, 1 = tomorrow. */
    data class WeatherQuery(val dayOffset: Int = 0) : Action()

    // Sleep timer (music stops after [seconds])
    data class SleepTimer(val seconds: Long) : Action()
    object SleepTimerCancel : Action()

    // Meta
    object Help : Action()
    object Nevermind : Action()

    /** Compact, used in logs and tests: `Timer(300s)`, `Alarm(07:30 r=0x1f)`. Final, so data classes keep it. */
    final override fun toString(): String = when (this) {
        is PlaySearch -> if (kind == SearchKind.ANY) "PlaySearch($query)" else "PlaySearch(${kind.name.lowercase()}:$query)"
        is Radio -> "Radio($station)"
        is Volume -> "Volume($steps)"
        is VolumeSet -> "VolumeSet($level)"
        is Timer -> "Timer(${seconds}s)"
        is Alarm -> if (repeat == Repeat.ONCE) "Alarm(%02d:%02d)".format(hour, minute)
        else "Alarm(%02d:%02d r=0x%02x)".format(hour, minute, repeat)
        is Snooze -> "Snooze(${minutes}m)"
        is DateQuery -> "DateQuery($dayOffset)"
        is WeatherQuery -> "WeatherQuery($dayOffset)"
        is SleepTimer -> "SleepTimer(${seconds}s)"
        else -> javaClass.simpleName
    }
}
