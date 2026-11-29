package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.speech.WeatherCondition
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Pure logic for the clock actions (JVM-tested): WMO codes, remaining time, alarm days and the
 * short overlay texts shown on the Spot Clock. Alarm times follow the clock's rules
 * (apps/clock AlarmMath): next occurrence strictly after now, DST-safe.
 */
internal object ClockMath {
    /** WMO weather code (Open-Meteo) -> condition. */
    fun condition(wmo: Int?): WeatherCondition = when (wmo) {
        0 -> WeatherCondition.CLEAR
        1 -> WeatherCondition.MAINLY_CLEAR
        2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY
        45, 48 -> WeatherCondition.FOG
        51, 53, 55 -> WeatherCondition.DRIZZLE
        56, 57, 66, 67 -> WeatherCondition.FREEZING_RAIN
        61, 63 -> WeatherCondition.RAIN
        65, 82 -> WeatherCondition.HEAVY_RAIN
        80, 81 -> WeatherCondition.RAIN_SHOWERS
        71, 73, 75, 77 -> WeatherCondition.SNOW
        85, 86 -> WeatherCondition.SNOW_SHOWERS
        95, 96, 99 -> WeatherCondition.THUNDERSTORM
        else -> WeatherCondition.UNKNOWN
    }

    private val RAINY = setOf(
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN,
        WeatherCondition.FREEZING_RAIN, WeatherCondition.RAIN_SHOWERS, WeatherCondition.THUNDERSTORM,
    )

    /** Rain is likely: a rain code, or a precipitation probability of 50 % or more. */
    fun rainLikely(c: WeatherCondition, rainProbMax: Int?): Boolean = c in RAINY || (rainProbMax ?: 0) >= 50

    /** Whole seconds left until [endMs], rounded up (4.2 s left -> 5); 0 when over. */
    fun remainingSeconds(endMs: Long, nowMs: Long): Long = if (endMs <= nowMs) 0 else (endMs - nowMs + 999) / 1000

    /** First instant after [nowMs] with local time [hour]:[minute] on a day of [repeat] (0 = any); -1 if invalid. */
    fun nextAlarm(nowMs: Long, hour: Int, minute: Int, repeat: Int, zone: ZoneId): Long {
        if (hour !in 0..23 || minute !in 0..59) return -1
        val mask = repeat and Repeat.DAILY
        val t = LocalTime.of(hour, minute)
        val d = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        for (i in 0..8) {
            val day = d.plusDays(i.toLong())
            if (mask != Repeat.ONCE && (mask and Repeat.of(day.dayOfWeek.value)) == 0) continue
            val ms = ZonedDateTime.of(day, t, zone).toInstant().toEpochMilli()
            if (ms > nowMs) return ms
        }
        return -1
    }

    /** Calendar days from the local date of [nowMs] to that of [atMs] (0 = today, 1 = tomorrow). */
    fun dayOffset(nowMs: Long, atMs: Long, zone: ZoneId): Int {
        val a = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val b = Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(a, b).toInt()
    }

    /**
     * AlarmSet.dayOffset: for a one-off alarm 0 (still ahead today) or 1 (tomorrow), from the
     * clock's [alarmAtMs] when known, else computed; always 0 for repeating alarms.
     */
    fun alarmSetDayOffset(nowMs: Long, hour: Int, minute: Int, repeat: Int, zone: ZoneId, alarmAtMs: Long = 0): Int {
        if ((repeat and Repeat.DAILY) != Repeat.ONCE) return 0
        val at = if (alarmAtMs > nowMs) alarmAtMs else nextAlarm(nowMs, hour, minute, Repeat.ONCE, zone)
        return if (at < 0) 0 else dayOffset(nowMs, at, zone).coerceIn(0, 1)
    }

    /** Local date [offset] days after the date of [nowMs]. */
    fun date(nowMs: Long, offset: Int, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().plusDays(offset.toLong())

    // ------------------------------------------------------------ overlay --

    private val DAYS_DE = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    private val DAYS_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun de(lang: String) = lang != "en"

    fun hhmm(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    /** "10:00", "1:05:00". */
    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
        else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }

    /** "" once, "täglich" / "daily", else runs of days: "Mo–Fr", "Sa, So", "Mo, Mi, Fr". */
    fun repeatLabel(repeat: Int, lang: String): String {
        val mask = repeat and Repeat.DAILY
        if (mask == Repeat.ONCE) return ""
        if (mask == Repeat.DAILY) return if (de(lang)) "täglich" else "daily"
        val names = if (de(lang)) DAYS_DE else DAYS_EN
        val parts = mutableListOf<String>()
        var i = 0
        while (i < 7) {
            if ((mask and (1 shl i)) == 0) {
                i++
                continue
            }
            var j = i
            while (j + 1 < 7 && (mask and (1 shl (j + 1))) != 0) j++
            when {
                j - i >= 2 -> parts += "${names[i]}–${names[j]}"
                j > i -> { parts += names[i]; parts += names[j] }
                else -> parts += names[i]
            }
            i = j + 1
        }
        return parts.joinToString(", ")
    }

    fun timerOverlay(seconds: Long) = "⏱ " + duration(seconds)

    fun timerOffOverlay(lang: String) = if (de(lang)) "⏱ Timer aus" else "⏱ Timer off"

    fun noTimerOverlay(lang: String) = if (de(lang)) "Kein Timer" else "No timer"

    /** "⏰ 06:30", "⏰ 06:30 morgen", "⏰ 06:30 Mo–Fr". */
    fun alarmOverlay(hour: Int, minute: Int, repeat: Int, dayOffset: Int, lang: String): String {
        val days = repeatLabel(repeat, lang)
        val tail = when {
            days.isNotEmpty() -> " $days"
            dayOffset == 1 -> if (de(lang)) " morgen" else " tomorrow"
            else -> ""
        }
        return "⏰ " + hhmm(hour, minute) + tail
    }

    fun alarmOffOverlay(lang: String) = if (de(lang)) "⏰ Wecker aus" else "⏰ Alarm off"

    fun noAlarmOverlay(lang: String) = if (de(lang)) "Kein Wecker" else "No alarm"

    fun snoozeOverlay(minutes: Int, lang: String) = if (de(lang)) "💤 $minutes Min." else "💤 $minutes min"

    /** "So, 29.11." / "Sun, Nov 29". */
    fun dateOverlay(d: LocalDate, lang: String): String {
        val wd = d.dayOfWeek.value - 1
        return if (de(lang)) "${DAYS_DE[wd]}, ${d.dayOfMonth}.${d.monthValue}."
        else "${DAYS_EN[wd]}, ${MONTHS_EN[d.monthValue - 1]} ${d.dayOfMonth}"
    }

    /** Leading symbol for the clock's overlay band. */
    fun weatherSymbol(c: WeatherCondition): String = when (c) {
        WeatherCondition.CLEAR -> "☀️"
        WeatherCondition.MAINLY_CLEAR -> "🌤"
        WeatherCondition.PARTLY_CLOUDY -> "⛅"
        WeatherCondition.CLOUDY -> "☁️"
        WeatherCondition.FOG -> "🌫"
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN_SHOWERS -> "🌦"
        WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN, WeatherCondition.FREEZING_RAIN -> "🌧"
        WeatherCondition.SNOW, WeatherCondition.SNOW_SHOWERS -> "🌨"
        WeatherCondition.THUNDERSTORM -> "⛈"
        WeatherCondition.UNKNOWN -> "🌡"
    }

    /** "🌧 12° ↑14° ↓4°" (today, with the current temperature) or "🌧 ↑14° ↓4°". */
    fun weatherOverlay(c: WeatherCondition, tempNow: Int?, max: Int, min: Int): String {
        val now = if (tempNow != null) "$tempNow° " else ""
        return "${weatherSymbol(c)} $now↑$max° ↓$min°"
    }
}
