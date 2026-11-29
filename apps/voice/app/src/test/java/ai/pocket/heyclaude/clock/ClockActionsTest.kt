package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandContext
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.MainThread
import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import ai.pocket.heyclaude.speech.WeatherCondition
import android.content.ContextWrapper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** Timer, alarm, snooze, time, date and weather handlers against a fake clock. */
class ClockActionsTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(s: String) = ZonedDateTime.parse("$s[Europe/Berlin]").toInstant().toEpochMilli()

    private val sundayEvening = at("2026-11-29T22:00:00+01:00")
    private var now = sundayEvening
    private var lang = "de"

    private class FakeClock(private val now: () -> Long) : ClockClient, WeatherRefresher {
        var st: ClockState? = ClockState(0, 0, 0, -1, 0, 0, 0, null, null, null)
        var accept = true
        var snoozeOk = false
        var afterRefresh: WeatherInfo? = null
        val calls = mutableListOf<String>()

        override fun state() = st
        override fun setTimer(seconds: Long): Boolean {
            calls += "setTimer($seconds)"
            st = st?.copy(timerEndMs = now() + seconds * 1000, timerTotalS = seconds)
            return accept
        }
        override fun cancelTimer() = accept.also { calls += "cancelTimer" }
        override fun setAlarm(hour: Int, minute: Int, repeat: Int): Boolean {
            calls += "setAlarm($hour:$minute r=$repeat)"
            val next = ClockMath.nextAlarm(now(), hour, minute, repeat, ZoneId.of("Europe/Berlin"))
            st = st?.copy(alarmAtMs = next, alarmHour = hour, alarmMinute = minute, alarmRepeat = repeat)
            return accept
        }
        override fun cancelAlarm() = accept.also { calls += "cancelAlarm" }
        override fun stopRinging() = true.also { calls += "stopRinging" }
        override fun snooze(minutes: Int) = snoozeOk.also { calls += "snooze($minutes)" }
        override fun overlay(text: String, kind: OverlayKind, ms: Int) {}
        override fun media(op: MediaOp, query: String?, focus: String?, uri: String?, pkg: String?) = false
        override fun refreshWeather(maxAgeMs: Long): Boolean {
            calls += "refresh"
            val w = afterRefresh ?: return false
            st = st?.copy(weather = w)
            return true
        }
    }

    private val clock = FakeClock { now }
    private lateinit var oldClock: ClockClient
    private lateinit var oldNow: () -> Long
    private lateinit var oldZone: () -> ZoneId
    private lateinit var oldLang: () -> String
    private lateinit var oldIo: (() -> Unit) -> Unit
    private lateinit var oldSlowIo: (() -> Unit) -> Unit

    @Before
    fun setUp() {
        oldClock = Clock.client
        oldNow = ClockEnv.now
        oldZone = ClockEnv.zone
        oldLang = ClockEnv.lang
        oldIo = ClockEnv.io
        oldSlowIo = ClockEnv.slowIo
        Clock.client = clock
        ClockEnv.now = { now }
        ClockEnv.zone = { berlin }
        ClockEnv.lang = { lang }
        ClockEnv.io = { it() }
        ClockEnv.slowIo = { it() }
    }

    @After
    fun tearDown() {
        Clock.client = oldClock
        ClockEnv.now = oldNow
        ClockEnv.zone = oldZone
        ClockEnv.lang = oldLang
        ClockEnv.io = oldIo
        ClockEnv.slowIo = oldSlowIo
        CommandExecutor.reset()
    }

    private fun assertAnswer(r: CommandResult, say: Utterance, overlay: String?, kind: OverlayKind? = null) {
        assertEquals(say, r.say)
        assertEquals(overlay, r.overlay)
        if (kind != null) assertEquals(kind, r.overlayKind)
        assertEquals("music plays on after clock answers", ResumePolicy.RESUME, r.resume)
    }

    // ---------------------------------------------------------------- timer --

    @Test
    fun timerSet() {
        assertAnswer(ClockActions.timer(600), Utterance.TimerSet(600), ":timer: Timer · 10:00", OverlayKind.OK)
        assertEquals(listOf("setTimer(600)"), clock.calls)
    }

    @Test
    fun timerWithoutClock() {
        clock.accept = false
        val r = ClockActions.timer(300)
        assertEquals(Utterance.Error(ErrorKind.CLOCK_MISSING), r.say)
        assertFalse(r.ok)
        assertEquals(ResumePolicy.RESUME, r.resume)
    }

    @Test
    fun timerQueryRoundsUp() {
        clock.st = clock.st!!.copy(timerEndMs = now + 252_400, timerTotalS = 300)
        assertAnswer(ClockActions.timerQuery(), Utterance.TimerRemaining(253), ":timer: Timer · 4:13", OverlayKind.INFO)
    }

    @Test
    fun timerQueryWithoutTimer() {
        clock.st = clock.st!!.copy(timerEndMs = now - 1)
        assertAnswer(ClockActions.timerQuery(), Utterance.NoTimer, ":timer: Kein Timer", OverlayKind.INFO)
        clock.st = null
        assertEquals(Utterance.Error(ErrorKind.CLOCK_MISSING), ClockActions.timerQuery().say)
    }

    @Test
    fun timerCancel() {
        assertAnswer(ClockActions.timerCancel(), Utterance.NoTimer, ":timer: Kein Timer")
        assertTrue("nothing to cancel", clock.calls.isEmpty())
        clock.st = clock.st!!.copy(timerEndMs = now + 60_000)
        assertAnswer(ClockActions.timerCancel(), Utterance.TimerCancelled, ":timer: Timer aus")
        assertEquals(listOf("cancelTimer"), clock.calls)
    }

    @Test
    fun snoozedTimerCanBeCancelled() {
        // "Alexa, schlummern" while the timer rang: the clock keeps a timer snooze, timer_end is gone.
        clock.st = clock.st!!.copy(timerEndMs = 0, snoozeAtMs = now + 9 * 60_000, snoozeKind = "timer")
        assertAnswer(ClockActions.timerCancel(), Utterance.TimerCancelled, ":timer: Timer aus")
        assertEquals(listOf("cancelTimer"), clock.calls)
    }

    @Test
    fun snoozedTimerIsReported() {
        clock.st = clock.st!!.copy(timerEndMs = 0, snoozeAtMs = now + 8 * 60_000, snoozeKind = "timer")
        assertAnswer(ClockActions.timerQuery(), Utterance.TimerRemaining(480), ":timer: Timer · 8:00", OverlayKind.INFO)
    }

    @Test
    fun snoozedAlarmIsNoTimer() {
        clock.st = clock.st!!.copy(timerEndMs = 0, snoozeAtMs = now + 9 * 60_000, snoozeKind = "alarm")
        assertEquals(Utterance.NoTimer, ClockActions.timerQuery().say)
        assertEquals(Utterance.NoTimer, ClockActions.timerCancel().say)
        assertTrue(clock.calls.isEmpty())
    }

    @Test
    fun timerCancelOnOldClockJustCancels() {
        clock.st = null
        assertEquals(Utterance.TimerCancelled, ClockActions.timerCancel().say)
        assertEquals(listOf("cancelTimer"), clock.calls)
    }

    // ---------------------------------------------------------------- alarm --

    @Test
    fun alarmTomorrowAndToday() {
        assertAnswer(ClockActions.alarm(Action.Alarm(6, 30)), Utterance.AlarmSet(6, 30, 0, 1), ":alarm: Wecker · 06:30 morgen", OverlayKind.OK)
        assertAnswer(ClockActions.alarm(Action.Alarm(23, 15)), Utterance.AlarmSet(23, 15, 0, 0), ":alarm: Wecker · 23:15")
    }

    @Test
    fun alarmRepeating() {
        assertAnswer(
            ClockActions.alarm(Action.Alarm(6, 30, Repeat.WEEKDAYS)), Utterance.AlarmSet(6, 30, Repeat.WEEKDAYS, 0),
            ":alarm: Wecker · 06:30 Mo–Fr",
        )
        lang = "en"
        assertEquals(":alarm: Alarm · 07:00 daily", ClockActions.alarm(Action.Alarm(7, 0, Repeat.DAILY)).overlay)
        assertEquals(listOf("setAlarm(6:30 r=31)", "setAlarm(7:0 r=127)"), clock.calls)
    }

    @Test
    fun alarmRepeatOnOldClockIsOnce() {
        clock.st = null
        assertEquals(Utterance.AlarmSet(6, 30, 0, 1), ClockActions.alarm(Action.Alarm(6, 30, Repeat.WEEKDAYS)).say)
    }

    @Test
    fun alarmQueryDayOffsets() {
        clock.setAlarm(6, 30, Repeat.WEEKDAYS)
        assertAnswer(ClockActions.alarmQuery(), Utterance.AlarmNext(6, 30, Repeat.WEEKDAYS, 1), ":alarm: Wecker · 06:30 Mo–Fr", OverlayKind.INFO)
        now = at("2026-11-27T22:00:00+01:00")   // Friday evening: next ring on Monday
        clock.setAlarm(6, 30, Repeat.WEEKDAYS)
        assertEquals(Utterance.AlarmNext(6, 30, Repeat.WEEKDAYS, 3), ClockActions.alarmQuery().say)
    }

    @Test
    fun alarmQuerySnoozeFirst() {
        clock.setAlarm(6, 30, Repeat.DAILY)
        clock.st = clock.st!!.copy(snoozeAtMs = at("2026-11-29T22:09:00+01:00"))
        assertEquals(Utterance.AlarmNext(22, 9, 0, 0), ClockActions.alarmQuery().say)
    }

    @Test
    fun alarmQueryIgnoresASnoozedTimer() {
        clock.st = clock.st!!.copy(snoozeAtMs = at("2026-11-29T22:09:00+01:00"), snoozeKind = "timer")
        assertEquals(Utterance.NoAlarm, ClockActions.alarmQuery().say)
        clock.setAlarm(6, 30, 0)
        assertEquals("the alarm, not the timer snooze", Utterance.AlarmNext(6, 30, 0, 1), ClockActions.alarmQuery().say)
    }

    @Test
    fun alarmCancelLeavesASnoozedTimer() {
        clock.st = clock.st!!.copy(snoozeAtMs = now + 60_000, snoozeKind = "timer")
        assertEquals(Utterance.NoAlarm, ClockActions.alarmCancel().say)
        assertTrue(clock.calls.isEmpty())
        clock.st = clock.st!!.copy(snoozeKind = "alarm")
        assertEquals(Utterance.AlarmCancelled, ClockActions.alarmCancel().say)
        assertEquals(listOf("cancelAlarm"), clock.calls)
    }

    @Test
    fun alarmQueryNone() {
        assertAnswer(ClockActions.alarmQuery(), Utterance.NoAlarm, ":alarm: Kein Wecker", OverlayKind.INFO)
    }

    @Test
    fun alarmCancel() {
        assertEquals(Utterance.NoAlarm, ClockActions.alarmCancel().say)
        assertTrue(clock.calls.isEmpty())
        clock.setAlarm(6, 30, 0)
        assertAnswer(ClockActions.alarmCancel(), Utterance.AlarmCancelled, ":alarm: Wecker aus")
        clock.st = clock.st!!.copy(alarmAtMs = 0, snoozeAtMs = now + 60_000)
        assertEquals("a pending snooze is cancelled too", Utterance.AlarmCancelled, ClockActions.alarmCancel().say)
    }

    @Test
    fun snoozeWhenNothingRings() {
        val r = ClockActions.snooze(Action.Snooze())
        assertEquals(Utterance.NotUnderstood, r.say)
        assertFalse(r.ok)
        clock.snoozeOk = true
        assertAnswer(ClockActions.snooze(Action.Snooze()), Utterance.Snoozed(9), ":snooze: Schlummern · 9 Min.")
        assertEquals(Utterance.Snoozed(5), ClockActions.snooze(Action.Snooze(5)).say)
        assertEquals(listOf("snooze(9)", "snooze(9)", "snooze(5)"), clock.calls)
    }

    // ----------------------------------------------------------------- info --

    @Test
    fun timeAndDate() {
        assertAnswer(InfoActions.time(), Utterance.TimeNow(22, 0), ":time: 22:00", OverlayKind.INFO)
        assertAnswer(InfoActions.date(0), Utterance.DateIs(0, 11, 29, 7), ":date: So, 29.11.", OverlayKind.INFO)
        assertAnswer(InfoActions.date(1), Utterance.DateIs(1, 11, 30, 1), ":date: Mo, 30.11.")
        lang = "en"
        assertEquals(":date: Mon, Nov 30", InfoActions.date(1).overlay)
    }

    private fun weather(ageMs: Long, vararg days: WeatherDay) =
        WeatherInfo(now - ageMs, tempNow = 12, wmoNow = 2, days = days.toList())

    @Test
    fun weatherToday() {
        clock.st = clock.st!!.copy(weather = weather(10 * 60_000, WeatherDay(14, 4, 61, 30), WeatherDay(9, -2, 3, 70)))
        assertAnswer(
            InfoActions.weather(0),
            Utterance.Weather(0, 12, 14, 4, WeatherCondition.RAIN, true), ":rain: 12° · Regen\n↑14° ↓4°", OverlayKind.INFO,
        )
        assertFalse("fresh data: no refresh", "refresh" in clock.calls)
    }

    @Test
    fun weatherTomorrowHasNoCurrentTemperature() {
        clock.st = clock.st!!.copy(weather = weather(0, WeatherDay(14, 4, 0, 0), WeatherDay(9, -2, 3, 70)))
        assertEquals(Utterance.Weather(1, null, 9, -2, WeatherCondition.CLOUDY, true), InfoActions.weather(1).say)
        clock.st = clock.st!!.copy(weather = weather(0, WeatherDay(14, 4, 0, 0), WeatherDay(9, -2, 1, 20)))
        assertEquals(Utterance.Weather(1, null, 9, -2, WeatherCondition.MAINLY_CLEAR, false), InfoActions.weather(1).say)
    }

    @Test
    fun weatherStaleIsRefreshedFirst() {
        clock.st = clock.st!!.copy(weather = weather(2 * 3600_000L, WeatherDay(14, 4, 0, 0)))
        clock.afterRefresh = weather(0, WeatherDay(15, 5, 3, 10))
        assertEquals(Utterance.Weather(0, 12, 15, 5, WeatherCondition.CLOUDY, false), InfoActions.weather(0).say)
        assertTrue("refresh" in clock.calls)
    }

    @Test
    fun weatherStaleRefreshFails() {
        clock.st = clock.st!!.copy(weather = weather(2 * 3600_000L, WeatherDay(14, 4, 0, 0)))
        assertEquals("2 h old: still used", 12, (InfoActions.weather(0).say as Utterance.Weather).tempNow)
        clock.st = clock.st!!.copy(weather = weather(4 * 3600_000L, WeatherDay(14, 4, 0, 0)))
        assertNull("4 h old: no current temperature", (InfoActions.weather(0).say as Utterance.Weather).tempNow)
        clock.st = clock.st!!.copy(weather = weather(13 * 3600_000L, WeatherDay(14, 4, 0, 0)))
        assertEquals(Utterance.Error(ErrorKind.NO_WEATHER), InfoActions.weather(0).say)
    }

    @Test
    fun weatherMissing() {
        clock.st = clock.st!!.copy(weather = weather(0, WeatherDay(14, 4, 0, 0)))
        val r = InfoActions.weather(1)
        assertEquals("no tomorrow in the data", Utterance.Error(ErrorKind.NO_WEATHER), r.say)
        assertFalse(r.ok)
        assertEquals(ResumePolicy.RESUME, r.resume)
        assertEquals(Utterance.Error(ErrorKind.NO_WEATHER), InfoActions.weather(2).say)
        clock.st = null
        assertEquals(Utterance.Error(ErrorKind.NO_WEATHER), InfoActions.weather(0).say)
    }

    @Test
    fun unknownDayCodeFallsBackToCurrent() {
        clock.st = clock.st!!.copy(weather = weather(0, WeatherDay(14, 4, -1, null)))
        assertEquals(WeatherCondition.PARTLY_CLOUDY, (InfoActions.weather(0).say as Utterance.Weather).condition)
    }

    // ------------------------------------------------------- via executor --

    private class FakeMain : MainThread {
        override fun isCurrent() = true
        override fun post(r: Runnable) = r.run()
        override fun postDelayed(r: Runnable, ms: Long) {}
        override fun remove(r: Runnable) {}
    }

    @Test
    fun registeredHandlersAnswerThroughTheExecutor() {
        val oldMain = CommandExecutor.main
        CommandExecutor.main = FakeMain()
        try {
            CommandExecutor.reset()
            ClockActions.registerAll(CommandExecutor)
            InfoActions.registerAll(CommandExecutor)
            val got = mutableListOf<CommandResult>()
            val ctx = ContextWrapper(null)
            CommandExecutor.run(ctx, Action.Timer(90), CommandContext("timer", source = "command")) { got += it }
            CommandExecutor.run(ctx, Action.TimeQuery, CommandContext("zeit", source = "command")) { got += it }
            CommandExecutor.run(ctx, Action.WeatherQuery(0), CommandContext("wetter", source = "command")) { got += it }
            assertEquals(
                listOf(Utterance.TimerSet(90), Utterance.TimeNow(22, 0), Utterance.Error(ErrorKind.NO_WEATHER)),
                got.map { it.say },
            )
            assertEquals(":timer: Timer · 1:30", got[0].overlay)
        } finally {
            CommandExecutor.main = oldMain
        }
    }
}
