package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.ActionHandler
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.command.ResumePolicy
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import android.util.Log
import java.time.ZoneId
import java.util.concurrent.Executors

/** Time, zone, language and the worker threads of the clock handlers; JVM tests replace them. */
internal object ClockEnv {
    @Volatile var now: () -> Long = { System.currentTimeMillis() }
    @Volatile var zone: () -> ZoneId = { ZoneId.systemDefault() }
    /** Command language ("de" / "en") for the overlay texts. */
    @Volatile var lang: () -> String = { VoiceCommands.parser.lang }
    private val worker by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "clock-actions").apply { isDaemon = true } }
    }
    private val slowWorker by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "clock-weather").apply { isDaemon = true } }
    }
    /** Clock calls are IPC: off the main thread, one after the other. */
    @Volatile var io: (() -> Unit) -> Unit = { task -> worker.execute(task) }
    /** Calls that may wait for the network (weather), so timers and alarms never queue behind them. */
    @Volatile var slowIo: (() -> Unit) -> Unit = { task -> slowWorker.execute(task) }

    /** Handler that computes its answer on [io] (or [slowIo]); a crash answers Error(GENERIC). */
    fun handler(slow: Boolean = false, answer: (Action) -> CommandResult) = ActionHandler { _, action, _, done ->
        (if (slow) slowIo else io) {
            val r = try {
                answer(action)
            } catch (e: Exception) {
                Log.e(Constants.TAG, "$action failed", e)
                CommandResult(say = Utterance.Error(ErrorKind.GENERIC), ok = false)
            }
            done(r)
        }
    }
}

/**
 * Timer and alarm actions, run by the Spot Clock through [Clock.client]. Every answer lets paused
 * music play again afterwards (RESUME) and shows a card on the clock (":timer: Timer · 10:00",
 * ":alarm: Wecker · 06:30 Mo–Fr"; the clock draws the icon of the token). While something rings the executor handles stop and snooze itself; the
 * Snooze handler here only runs when nothing rings.
 */
object ClockActions {
    fun registerAll(ex: CommandExecutor) {
        ex.register(Action.Timer::class, ClockEnv.handler { timer((it as Action.Timer).seconds) })
        ex.register(Action.TimerCancel::class, ClockEnv.handler { timerCancel() })
        ex.register(Action.TimerQuery::class, ClockEnv.handler { timerQuery() })
        ex.register(Action.Alarm::class, ClockEnv.handler { alarm(it as Action.Alarm) })
        ex.register(Action.AlarmCancel::class, ClockEnv.handler { alarmCancel() })
        ex.register(Action.AlarmQuery::class, ClockEnv.handler { alarmQuery() })
        ex.register(Action.Snooze::class, ClockEnv.handler { snooze(it as Action.Snooze) })
    }

    private fun ok(say: Utterance, overlay: String?, kind: OverlayKind = OverlayKind.OK) =
        CommandResult(say = say, resume = ResumePolicy.RESUME, overlay = overlay, overlayKind = kind)

    private fun failed(say: Utterance) = CommandResult(say = say, resume = ResumePolicy.RESUME, ok = false)

    private val clockMissing get() = failed(Utterance.Error(ErrorKind.CLOCK_MISSING))

    /** Snooze kind of a snoozed timer (ClockApi snooze_kind). */
    private const val SNOOZE_TIMER = "timer"

    /** A snoozed timer rings again after [now]: it counts as a running timer. */
    private fun ClockState.timerSnoozed(now: Long) = snoozeAtMs > now && snoozeKind == SNOOZE_TIMER

    /** A snoozed alarm rings again after [now]; a clock without snooze_kind only snoozed alarms. */
    private fun ClockState.alarmSnoozed(now: Long) = snoozeAtMs > now && snoozeKind != SNOOZE_TIMER

    /** When the timer rings next: its end, or the end of its snooze; 0 = no timer. */
    private fun ClockState.timerRingsAt(now: Long) = when {
        timerEndMs > now -> timerEndMs
        timerSnoozed(now) -> snoozeAtMs
        else -> 0L
    }

    internal fun timer(seconds: Long): CommandResult {
        if (seconds <= 0) return failed(Utterance.NotUnderstood)
        if (!Clock.client.setTimer(seconds)) return clockMissing
        return ok(Utterance.TimerSet(seconds), ClockMath.timerOverlay(seconds))
    }

    /** Also ends a snoozed timer (the clock's timer_cancel does both). */
    internal fun timerCancel(): CommandResult {
        val c = Clock.client
        val st = c.state()
        if (st != null && st.timerRingsAt(ClockEnv.now()) == 0L) {
            return ok(Utterance.NoTimer, ClockMath.noTimerOverlay(ClockEnv.lang()), OverlayKind.INFO)
        }
        if (!c.cancelTimer()) return clockMissing
        return ok(Utterance.TimerCancelled, ClockMath.timerOffOverlay(ClockEnv.lang()))
    }

    /** A snoozed timer: the time until it rings again. */
    internal fun timerQuery(): CommandResult {
        val st = Clock.client.state() ?: return clockMissing
        val now = ClockEnv.now()
        val left = ClockMath.remainingSeconds(st.timerRingsAt(now), now)
        if (left <= 0) return ok(Utterance.NoTimer, ClockMath.noTimerOverlay(ClockEnv.lang()), OverlayKind.INFO)
        return ok(Utterance.TimerRemaining(left), ClockMath.timerOverlay(left), OverlayKind.INFO)
    }

    internal fun alarm(a: Action.Alarm): CommandResult {
        val c = Clock.client
        if (!c.setAlarm(a.hour, a.minute, a.repeat)) return clockMissing
        val st = c.state()
        // Without the clock API the v1.0 clock rings once: say so instead of the days.
        val repeat = if (st == null) Repeat.ONCE else a.repeat and Repeat.DAILY
        if (st == null && a.repeat != Repeat.ONCE) Log.i(Constants.TAG, "old Spot Clock: alarm repeat ignored")
        val now = ClockEnv.now()
        val offset = ClockMath.alarmSetDayOffset(now, a.hour, a.minute, repeat, ClockEnv.zone(), st?.alarmAtMs ?: 0)
        return ok(
            Utterance.AlarmSet(a.hour, a.minute, repeat, offset),
            ClockMath.alarmOverlay(a.hour, a.minute, repeat, offset, ClockEnv.lang()),
        )
    }

    /** A snoozed timer is no alarm: the clock's alarm_cancel leaves it (see [timerCancel]). */
    internal fun alarmCancel(): CommandResult {
        val c = Clock.client
        val st = c.state()
        val now = ClockEnv.now()
        if (st != null && st.alarmAtMs <= now && !st.alarmSnoozed(now)) {
            return ok(Utterance.NoAlarm, ClockMath.noAlarmOverlay(ClockEnv.lang()), OverlayKind.INFO)
        }
        if (!c.cancelAlarm()) return clockMissing
        return ok(Utterance.AlarmCancelled, ClockMath.alarmOffOverlay(ClockEnv.lang()))
    }

    /**
     * The next alarm ring: a pending alarm snooze if it comes first (a snoozed timer does not
     * count), else the alarm. [Utterance.AlarmNext] dayOffset = days until it rings (0 today,
     * 1 tomorrow, more for repeating alarms).
     */
    internal fun alarmQuery(): CommandResult {
        val st = Clock.client.state() ?: return clockMissing
        val now = ClockEnv.now()
        val zone = ClockEnv.zone()
        val alarmAt = if (st.alarmHour >= 0 && st.alarmAtMs > now) st.alarmAtMs else 0L
        val snoozeAt = if (st.alarmSnoozed(now)) st.snoozeAtMs else 0L
        val lang = ClockEnv.lang()
        if (snoozeAt > 0 && (alarmAt == 0L || snoozeAt < alarmAt)) {
            val t = java.time.Instant.ofEpochMilli(snoozeAt).atZone(zone)
            val offset = ClockMath.dayOffset(now, snoozeAt, zone)
            return ok(
                Utterance.AlarmNext(t.hour, t.minute, Repeat.ONCE, offset),
                ClockMath.alarmOverlay(t.hour, t.minute, Repeat.ONCE, offset, lang), OverlayKind.INFO,
            )
        }
        if (alarmAt == 0L) return ok(Utterance.NoAlarm, ClockMath.noAlarmOverlay(lang), OverlayKind.INFO)
        val offset = ClockMath.dayOffset(now, alarmAt, zone)
        return ok(
            Utterance.AlarmNext(st.alarmHour, st.alarmMinute, st.alarmRepeat, offset),
            ClockMath.alarmOverlay(st.alarmHour, st.alarmMinute, st.alarmRepeat, offset, lang), OverlayKind.INFO,
        )
    }

    /** Only reached when nothing rings (the executor snoozes a ringing alarm itself). */
    internal fun snooze(a: Action.Snooze): CommandResult {
        val min = if (a.minutes > 0) a.minutes else CommandExecutor.DEFAULT_SNOOZE_MIN
        if (!Clock.client.snooze(min)) return failed(Utterance.NotUnderstood)
        return ok(Utterance.Snoozed(min), ClockMath.snoozeOverlay(min, ClockEnv.lang()))
    }
}
