package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.speech.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** WMO mapping, remaining time, alarm day rules and overlay texts of [ClockMath]. */
class ClockMathTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(s: String) = ZonedDateTime.parse("$s[Europe/Berlin]").toInstant().toEpochMilli()

    @Test
    fun wmoCodesMapToConditions() {
        val table = mapOf(
            0 to WeatherCondition.CLEAR, 1 to WeatherCondition.MAINLY_CLEAR, 2 to WeatherCondition.PARTLY_CLOUDY,
            3 to WeatherCondition.CLOUDY, 45 to WeatherCondition.FOG, 48 to WeatherCondition.FOG,
            51 to WeatherCondition.DRIZZLE, 53 to WeatherCondition.DRIZZLE, 55 to WeatherCondition.DRIZZLE,
            56 to WeatherCondition.FREEZING_RAIN, 57 to WeatherCondition.FREEZING_RAIN,
            61 to WeatherCondition.RAIN, 63 to WeatherCondition.RAIN, 65 to WeatherCondition.HEAVY_RAIN,
            66 to WeatherCondition.FREEZING_RAIN, 67 to WeatherCondition.FREEZING_RAIN,
            71 to WeatherCondition.SNOW, 73 to WeatherCondition.SNOW, 75 to WeatherCondition.SNOW, 77 to WeatherCondition.SNOW,
            80 to WeatherCondition.RAIN_SHOWERS, 81 to WeatherCondition.RAIN_SHOWERS, 82 to WeatherCondition.HEAVY_RAIN,
            85 to WeatherCondition.SNOW_SHOWERS, 86 to WeatherCondition.SNOW_SHOWERS,
            95 to WeatherCondition.THUNDERSTORM, 96 to WeatherCondition.THUNDERSTORM, 99 to WeatherCondition.THUNDERSTORM,
            -1 to WeatherCondition.UNKNOWN, 4 to WeatherCondition.UNKNOWN, 100 to WeatherCondition.UNKNOWN,
        )
        for ((code, want) in table) assertEquals("wmo $code", want, ClockMath.condition(code))
        assertEquals(WeatherCondition.UNKNOWN, ClockMath.condition(null))
    }

    @Test
    fun rainLikelyFromCodeOrProbability() {
        assertFalse(ClockMath.rainLikely(WeatherCondition.CLEAR, 49))
        assertTrue(ClockMath.rainLikely(WeatherCondition.CLEAR, 50))
        assertTrue(ClockMath.rainLikely(WeatherCondition.RAIN, 0))
        assertTrue(ClockMath.rainLikely(WeatherCondition.DRIZZLE, null))
        assertTrue(ClockMath.rainLikely(WeatherCondition.THUNDERSTORM, null))
        assertTrue(ClockMath.rainLikely(WeatherCondition.RAIN_SHOWERS, 10))
        assertFalse(ClockMath.rainLikely(WeatherCondition.SNOW, null))
        assertFalse(ClockMath.rainLikely(WeatherCondition.CLOUDY, null))
    }

    @Test
    fun remainingSecondsRoundUp() {
        assertEquals(600, ClockMath.remainingSeconds(1_600_000, 1_000_000))
        assertEquals(5, ClockMath.remainingSeconds(1_004_200, 1_000_000))
        assertEquals(1, ClockMath.remainingSeconds(1_000_001, 1_000_000))
        assertEquals(0, ClockMath.remainingSeconds(1_000_000, 1_000_000))
        assertEquals(0, ClockMath.remainingSeconds(900_000, 1_000_000))
    }

    @Test
    fun nextAlarmTodayTomorrowAndRepeat() {
        val sunEvening = at("2026-11-29T22:00:00+01:00")   // Sunday
        assertEquals(at("2026-11-30T06:30:00+01:00"), ClockMath.nextAlarm(sunEvening, 6, 30, Repeat.ONCE, berlin))
        assertEquals(at("2026-11-29T23:30:00+01:00"), ClockMath.nextAlarm(sunEvening, 23, 30, Repeat.ONCE, berlin))
        assertEquals(at("2026-11-30T06:30:00+01:00"), ClockMath.nextAlarm(sunEvening, 6, 30, Repeat.WEEKDAYS, berlin))
        assertEquals(at("2026-12-05T08:00:00+01:00"), ClockMath.nextAlarm(sunEvening, 8, 0, Repeat.WEEKENDS, berlin))
        assertEquals(at("2026-11-30T00:00:00+01:00"), ClockMath.nextAlarm(sunEvening, 0, 0, Repeat.ONCE, berlin))
        assertEquals(-1, ClockMath.nextAlarm(sunEvening, 24, 0, Repeat.ONCE, berlin))
    }

    @Test
    fun nextAlarmAcrossDst() {
        // 2026-03-29 02:00 CET -> 03:00 CEST: 02:30 does not exist and moves to 03:30.
        assertEquals(
            at("2026-03-29T03:30:00+02:00"),
            ClockMath.nextAlarm(at("2026-03-28T23:00:00+01:00"), 2, 30, Repeat.ONCE, berlin),
        )
        // 2026-10-25 03:00 CEST -> 02:00 CET: 02:30 rings once, at its first instance.
        val first = at("2026-10-25T02:30:00+02:00")
        assertEquals(first, ClockMath.nextAlarm(at("2026-10-25T00:00:00+02:00"), 2, 30, Repeat.DAILY, berlin))
        assertEquals(at("2026-10-26T02:30:00+01:00"), ClockMath.nextAlarm(first, 2, 30, Repeat.DAILY, berlin))
    }

    @Test
    fun alarmSetDayOffsetRules() {
        val evening = at("2026-11-29T22:00:00+01:00")
        assertEquals(1, ClockMath.alarmSetDayOffset(evening, 6, 30, Repeat.ONCE, berlin))
        assertEquals(0, ClockMath.alarmSetDayOffset(evening, 23, 0, Repeat.ONCE, berlin))
        assertEquals("exactly now is tomorrow", 1, ClockMath.alarmSetDayOffset(evening, 22, 0, Repeat.ONCE, berlin))
        assertEquals("repeating: always 0", 0, ClockMath.alarmSetDayOffset(evening, 6, 30, Repeat.WEEKDAYS, berlin))
        assertEquals(
            "the clock's alarm time wins",
            0, ClockMath.alarmSetDayOffset(evening, 6, 30, Repeat.ONCE, berlin, at("2026-11-29T23:59:00+01:00")),
        )
        val beforeMidnight = at("2026-11-29T23:59:30+01:00")
        assertEquals("00:00 at 23:59 -> tomorrow", 1, ClockMath.alarmSetDayOffset(beforeMidnight, 0, 0, Repeat.ONCE, berlin))
    }

    @Test
    fun dayOffsetCountsCalendarDays() {
        val now = at("2026-11-27T22:00:00+01:00")   // Friday
        assertEquals(0, ClockMath.dayOffset(now, at("2026-11-27T23:00:00+01:00"), berlin))
        assertEquals(1, ClockMath.dayOffset(now, at("2026-11-28T00:30:00+01:00"), berlin))
        assertEquals(3, ClockMath.dayOffset(now, at("2026-11-30T06:30:00+01:00"), berlin))
    }

    @Test
    fun repeatLabels() {
        assertEquals("", ClockMath.repeatLabel(Repeat.ONCE, "de"))
        assertEquals("täglich", ClockMath.repeatLabel(Repeat.DAILY, "de"))
        assertEquals("daily", ClockMath.repeatLabel(Repeat.DAILY, "en"))
        assertEquals("Mo–Fr", ClockMath.repeatLabel(Repeat.WEEKDAYS, "de"))
        assertEquals("Mon–Fri", ClockMath.repeatLabel(Repeat.WEEKDAYS, "en"))
        assertEquals("Sa, So", ClockMath.repeatLabel(Repeat.WEEKENDS, "de"))
        assertEquals("Mo, Mi, Fr", ClockMath.repeatLabel(Repeat.of(1) or Repeat.of(3) or Repeat.of(5), "de"))
        assertEquals("Mon, Fri–Sun", ClockMath.repeatLabel(0x71, "en"))
        assertEquals("Do", ClockMath.repeatLabel(Repeat.of(4), "de"))
    }

    @Test
    fun overlayTexts() {
        assertEquals("⏱ 10:00", ClockMath.timerOverlay(600))
        assertEquals("⏱ 1:05:00", ClockMath.timerOverlay(3900))
        assertEquals("0:59", ClockMath.duration(59))
        assertEquals("⏰ 06:30", ClockMath.alarmOverlay(6, 30, Repeat.ONCE, 0, "de"))
        assertEquals("⏰ 06:30 morgen", ClockMath.alarmOverlay(6, 30, Repeat.ONCE, 1, "de"))
        assertEquals("⏰ 06:30 tomorrow", ClockMath.alarmOverlay(6, 30, Repeat.ONCE, 1, "en"))
        assertEquals("⏰ 06:30 Mo–Fr", ClockMath.alarmOverlay(6, 30, Repeat.WEEKDAYS, 3, "de"))
        assertEquals("⏰ 07:00 täglich", ClockMath.alarmOverlay(7, 0, Repeat.DAILY, 0, "de"))
        assertEquals("💤 9 Min.", ClockMath.snoozeOverlay(9, "de"))
        assertEquals("💤 5 min", ClockMath.snoozeOverlay(5, "en"))
        assertEquals("🌧 12° ↑14° ↓4°", ClockMath.weatherOverlay(WeatherCondition.RAIN, 12, 14, 4))
        assertEquals("⛅ ↑9° ↓-2°", ClockMath.weatherOverlay(WeatherCondition.PARTLY_CLOUDY, null, 9, -2))
        assertEquals("19:05", ClockMath.hhmm(19, 5))
    }

    @Test
    fun dateTexts() {
        val d = ClockMath.date(at("2026-11-29T22:00:00+01:00"), 1, berlin)
        assertEquals("Mo, 30.11.", ClockMath.dateOverlay(d, "de"))
        assertEquals("Mon, Nov 30", ClockMath.dateOverlay(d, "en"))
        val newYear = ClockMath.date(at("2026-12-31T23:59:00+01:00"), 1, berlin)
        assertEquals("Fr, 1.1.", ClockMath.dateOverlay(newYear, "de"))
    }
}
