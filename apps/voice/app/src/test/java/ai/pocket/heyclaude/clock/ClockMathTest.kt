package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import ai.pocket.heyclaude.speech.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** WMO mapping, remaining time, alarm day rules and the overlay texts (clock overlay protocol) of [ClockMath]. */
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
    fun timerAlarmAndSnoozeTexts() {
        assertEquals(":timer: Timer · 10:00", ClockMath.timerOverlay(600))
        assertEquals(":timer: Timer · 1:05:00", ClockMath.timerOverlay(3900))
        assertEquals("0:59", ClockMath.duration(59))
        assertEquals(":timer: Timer aus", ClockMath.timerOffOverlay("de"))
        assertEquals(":timer: Timer off", ClockMath.timerOffOverlay("en"))
        assertEquals(":timer: Kein Timer", ClockMath.noTimerOverlay("de"))
        assertEquals(":timer: No timer", ClockMath.noTimerOverlay("en"))
        assertEquals(":alarm: Wecker · 06:30", ClockMath.alarmOverlay(6, 30, Repeat.ONCE, 0, "de"))
        assertEquals(":alarm: Wecker · 06:30 morgen", ClockMath.alarmOverlay(6, 30, Repeat.ONCE, 1, "de"))
        assertEquals(":alarm: Alarm · 06:30 tomorrow", ClockMath.alarmOverlay(6, 30, Repeat.ONCE, 1, "en"))
        assertEquals(":alarm: Wecker · 06:30 Mo–Fr", ClockMath.alarmOverlay(6, 30, Repeat.WEEKDAYS, 3, "de"))
        assertEquals(":alarm: Alarm · 06:30 Mon–Fri", ClockMath.alarmOverlay(6, 30, Repeat.WEEKDAYS, 3, "en"))
        assertEquals(":alarm: Wecker · 07:00 täglich", ClockMath.alarmOverlay(7, 0, Repeat.DAILY, 0, "de"))
        assertEquals(":alarm: Wecker aus", ClockMath.alarmOffOverlay("de"))
        assertEquals(":alarm: Alarm off", ClockMath.alarmOffOverlay("en"))
        assertEquals(":alarm: Kein Wecker", ClockMath.noAlarmOverlay("de"))
        assertEquals(":alarm: No alarm", ClockMath.noAlarmOverlay("en"))
        assertEquals(":snooze: Schlummern · 9 Min.", ClockMath.snoozeOverlay(9, "de"))
        assertEquals(":snooze: Snooze · 5 min", ClockMath.snoozeOverlay(5, "en"))
        assertEquals(":sleep: Einschlaf-Timer · 30 Min.", ClockMath.sleepOverlay(1800, "de"))
        assertEquals(":sleep: Sleep timer · 90 min", ClockMath.sleepOverlay(5400, "en"))
        assertEquals("rounded up", ":sleep: Einschlaf-Timer · 1 Min.", ClockMath.sleepOverlay(20, "de"))
        assertEquals(":sleep: Einschlaf-Timer aus", ClockMath.sleepOffOverlay("de"))
        assertEquals(":sleep: Sleep timer off", ClockMath.sleepOffOverlay("en"))
        assertEquals("19:05", ClockMath.hhmm(19, 5))
        assertEquals(":time: 19:05", ClockMath.timeOverlay(19, 5))
    }

    @Test
    fun weatherTexts() {
        assertEquals(":rain: 12° · Regen\n↑14° ↓4°", ClockMath.weatherOverlay(WeatherCondition.RAIN, 12, 14, 4, "de"))
        assertEquals(":rain: 12° · Rain\n↑14° ↓4°", ClockMath.weatherOverlay(WeatherCondition.RAIN, 12, 14, 4, "en"))
        assertEquals(":weather: Wolkig\n↑9° ↓-2°", ClockMath.weatherOverlay(WeatherCondition.PARTLY_CLOUDY, null, 9, -2, "de"))
        assertEquals(":weather: 3° · Bedeckt\n↑5° ↓1°", ClockMath.weatherOverlay(WeatherCondition.CLOUDY, 3, 5, 1, "de"))
        assertEquals(":weather: 3° · Overcast\n↑5° ↓1°", ClockMath.weatherOverlay(WeatherCondition.CLOUDY, 3, 5, 1, "en"))
        assertEquals(":weather: 7°\n↑9° ↓2°", ClockMath.weatherOverlay(WeatherCondition.UNKNOWN, 7, 9, 2, "de"))
        assertEquals(":weather: Weather\n↑9° ↓2°", ClockMath.weatherOverlay(WeatherCondition.UNKNOWN, null, 9, 2, "en"))
        assertEquals(":weather: Schnee\n↑0° ↓-5°", ClockMath.weatherOverlay(WeatherCondition.SNOW, null, 0, -5, "de"))
        assertEquals(":rain: Gewitter\n↑25° ↓16°", ClockMath.weatherOverlay(WeatherCondition.THUNDERSTORM, null, 25, 16, "de"))
        // One word list with the clock's weather complication (KLAR, HEITER, WOLKIG, BEDECKT, NEBEL …).
        val de = mapOf(
            WeatherCondition.CLEAR to "Klar", WeatherCondition.MAINLY_CLEAR to "Heiter",
            WeatherCondition.PARTLY_CLOUDY to "Wolkig", WeatherCondition.CLOUDY to "Bedeckt",
            WeatherCondition.FOG to "Nebel", WeatherCondition.DRIZZLE to "Nieselregen",
            WeatherCondition.RAIN_SHOWERS to "Schauer",
        )
        val en = mapOf(
            WeatherCondition.CLEAR to "Clear", WeatherCondition.MAINLY_CLEAR to "Mainly clear",
            WeatherCondition.PARTLY_CLOUDY to "Partly cloudy", WeatherCondition.CLOUDY to "Overcast",
            WeatherCondition.FOG to "Fog", WeatherCondition.DRIZZLE to "Drizzle",
            WeatherCondition.RAIN_SHOWERS to "Showers",
        )
        for ((c, w) in de) assertEquals("$c de", w, ClockMath.conditionLabel(c, "de"))
        for ((c, w) in en) assertEquals("$c en", w, ClockMath.conditionLabel(c, "en"))
        for (c in WeatherCondition.entries) {
            val wet = ClockMath.rainLikely(c, null)
            assertEquals("$c", if (wet) ClockMath.Icon.RAIN else ClockMath.Icon.WEATHER, ClockMath.weatherIcon(c))
            if (c == WeatherCondition.UNKNOWN) continue
            for (lang in listOf("de", "en")) {
                val w = ClockMath.conditionLabel(c, lang)!!
                assertTrue("$c $lang: sentence case, short", w[0].isUpperCase() && w.length <= 14)
            }
        }
    }

    @Test
    fun dateTexts() {
        val d = ClockMath.date(at("2026-11-29T22:00:00+01:00"), 1, berlin)
        assertEquals(":date: Mo, 30.11.", ClockMath.dateOverlay(d, "de"))
        assertEquals(":date: Mon, Nov 30", ClockMath.dateOverlay(d, "en"))
        val newYear = ClockMath.date(at("2026-12-31T23:59:00+01:00"), 1, berlin)
        assertEquals(":date: Fr, 1.1.", ClockMath.dateOverlay(newYear, "de"))
    }

    @Test
    fun musicAndVolumeTexts() {
        assertEquals(":music: Kings of Leon\nSpotify", ClockMath.spotifyOverlay("Kings of Leon"))
        assertEquals(":error: Nicht abspielbar\nKings of Leon · Spotify", ClockMath.spotifyFailedOverlay("Kings of Leon", "de"))
        assertEquals(":error: Can't play that\nKings of Leon · Spotify", ClockMath.spotifyFailedOverlay("Kings of Leon", "en"))
        assertEquals(":radio: SWR3", ClockMath.radioOverlay("SWR3"))
        assertEquals("station names stay one line", ":radio: Radio Bob", ClockMath.radioOverlay(" Radio\nBob "))
        assertEquals(":music: Sex on Fire\nKings of Leon · Spotify", ClockMath.nowPlayingOverlay("Sex on Fire", "Kings of Leon", "Spotify"))
        assertEquals(":music: Sex on Fire\nKings of Leon", ClockMath.nowPlayingOverlay("Sex on Fire", " Kings of Leon ", null))
        assertEquals(":music: Sex on Fire", ClockMath.nowPlayingOverlay("Sex on Fire", "", null))
        assertEquals(":volume: Lautstärke 5", ClockMath.volumeOverlay(5, "de"))
        assertEquals(":volume: Volume 10", ClockMath.volumeOverlay(10, "en"))
        assertEquals(":mute: Stumm", ClockMath.muteOverlay("de"))
        assertEquals(":mute: Muted", ClockMath.muteOverlay("en"))
    }

    @Test
    fun listeningHeardAndNotUnderstood() {
        assertEquals("Ich höre zu", ClockMath.listeningOverlay("de"))
        assertEquals("Listening", ClockMath.listeningOverlay("en"))
        assertEquals("„Timer zehn Minuten“", ClockMath.heardOverlay("timer zehn minuten", "de"))
        assertEquals("“Timer ten minutes”", ClockMath.heardOverlay("timer ten minutes", "en"))
        assertEquals(":question: Nicht verstanden\n„Timer auf blau“", ClockMath.notUnderstoodOverlay("timer auf blau", "de"))
        assertEquals(":question: Didn't catch that\n“Timer on blue”", ClockMath.notUnderstoodOverlay("timer on blue", "en"))
        assertEquals("nothing heard: one line", ":question: Nicht verstanden", ClockMath.notUnderstoodOverlay(" ", "de"))
        assertEquals("„Übermorgen Wecker“", ClockMath.quote("übermorgen wecker", "de"))
        assertEquals("nouns capital, 'morgen' as heard", "„Wie wird das Wetter morgen“", ClockMath.quote(" wie  wird das wetter morgen ", "de"))
        assertEquals("„Wecker sechs Uhr dreißig Montag bis Freitag“", ClockMath.quote("wecker sechs uhr dreißig montag bis freitag", "de"))
        assertEquals("“I'd like Spotify on Monday”", ClockMath.quote("i'd like spotify on monday", "en"))
        assertEquals("“Turn the music up”", ClockMath.quote("turn the music up", "en"))
        assertEquals("", ClockMath.quote(null, "de"))
        val long = ClockMath.quote("spiel " + "sehr ".repeat(30) + "lange musik", "de")
        assertTrue(long, long.length <= 52 && long.endsWith("…“"))
    }

    @Test
    fun errorTexts() {
        assertEquals(
            ":error: Sender nicht gefunden\n„Spiel Radio blau“",
            ClockMath.errorOverlay(ErrorKind.STATION_NOT_FOUND, "spiel radio blau", "de"),
        )
        assertEquals(":error: No internet", ClockMath.errorOverlay(ErrorKind.NO_INTERNET, "", "en"))
        for (k in ErrorKind.entries) {
            for (lang in listOf("de", "en")) {
                val t = ClockMath.errorOverlay(k, null, lang)
                assertTrue("$k $lang: $t", t.startsWith(":error: ") && t.length in 12..40 && '\n' !in t)
            }
        }
        assertEquals(":help: Sag zum Beispiel\n„Timer für zehn Minuten“", ClockMath.helpOverlay("de"))
        assertEquals(":help: Try saying\n“Timer for ten minutes”", ClockMath.helpOverlay("en"))
    }

    @Test
    fun resultCardAddsWhatWasHeard() {
        val timer = ClockMath.timerOverlay(600)
        assertEquals(
            ":timer: Timer · 10:00\n„Timer zehn Minuten“" to OverlayKind.OK,
            ClockMath.resultOverlay(timer, OverlayKind.OK, Utterance.TimerSet(600), "timer zehn minuten", "de"),
        )
        assertEquals(
            "INFO too",
            ":time: 22:00\n“What time is it”" to OverlayKind.INFO,
            ClockMath.resultOverlay(ClockMath.timeOverlay(22, 0), OverlayKind.INFO, Utterance.TimeNow(22, 0), "what time is it", "en"),
        )
        val weather = ClockMath.weatherOverlay(WeatherCondition.RAIN, 12, 14, 4, "de")
        assertEquals("own line 2 stays", weather to OverlayKind.INFO, ClockMath.resultOverlay(weather, OverlayKind.INFO, null, "wetter", "de"))
        val volume = ClockMath.volumeOverlay(5, "de")
        assertEquals("volume: no quote", volume to OverlayKind.VOLUME, ClockMath.resultOverlay(volume, OverlayKind.VOLUME, null, "lauter", "de"))
        assertEquals(
            "radio: no quote",
            ":radio: SWR3" to OverlayKind.MUSIC,
            ClockMath.resultOverlay(":radio: SWR3", OverlayKind.MUSIC, null, "spiel swr3", "de"),
        )
        assertEquals("nothing heard (adb)", timer to OverlayKind.OK, ClockMath.resultOverlay(timer, OverlayKind.OK, null, "", "de"))
    }

    @Test
    fun resultCardForAnswersWithoutOverlay() {
        assertEquals(
            ":error: Keine Wetterdaten\n„Wie wird das Wetter“" to OverlayKind.ERROR,
            ClockMath.resultOverlay(null, OverlayKind.OK, Utterance.Error(ErrorKind.NO_WEATHER), "wie wird das wetter", "de"),
        )
        assertEquals(
            ":question: Nicht verstanden\n„Timer null Minuten“" to OverlayKind.ERROR,
            ClockMath.resultOverlay(null, OverlayKind.OK, Utterance.NotUnderstood, "timer null minuten", "de"),
        )
        assertEquals(
            ClockMath.helpOverlay("en") to OverlayKind.INFO,
            ClockMath.resultOverlay(null, OverlayKind.OK, Utterance.Help, "help", "en"),
        )
        assertNull("pause, next: the earcon only", ClockMath.resultOverlay(null, OverlayKind.OK, null, "pause", "de"))
        assertNull(
            "snooze while ringing: no card over Stop",
            ClockMath.resultOverlay(null, OverlayKind.OK, Utterance.Snoozed(9), "schlummern", "de"),
        )
    }

    /** Every text keeps the overlay protocol: known icon token, at most two lines, no emoji, at most 120 characters. */
    @Test
    fun allTextsFollowTheOverlayProtocol() {
        val day = ClockMath.date(at("2026-11-29T22:00:00+01:00"), 0, berlin)
        val heard = "spiel bitte " + "etwas ".repeat(40)
        val texts = mutableListOf<String>()
        for (lang in listOf("de", "en")) {
            texts += listOf(
                ClockMath.timerOverlay(36_000), ClockMath.timerOffOverlay(lang), ClockMath.noTimerOverlay(lang),
                ClockMath.alarmOverlay(6, 30, 0x5F, 0, lang), ClockMath.alarmOffOverlay(lang), ClockMath.noAlarmOverlay(lang),
                ClockMath.snoozeOverlay(9, lang), ClockMath.sleepOverlay(5400, lang), ClockMath.sleepOffOverlay(lang),
                ClockMath.timeOverlay(6, 5), ClockMath.dateOverlay(day, lang),
                ClockMath.spotifyOverlay(heard), ClockMath.spotifyFailedOverlay(heard, lang), ClockMath.radioOverlay(heard),
                ClockMath.nowPlayingOverlay(heard, heard, "Spotify"), ClockMath.volumeOverlay(10, lang), ClockMath.muteOverlay(lang),
                ClockMath.notUnderstoodOverlay(heard, lang), ClockMath.helpOverlay(lang), ClockMath.listeningOverlay(lang),
                ClockMath.heardOverlay(heard, lang), ClockMath.withHeard(ClockMath.alarmOverlay(6, 30, 0x5F, 0, lang), heard, lang),
            )
            for (c in WeatherCondition.entries) texts += ClockMath.weatherOverlay(c, -12, -3, -15, lang)
            for (k in ErrorKind.entries) texts += ClockMath.errorOverlay(k, heard, lang)
        }
        val tokens = ClockMath.Icon.entries.map { it.token }.toSet()
        val token = Regex("^:([a-z]+): ")
        for (t in texts) {
            assertTrue("$t: ${t.length} chars", t.length <= 120)
            assertTrue("$t: at most two lines", t.count { it == '\n' } <= 1)
            t.split('\n').forEach { l -> assertTrue("$t: no empty or padded line", l.isNotEmpty() && l == l.trim()) }
            token.find(t)?.let { assertTrue("$t: known icon", it.value in tokens) }
            assertFalse("$t: no token in line 2", token.containsMatchIn(t.substringAfter('\n', "")))
            assertTrue("$t: no emoji", t.none { isEmojiLike(it) })
        }
        assertEquals(
            listOf(
                "timer", "alarm", "snooze", "sleep", "time", "date", "weather", "rain", "music", "radio", "volume", "mute",
                "help", "question", "error", "check", "mic",
            ),
            ClockMath.Icon.entries.map { it.token.trim().trim(':') },
        )
    }

    /** Emoji and pictographs (surrogate pairs, misc symbols, dingbats, technical, variation selector). */
    private fun isEmojiLike(c: Char) =
        Character.isSurrogate(c) || c.code in 0x2300..0x23FF || c.code in 0x2600..0x27BF || c.code == 0xFE0F
}
