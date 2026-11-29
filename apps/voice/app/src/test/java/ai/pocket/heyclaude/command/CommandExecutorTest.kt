package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockClient
import ai.pocket.heyclaude.clock.ClockState
import ai.pocket.heyclaude.clock.MediaOp
import ai.pocket.heyclaude.clock.OverlayKind
import ai.pocket.heyclaude.media.SpotifyPlayer
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import android.content.Context
import android.content.ContextWrapper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Registry, ringing precedence and the exactly-once answer of [CommandExecutor]. */
class CommandExecutorTest {

    /** Runs posts at once; delayed runnables wait for [fireDelayed]. */
    private class FakeMain : MainThread {
        val delayed = mutableListOf<Runnable>()
        /** The delay of every postDelayed, in order. */
        val delays = mutableListOf<Long>()
        override fun isCurrent() = true
        override fun post(r: Runnable) = r.run()
        override fun postDelayed(r: Runnable, ms: Long) {
            delayed += r
            delays += ms
        }
        override fun remove(r: Runnable) {
            delayed.remove(r)
        }
        fun fireDelayed() = delayed.toList().also { delayed.clear() }.forEach { it.run() }
    }

    private class FakeClock(var ringing: String? = null) : ClockClient {
        val calls = mutableListOf<String>()
        override fun state() = ClockState(0, 0, 0, 0, 0, 0, 0, ringing, null, null)
        override fun setTimer(seconds: Long) = true.also { calls += "setTimer($seconds)" }
        override fun cancelTimer() = true.also { calls += "cancelTimer" }
        override fun setAlarm(hour: Int, minute: Int, repeat: Int) = true.also { calls += "setAlarm" }
        override fun cancelAlarm() = true.also { calls += "cancelAlarm" }
        override fun stopRinging() = true.also { calls += "stopRinging" }
        override fun snooze(minutes: Int) = true.also { calls += "snooze($minutes)" }
        override fun overlay(text: String, kind: OverlayKind, ms: Int) {}
        override fun media(op: MediaOp, query: String?, focus: String?, uri: String?, pkg: String?) = false
    }

    private val ctx: Context = ContextWrapper(null)
    private val main = FakeMain()
    private val clock = FakeClock()
    private lateinit var oldMain: MainThread
    private lateinit var oldClock: ClockClient

    @Before
    fun setUp() {
        oldMain = CommandExecutor.main
        oldClock = Clock.client
        CommandExecutor.main = main
        Clock.client = clock
        CommandExecutor.reset()
    }

    @After
    fun tearDown() {
        CommandExecutor.main = oldMain
        Clock.client = oldClock
        CommandExecutor.reset()
    }

    private fun run(action: Action): List<CommandResult> {
        val got = mutableListOf<CommandResult>()
        CommandExecutor.run(ctx, action, CommandContext("test", source = "command")) { got += it }
        return got
    }

    @Test
    fun handlerIsFoundByActionClass() {
        val seen = mutableListOf<Action>()
        CommandExecutor.register(Action.Timer::class) { _, a, _, done ->
            seen += a
            done(CommandResult(say = Utterance.TimerSet((a as Action.Timer).seconds)))
        }
        CommandExecutor.register(Action.Pause::class) { _, a, _, done ->
            seen += a
            done(CommandResult())
        }
        assertEquals(listOf(CommandResult(say = Utterance.TimerSet(300))), run(Action.Timer(300)))
        assertEquals(1, run(Action.Pause).size)
        assertEquals(listOf(Action.Timer(300), Action.Pause), seen)
        assertTrue("answered: no timeout left", main.delayed.isEmpty())
    }

    @Test
    fun unknownActionIsNotSupported() {
        val got = run(Action.WeatherQuery(1))
        assertEquals(1, got.size)
        assertEquals(Utterance.Error(ErrorKind.NOT_SUPPORTED), got[0].say)
        assertFalse(got[0].ok)
    }

    @Test
    fun answerIsDeliveredExactlyOnce() {
        CommandExecutor.register(Action.Next::class) { _, _, _, done ->
            done(CommandResult())
            done(CommandResult(ok = false))
        }
        val got = run(Action.Next)
        main.fireDelayed()
        assertEquals(listOf(CommandResult()), got)
    }

    @Test
    fun silentHandlerTimesOut() {
        var late: ((CommandResult) -> Unit)? = null
        CommandExecutor.register(Action.Radio::class) { _, _, _, done -> late = done }
        val got = run(Action.Radio("swr3"))
        assertTrue(got.isEmpty())
        assertEquals(listOf(CommandExecutor.TIMEOUT_MS), main.delays)
        main.fireDelayed()                       // the 20 s guard
        late!!(CommandResult())                  // too late: ignored
        assertEquals(1, got.size)
        assertEquals(Utterance.Error(ErrorKind.GENERIC), got[0].say)
        assertEquals(ResumePolicy.RESUME, got[0].resume)
    }

    @Test
    fun handlerWithItsOwnTimeout() {
        var late: ((CommandResult) -> Unit)? = null
        var cancelled = 0
        val answer = CommandResult(say = Utterance.Error(ErrorKind.GENERIC), resume = ResumePolicy.KEEP_PAUSED, ok = false)
        CommandExecutor.register(Action.PlaySearch::class, ActionTimeout(35_000, answer) {
            cancelled++
            late!!(CommandResult(resume = ResumePolicy.KEEP_PAUSED, ok = false))   // the cancelled chain answers at once
        }) { _, _, _, done -> late = done }
        assertEquals(35_000L, CommandExecutor.timeoutMs(Action.PlaySearch::class))
        assertEquals(CommandExecutor.TIMEOUT_MS, CommandExecutor.timeoutMs(Action.Radio::class))
        val got = run(Action.PlaySearch("queen"))
        assertEquals(listOf(35_000L), main.delays)
        assertTrue(got.isEmpty())
        main.fireDelayed()
        assertEquals(1, cancelled)
        assertEquals("the guard's answer wins over the cancelled work's", listOf(answer), got)
        late!!(CommandResult())
        assertEquals(1, got.size)
    }

    @Test
    fun ownTimeoutIsNotUsedWhenTheHandlerAnswers() {
        var cancelled = 0
        CommandExecutor.register(Action.PlaySearch::class, ActionTimeout(35_000) { cancelled++ }) { _, _, _, done ->
            done(CommandResult(resume = ResumePolicy.NEW_PLAYBACK))
        }
        assertEquals(listOf(ResumePolicy.NEW_PLAYBACK), run(Action.PlaySearch("queen")).map { it.resume })
        assertTrue(main.delayed.isEmpty())
        assertEquals(0, cancelled)
    }

    @Test
    fun registeringAgainWithoutTimeoutRestoresTheDefault() {
        CommandExecutor.register(Action.Radio::class, ActionTimeout(5_000)) { _, _, _, _ -> }
        CommandExecutor.register(Action.Radio::class) { _, _, _, _ -> }
        assertEquals(CommandExecutor.TIMEOUT_MS, CommandExecutor.timeoutMs(Action.Radio::class))
    }

    @Test
    fun mediaGuardsOutlastTheirWork() {
        CommandExecutor.init(ctx)
        val play = CommandExecutor.timeoutMs(Action.PlaySearch::class)
        assertTrue(
            "radio lookup + Spotify chain must fit: $play ms",
            play >= RadioBrowser.BUDGET_MS + SpotifyPlayer.BUDGET_MS + 2_000,
        )
        assertEquals(CommandExecutor.TIMEOUT_MS, CommandExecutor.timeoutMs(Action.Timer::class))
    }

    @Test
    fun throwingHandlerAnswersGeneric() {
        CommandExecutor.register(Action.Play::class) { _, _, _, _ -> error("boom") }
        val got = run(Action.Play)
        assertEquals(listOf(Utterance.Error(ErrorKind.GENERIC)), got.map { it.say })
    }

    @Test
    fun ringingStopsBeforeAnyHandler() {
        var handled = 0
        for (type in listOf(Action.Pause::class, Action.TimerCancel::class, Action.AlarmCancel::class,
                Action.Nevermind::class, Action.RadioStop::class)) {
            CommandExecutor.register(type) { _, _, _, done -> handled++; done(CommandResult()) }
        }
        clock.ringing = "timer"
        for (a in listOf(Action.Pause, Action.TimerCancel, Action.AlarmCancel, Action.Nevermind, Action.RadioStop)) {
            val got = run(a)
            assertEquals("$a", listOf(CommandResult(resume = ResumePolicy.RESUME)), got)
            assertNull("$a is silent", got[0].say)
        }
        assertEquals(0, handled)
        assertEquals(List(5) { "stopRinging" }, clock.calls)
    }

    @Test
    fun snoozeWhileRinging() {
        clock.ringing = "alarm"
        assertEquals(Utterance.Snoozed(9), run(Action.Snooze()).single().say)
        assertEquals(Utterance.Snoozed(5), run(Action.Snooze(5)).single().say)
        assertEquals(listOf("snooze(9)", "snooze(5)"), clock.calls)
    }

    @Test
    fun otherActionsRunNormallyWhileRinging() {
        clock.ringing = "timer"
        var handled = false
        CommandExecutor.register(Action.Volume::class) { _, _, _, done -> handled = true; done(CommandResult()) }
        run(Action.Volume(2))
        assertTrue(handled)
        assertTrue(clock.calls.isEmpty())
    }

    @Test
    fun nothingRingsNormalPath() {
        CommandExecutor.register(Action.Pause::class) { _, _, _, done -> done(CommandResult(ok = false)) }
        assertEquals(listOf(CommandResult(ok = false)), run(Action.Pause))
        assertTrue(clock.calls.isEmpty())
    }

    @Test
    fun helpAndNevermindAreBuiltIn() {
        CommandExecutor.init(ctx)
        assertEquals(Utterance.Help, run(Action.Help).single().say)
        val never = run(Action.Nevermind).single()
        assertNull(never.say)
        assertNull(never.earcon)
        assertEquals(ResumePolicy.RESUME, never.resume)
    }
}
