package ai.pocket.heyclaude.clock

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** CLOCK_EVENT handling and the ClockApi state parser. */
class ClockEventsTest {
    @Before
    fun setUp() = ClockEvents.reset()

    @After
    fun tearDown() = ClockEvents.reset()

    private fun event(evt: String, vararg kv: Pair<String, Any?>) =
        ClockEvents.handle(evt, System.currentTimeMillis(), mapOf(*kv)::get)

    @Test
    fun nowPlayingReachesListenersAndLast() {
        val seen = mutableListOf<NowPlayingInfo>()
        val l: (NowPlayingInfo) -> Unit = { seen += it }
        ClockEvents.addNowPlayingListener(l)
        ClockEvents.addNowPlayingListener(l)   // added once
        event("now_playing", "pkg" to "com.spotify.music", "state" to 3, "title" to "T", "artist" to "A", "album" to "B", "at" to 42L)
        val info = NowPlayingInfo("com.spotify.music", 3, "T", "A", "B", 42L)
        assertEquals(listOf(info), seen)
        assertEquals(info, ClockEvents.lastNowPlaying)

        event("now_playing", "pkg" to "", "state" to 0)
        assertNull("nothing plays", ClockEvents.lastNowPlaying)
        assertEquals(2, seen.size)
        assertEquals("", seen[1].pkg)

        ClockEvents.removeNowPlayingListener(l)
        event("now_playing", "pkg" to "x", "state" to 2)
        assertEquals(2, seen.size)
    }

    @Test
    fun ringingFollowsEventsAndState() {
        event("ringing", "kind" to "alarm")
        assertEquals("alarm", ClockEvents.ringing)
        event("ringing", "kind" to "")
        assertNull(ClockEvents.ringing)
        event("ringing", "kind" to "timer")
        ClockEvents.syncRinging(null)
        assertNull("the clock's state wins over a stale event", ClockEvents.ringing)
        ClockEvents.syncRinging("timer")
        assertEquals("timer", ClockEvents.ringing)
    }

    @Test
    fun staleRingingExpires() {
        ClockEvents.handle("ringing", System.currentTimeMillis() - 12 * 60_000L, mapOf("kind" to "alarm")::get)
        assertNull(ClockEvents.ringing)
    }

    @Test
    fun otherEventsAreHarmless() {
        event("alarm_changed")
        event("something_new", "x" to 1)
        assertNull(ClockEvents.ringing)
        assertNull(ClockEvents.lastNowPlaying)
    }

    @Test
    fun parseFullState() {
        val b = mapOf<String, Any?>(
            "ok" to true, "api" to 1, "now" to 1000L,
            "timer_end" to 61_000L, "timer_total_s" to 60L,
            "alarm_at" to 90_000L, "alarm_hour" to 6, "alarm_minute" to 30, "alarm_repeat" to 31,
            "snooze_at" to 0L, "missed_at" to 0L, "ringing" to "alarm",
            "weather_at" to 500L, "temp_now" to 12, "wmo_now" to 2, "days" to 2,
            "day0_max" to 14, "day0_min" to 4, "day0_wmo" to 61, "day0_rain" to 80,
            "day1_max" to 9, "day1_min" to -2, "day1_wmo" to 3, "day1_rain" to -1,
            "np_pkg" to "com.spotify.music", "np_state" to 3, "np_title" to "T", "np_artist" to "A", "np_at" to 7L,
        )
        val s = ProviderClockClient.parseState(b::get)
        assertEquals(
            ClockState(
                timerEndMs = 61_000, timerTotalS = 60, alarmAtMs = 90_000, alarmHour = 6, alarmMinute = 30,
                alarmRepeat = 31, snoozeAtMs = 0, ringing = "alarm",
                weather = WeatherInfo(500, 12, 2, listOf(WeatherDay(14, 4, 61, 80), WeatherDay(9, -2, 3, null))),
                nowPlaying = NowPlayingInfo("com.spotify.music", 3, "T", "A", null, 7),
            ),
            s,
        )
    }

    @Test
    fun parseEmptyState() {
        val s = ProviderClockClient.parseState(mapOf<String, Any?>("ok" to true, "ringing" to "", "alarm_hour" to -1)::get)
        assertEquals(ClockState(0, 0, 0, -1, 0, 0, 0, null, null, null), s)
    }

    @Test
    fun parseSnoozeKind() {
        fun parse(vararg kv: Pair<String, Any?>) = ProviderClockClient.parseState(mapOf<String, Any?>("alarm_hour" to -1, *kv)::get)
        assertEquals("timer", parse("snooze_at" to 99_000L, "snooze_kind" to "timer").snoozeKind)
        assertEquals("alarm", parse("snooze_at" to 99_000L, "snooze_kind" to "alarm").snoozeKind)
        assertNull("clock without snooze_kind", parse("snooze_at" to 99_000L).snoozeKind)
        assertNull("no snooze, no kind", parse("snooze_at" to 0L, "snooze_kind" to "timer").snoozeKind)
    }
}
