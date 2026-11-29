package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Evt
import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockActions
import ai.pocket.heyclaude.clock.ClockEvents
import ai.pocket.heyclaude.clock.InfoActions
import ai.pocket.heyclaude.clock.OverlayKind
import ai.pocket.heyclaude.media.MediaActions
import ai.pocket.heyclaude.speech.Earcon
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.reflect.KClass

/** Where a command came from: voice (after the word), heard (HEARD hook), command (COMMAND hook). */
data class CommandContext(val heard: String, val alternatives: List<String> = emptyList(), val source: String = "voice")

/** What happens to music that the capture paused, after the answer was given. */
enum class ResumePolicy {
    /** Play again if we paused it. */
    RESUME,
    /** Leave it paused. */
    KEEP_PAUSED,
    /** The command started playback itself: nothing to do. */
    NEW_PLAYBACK,
}

/** A handler's answer: [say] is spoken, otherwise [earcon] plays; [overlay] shows on the clock. */
data class CommandResult(
    val say: Utterance? = null,
    val earcon: Earcon? = null,
    val resume: ResumePolicy = ResumePolicy.RESUME,
    val overlay: String? = null,
    val overlayKind: OverlayKind = OverlayKind.OK,
    val ok: Boolean = true,
)

/** Runs one action; must call [done] exactly once, from any thread. */
fun interface ActionHandler {
    fun handle(ctx: Context, action: Action, cc: CommandContext, done: (CommandResult) -> Unit)
}

/**
 * A handler's own guard instead of [CommandExecutor.TIMEOUT_MS] (e.g. a Spotify start that may
 * take longer). When [ms] pass without an answer, [cancel] stops the handler's work (main
 * thread; its late answer is dropped) and [answer] is given.
 */
class ActionTimeout(
    val ms: Long,
    val answer: CommandResult = CommandExecutor.TIMEOUT_ANSWER,
    val cancel: () -> Unit = {},
)

/** Main-thread access; JVM tests replace it. */
internal interface MainThread {
    fun isCurrent(): Boolean
    fun post(r: Runnable)
    fun postDelayed(r: Runnable, ms: Long)
    fun remove(r: Runnable)
}

private object AndroidMainThread : MainThread {
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    override fun isCurrent() = Looper.myLooper() == Looper.getMainLooper()
    override fun post(r: Runnable) {
        handler.post(r)
    }
    override fun postDelayed(r: Runnable, ms: Long) {
        handler.postDelayed(r, ms)
    }
    override fun remove(r: Runnable) {
        handler.removeCallbacks(r)
    }
}

/**
 * Runs [Action]s through handlers registered per action class. While a timer or alarm rings,
 * Pause / TimerCancel / AlarmCancel / Nevermind / RadioStop stop the ringing and Snooze snoozes,
 * before any handler sees them. Unknown actions answer Error(NOT_SUPPORTED); a handler that does
 * not answer within [TIMEOUT_MS] (or its own [ActionTimeout]) answers Error(GENERIC).
 */
object CommandExecutor {
    const val TIMEOUT_MS = 20_000L
    const val DEFAULT_SNOOZE_MIN = 9
    /** The answer when a handler stays silent too long (unless its [ActionTimeout] says otherwise). */
    val TIMEOUT_ANSWER = CommandResult(say = Utterance.Error(ErrorKind.GENERIC), ok = false)

    private val handlers = ConcurrentHashMap<KClass<out Action>, ActionHandler>()
    private val timeouts = ConcurrentHashMap<KClass<out Action>, ActionTimeout>()
    @Volatile private var initialized = false
    internal var main: MainThread = AndroidMainThread

    private val STOPS_RINGING: Set<KClass<out Action>> = setOf(
        Action.Pause::class, Action.TimerCancel::class, Action.AlarmCancel::class,
        Action.Nevermind::class, Action.RadioStop::class,
    )

    /** Registers [h] for [type] with the default guard of [TIMEOUT_MS]. */
    fun register(type: KClass<out Action>, h: ActionHandler) = put(type, h, null)

    /** Registers [h] for [type] with its own guard [timeout]. */
    fun register(type: KClass<out Action>, timeout: ActionTimeout, h: ActionHandler) = put(type, h, timeout)

    /** The guard of [type]: its [ActionTimeout], else [TIMEOUT_MS]. */
    fun timeoutMs(type: KClass<out Action>): Long = timeouts[type]?.ms ?: TIMEOUT_MS

    private fun put(type: KClass<out Action>, h: ActionHandler, timeout: ActionTimeout?) {
        if (timeout != null) timeouts[type] = timeout else timeouts.remove(type)
        if (handlers.put(type, h) != null) Log.w(Constants.TAG, "Handler for ${type.simpleName} replaced")
    }

    /** Registers every handler once (clock, info, media; Help and Nevermind are the executor's). */
    @Synchronized
    fun init(ctx: Context) {
        if (initialized) return
        initialized = true
        ClockActions.registerAll(this)
        InfoActions.registerAll(this)
        MediaActions.registerAll(this)
        register(Action.Help::class) { _, _, _, done -> done(CommandResult(say = Utterance.Help)) }
        register(Action.Nevermind::class) { _, _, _, done -> done(CommandResult()) }
    }

    /** Call on the main thread; [done] runs exactly once, on the main thread. */
    fun run(ctx: Context, action: Action, cc: CommandContext, done: (CommandResult) -> Unit) {
        val started = System.nanoTime()
        val once = AtomicBoolean(false)
        val timeout = arrayOfNulls<Runnable>(1)
        val deliver: (CommandResult) -> Unit = { r ->
            val d = Runnable {
                Evt.log(
                    "result", "action" to action.toString(), "ok" to r.ok, "say" to r.say?.toString(),
                    "earcon" to r.earcon?.name, "resume" to r.resume.name,
                    "ms" to (System.nanoTime() - started) / 1_000_000,
                )
                done(r)
            }
            if (main.isCurrent()) d.run() else main.post(d)
        }
        val finish: (CommandResult) -> Unit = { r ->
            if (once.compareAndSet(false, true)) {
                timeout[0]?.let { main.remove(it) }
                deliver(r)
            } else {
                Log.w(Constants.TAG, "$action answered more than once (or after the timeout)")
            }
        }
        val guard = timeouts[action::class]
        val limitMs = guard?.ms ?: TIMEOUT_MS
        timeout[0] = Runnable {
            if (!once.compareAndSet(false, true)) return@Runnable
            Log.w(Constants.TAG, "$action: no answer within ${limitMs / 1000} s")
            // Stop the work first; an answer it gives while stopping comes too late and is dropped.
            try {
                guard?.cancel?.invoke()
            } catch (e: Exception) {
                Log.w(Constants.TAG, "$action: cancel after the timeout failed", e)
            }
            deliver(guard?.answer ?: TIMEOUT_ANSWER)
        }.also { main.postDelayed(it, limitMs) }

        val ringing = ringing()
        Evt.log("action", "action" to action.toString(), "source" to cc.source, "ringing" to ringing)
        if (ringing != null) {
            if (action::class in STOPS_RINGING) {
                Log.i(Constants.TAG, "$action while the $ringing rings -> stop ringing")
                finish(
                    if (Clock.client.stopRinging()) CommandResult()
                    else CommandResult(say = Utterance.Error(ErrorKind.CLOCK_MISSING), ok = false),
                )
                return
            }
            if (action is Action.Snooze) {
                val min = if (action.minutes > 0) action.minutes else DEFAULT_SNOOZE_MIN
                finish(
                    if (Clock.client.snooze(min)) CommandResult(say = Utterance.Snoozed(min))
                    else CommandResult(say = Utterance.Error(ErrorKind.CLOCK_MISSING), ok = false),
                )
                return
            }
        }
        val h = handlers[action::class]
        if (h == null) {
            finish(CommandResult(say = Utterance.Error(ErrorKind.NOT_SUPPORTED), ok = false))
            return
        }
        try {
            h.handle(ctx, action, cc, finish)
        } catch (e: Throwable) {
            Log.e(Constants.TAG, "$action failed", e)
            finish(CommandResult(say = Utterance.Error(ErrorKind.GENERIC), ok = false))
        }
    }

    private fun ringing(): String? {
        val fromState = try {
            Clock.client.state()?.ringing
        } catch (e: Exception) {
            Log.w(Constants.TAG, "clock state failed", e)
            null
        }
        return (fromState ?: ClockEvents.ringing)?.takeIf { it.isNotEmpty() }
    }

    /** Tests: forget every handler. */
    internal fun reset() {
        handlers.clear()
        timeouts.clear()
        initialized = false
    }
}
