package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import java.time.Instant

/** A clock client that can fetch the weather on request (ProviderClockClient). */
internal interface WeatherRefresher {
    /** Blocking; true when weather not older than [maxAgeMs] is there afterwards. */
    fun refreshWeather(maxAgeMs: Long): Boolean
}

/**
 * Time, date and weather questions. Time and date come from this device; the weather from the
 * Spot Clock (Open-Meteo, today and tomorrow), fetched again first when it is older than an hour.
 * Answers let paused music play on (RESUME) and show the value on the clock.
 */
object InfoActions {
    /** Weather older than this is fetched again before answering. */
    private const val REFRESH_AFTER_MS = 60 * 60_000L
    /** The current temperature is only said while this fresh. */
    private const val TEMP_NOW_MAX_AGE_MS = 3 * 60 * 60_000L
    /** Older data is not used at all. */
    private const val MAX_AGE_MS = 12 * 60 * 60_000L

    fun registerAll(ex: CommandExecutor) {
        ex.register(Action.TimeQuery::class) { _, _, _, done -> done(time()) }
        ex.register(Action.DateQuery::class) { _, a, _, done -> done(date((a as Action.DateQuery).dayOffset)) }
        ex.register(Action.WeatherQuery::class, ClockEnv.handler(slow = true) { weather((it as Action.WeatherQuery).dayOffset) })
    }

    private fun info(say: Utterance, overlay: String) =
        CommandResult(say = say, resume = ResumePolicy.RESUME, overlay = overlay, overlayKind = OverlayKind.INFO)

    internal fun time(): CommandResult {
        val t = Instant.ofEpochMilli(ClockEnv.now()).atZone(ClockEnv.zone())
        return info(Utterance.TimeNow(t.hour, t.minute), ClockMath.timeOverlay(t.hour, t.minute))
    }

    internal fun date(offset: Int): CommandResult {
        val d = ClockMath.date(ClockEnv.now(), offset, ClockEnv.zone())
        return info(Utterance.DateIs(offset, d.monthValue, d.dayOfMonth, d.dayOfWeek.value), ClockMath.dateOverlay(d, ClockEnv.lang()))
    }

    internal fun weather(offset: Int): CommandResult {
        val noWeather = CommandResult(say = Utterance.Error(ErrorKind.NO_WEATHER), resume = ResumePolicy.RESUME, ok = false)
        if (offset !in 0..1) return noWeather
        val c = Clock.client
        val now = ClockEnv.now()
        var w = c.state()?.weather
        if (w == null || now - w.fetchedAtMs > REFRESH_AFTER_MS || w.days.size <= offset) {
            if ((c as? WeatherRefresher)?.refreshWeather(REFRESH_AFTER_MS) == true) w = c.state()?.weather
        }
        if (w == null || now - w.fetchedAtMs > MAX_AGE_MS) return noWeather
        val day = w.days.getOrNull(offset) ?: return noWeather
        val tempNow = if (offset == 0 && now - w.fetchedAtMs <= TEMP_NOW_MAX_AGE_MS) w.tempNow else null
        val condition = ClockMath.condition(if (day.wmo >= 0) day.wmo else if (offset == 0) w.wmoNow else null)
        val rain = ClockMath.rainLikely(condition, day.rainProbMax)
        return info(
            Utterance.Weather(offset, tempNow, day.tempMax, day.tempMin, condition, rain),
            ClockMath.weatherOverlay(condition, tempNow, day.tempMax, day.tempMin),
        )
    }
}
