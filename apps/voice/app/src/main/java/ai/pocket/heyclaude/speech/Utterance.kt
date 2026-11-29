package ai.pocket.heyclaude.speech

/**
 * What Spot Voice can say, independent of the language. Handlers build these; the speech
 * composer turns them into words of the command language.
 */
sealed class Utterance {
    data class TimeNow(val hour: Int, val minute: Int) : Utterance()
    /** [isoWeekday] 1 = Monday … 7 = Sunday. */
    data class DateIs(val dayOffset: Int, val month: Int, val day: Int, val isoWeekday: Int) : Utterance()
    data class TimerSet(val seconds: Long) : Utterance()
    data class TimerRemaining(val seconds: Long) : Utterance()
    data object TimerCancelled : Utterance()
    data object NoTimer : Utterance()
    /** [dayOffset] 0 = today, 1 = tomorrow (only for repeat == 0). */
    data class AlarmSet(val hour: Int, val minute: Int, val repeat: Int, val dayOffset: Int) : Utterance()
    /** Answer to AlarmQuery. */
    data class AlarmNext(val hour: Int, val minute: Int, val repeat: Int, val dayOffset: Int) : Utterance()
    data object AlarmCancelled : Utterance()
    data object NoAlarm : Utterance()
    data class Snoozed(val minutes: Int) : Utterance()
    data class SleepSet(val seconds: Long) : Utterance()
    data object SleepCancelled : Utterance()
    data class Weather(
        val dayOffset: Int,
        val tempNow: Int?,
        val tempMax: Int,
        val tempMin: Int,
        val condition: WeatherCondition,
        val rainLikely: Boolean,
    ) : Utterance()
    /** Only when the user asks how loud it is. */
    data class VolumeIs(val level: Int) : Utterance()
    data object Okay : Utterance()
    data object Help : Utterance()
    data object NotUnderstood : Utterance()
    data class Error(val kind: ErrorKind) : Utterance()
}

enum class WeatherCondition {
    CLEAR, MAINLY_CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, HEAVY_RAIN, FREEZING_RAIN,
    RAIN_SHOWERS, SNOW, SNOW_SHOWERS, THUNDERSTORM, UNKNOWN,
}

enum class ErrorKind { SPOTIFY_FAILED, STATION_NOT_FOUND, NO_INTERNET, NO_WEATHER, CLOCK_MISSING, NOT_SUPPORTED, GENERIC }
