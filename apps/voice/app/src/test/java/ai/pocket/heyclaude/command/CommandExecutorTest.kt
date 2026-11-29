package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockClient
import ai.pocket.heyclaude.clock.ClockState
import ai.pocket.heyclaude.clock.MediaOp
import ai.pocket.heyclaude.clock.OverlayKind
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
        override fun isCurrent() = true
        override fun post(r: Runnable) = r.run()
        override fun postDelayed(r: Runnable, ms: Long) {
            delayed += r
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
        main.fireDelayed()                       // the 20 s guard
        late!!(CommandResult())                  // too late: ignored
        assertEquals(1, got.size)
        assertEquals(Utterance.Error(ErrorKind.GENERIC), got[0].say)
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
