package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import java.util.Calendar

/**
 * Timer and alarm actions, run by the Spot Clock through [Clock.client]. Results keep the music
 * paused (KEEP_PAUSED), as in v1.0. Interim: Snooze (when nothing rings), TimerQuery and
 * AlarmQuery are not supported yet.
 */
object ClockActions {
    fun registerAll(ex: CommandExecutor) {
        ex.register(Action.Timer::class) { _, a, _, done ->
            a as Action.Timer
            done(result(Clock.client.setTimer(a.seconds), Utterance.TimerSet(a.seconds)))
        }
        ex.register(Action.TimerCancel::class) { _, _, _, done ->
            done(result(Clock.client.cancelTimer(), Utterance.TimerCancelled))
        }
        ex.register(Action.Alarm::class) { _, a, _, done ->
            a as Action.Alarm
            val ok = Clock.client.setAlarm(a.hour, a.minute, a.repeat)
            done(result(ok, Utterance.AlarmSet(a.hour, a.minute, a.repeat, dayOffset(a))))
        }
        ex.register(Action.AlarmCancel::class) { _, _, _, done ->
            done(result(Clock.client.cancelAlarm(), Utterance.AlarmCancelled))
        }
        for (type in listOf(Action.Snooze::class, Action.TimerQuery::class, Action.AlarmQuery::class)) {
            ex.register(type) { _, _, _, done ->
                done(CommandResult(say = Utterance.Error(ErrorKind.NOT_SUPPORTED), ok = false))
            }
        }
    }

    private fun result(ok: Boolean, say: Utterance) =
        if (ok) CommandResult(say = say, resume = ResumePolicy.KEEP_PAUSED)
        else CommandResult(say = Utterance.Error(ErrorKind.CLOCK_MISSING), resume = ResumePolicy.KEEP_PAUSED, ok = false)

    /** One-off alarm: 0 if the time is still ahead today, else 1 (same rule as the clock). */
    private fun dayOffset(a: Action.Alarm): Int {
        if (a.repeat != Repeat.ONCE) return 0
        val c = Calendar.getInstance()
        val now = c.timeInMillis
        c.set(Calendar.HOUR_OF_DAY, a.hour)
        c.set(Calendar.MINUTE, a.minute)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return if (c.timeInMillis <= now) 1 else 0
    }
}
