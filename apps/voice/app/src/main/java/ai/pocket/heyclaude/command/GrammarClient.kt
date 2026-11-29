package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * The main-process side of the grammar second pass ([VoskRecognizer.recognize]): the decode runs
 * in [GrammarService] (process ":grammar"), because openfst's lookahead composition in
 * libvosk.so now and then segfaults on the Spot, and a native crash there must not end the
 * wake-word service. Bound once the main model is loaded ([prewarm], from
 * [VoskRecognizer.preload]); [decode] blocks the recognizer thread for at most its timeout and
 * returns null when the helper is not bound, has no model loaded yet, times out or crashes -
 * then the first pass is kept. After a crash it binds again by itself after a short delay.
 * The PCM goes over Binder only (memory), never to disk. One INFO line per [decode].
 */
object GrammarClient {
    /** Longest wait for the helper's answer; the first pass is kept after it. */
    const val DEFAULT_TIMEOUT_MS = 2_500L

    @Volatile private var app: Context? = null

    private val handlerLazy = lazy {
        val thread = HandlerThread("grammar-client").apply { start() }
        Handler(thread.looper) { msg -> onReply(msg); true }
    }
    /** Replies and rebind timers; its thread starts with the first [prewarm]. */
    private val handler: Handler by handlerLazy
    private val replies: Messenger by lazy { Messenger(handler) }
    private val scheduleToken = Any()

    private val core = GrammarCore(Link) { Log.i(Constants.TAG, it) }

    /** Binds the helper (if needed) and has it load the model of [lang] before the first request. */
    fun prewarm(ctx: Context, lang: String) {
        app = ctx.applicationContext
        core.prewarm(lang)
    }

    /** [pcm] (16 kHz mono) decoded with [grammar] in the helper, or null (first pass kept). */
    fun decode(lang: String, grammar: String, pcm: ShortArray, timeoutMs: Long = DEFAULT_TIMEOUT_MS): String? =
        core.decode(lang, grammar, pcm, timeoutMs)

    /** Drops the binding (WakeWordService.onDestroy, no model): the helper releases its model and ends. */
    fun unbind() = core.unbind()

    private fun onReply(msg: Message) {
        val m = GrammarProtocol.readFromHelper(msg.what, BundleFields(msg.data)) ?: return
        core.onMessage(m)
    }

    /** bindService / Messenger behind [GrammarLink]. */
    private object Link : GrammarLink {
        @Volatile private var current: Conn? = null

        override fun bind(gen: Int): Boolean {
            val ctx = app ?: return false
            val c = Conn(gen)
            current = c
            val ok = try {
                ctx.bindService(Intent(ctx, GrammarService::class.java), c, Context.BIND_AUTO_CREATE)
            } catch (e: SecurityException) {
                Log.w(Constants.TAG, "Grammar helper: bindService failed", e)
                false
            }
            if (!ok) {
                current = null
                unbindQuietly(ctx, c)
            }
            return ok
        }

        override fun unbind() {
            val c = current ?: return
            current = null
            app?.let { unbindQuietly(it, c) }
        }

        override fun send(m: ToHelper): Boolean {
            val target = current?.messenger ?: return false
            val msg = Message.obtain(null, GrammarProtocol.what(m))
            msg.data = Bundle().also { GrammarProtocol.write(m, BundleFields(it)) }
            msg.replyTo = replies
            return try {
                target.send(msg)
                true
            } catch (e: RemoteException) {
                false
            }
        }

        override fun schedule(delayMs: Long, task: () -> Unit) {
            handler.postAtTime({ task() }, scheduleToken, SystemClock.uptimeMillis() + delayMs)
        }

        override fun cancelScheduled() {
            if (handlerLazy.isInitialized()) handler.removeCallbacksAndMessages(scheduleToken)
        }

        private fun unbindQuietly(ctx: Context, c: ServiceConnection) {
            try {
                ctx.unbindService(c)
            } catch (_: IllegalArgumentException) {
                // not bound
            }
        }
    }

    /** One binding; its callbacks carry [gen] so the core can ignore those of an older binding. */
    private class Conn(val gen: Int) : ServiceConnection {
        @Volatile var messenger: Messenger? = null

        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) {
                core.onDied(gen, "no binder")
                return
            }
            try {
                binder.linkToDeath({
                    messenger = null
                    core.onDied(gen, "process died")
                }, 0)
            } catch (e: RemoteException) {
                core.onDied(gen, "died while connecting")
                return
            }
            messenger = Messenger(binder)
            core.onConnected(gen)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            messenger = null
            core.onDied(gen, "disconnected")
        }

        override fun onBindingDied(name: ComponentName?) {
            messenger = null
            core.onDied(gen, "binding died")
        }

        override fun onNullBinding(name: ComponentName?) {
            core.onDied(gen, "null binding")
        }
    }
}

/** Bundle access behind [Fields], so that [GrammarProtocol] stays pure. */
internal class BundleFields(private val b: Bundle) : Fields {
    override fun putInt(key: String, value: Int) = b.putInt(key, value)
    override fun putLong(key: String, value: Long) = b.putLong(key, value)
    override fun putString(key: String, value: String) = b.putString(key, value)
    override fun putBoolean(key: String, value: Boolean) = b.putBoolean(key, value)
    override fun putBytes(key: String, value: ByteArray) = b.putByteArray(key, value)
    override fun int(key: String): Int? = if (b.containsKey(key)) b.getInt(key) else null
    override fun long(key: String): Long? = if (b.containsKey(key)) b.getLong(key) else null
    override fun string(key: String): String? = b.getString(key)
    override fun boolean(key: String): Boolean? = if (b.containsKey(key)) b.getBoolean(key) else null
    override fun bytes(key: String): ByteArray? = b.getByteArray(key)
}

// ------------------------------------------------------------------ pure parts (JVM tests)

/** Typed key/value access: a Bundle on the device ([BundleFields]), a map in tests. */
internal interface Fields {
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putString(key: String, value: String)
    fun putBoolean(key: String, value: Boolean)
    fun putBytes(key: String, value: ByteArray)
    fun int(key: String): Int?
    fun long(key: String): Long?
    fun string(key: String): String?
    fun boolean(key: String): Boolean?
    fun bytes(key: String): ByteArray?
}

/** Main process -> helper. */
internal sealed class ToHelper {
    /** Load (and keep) the model of [lang]; a model of another language is released first. */
    data class Load(val lang: String) : ToHelper()

    /** Decode [pcm] (16-bit little-endian, 16 kHz mono) with [grammar] (Vosk grammar JSON). */
    class Decode(val id: Int, val lang: String, val grammar: String, val pcm: ByteArray) : ToHelper()
}

/** Helper -> main process. */
internal sealed class FromHelper {
    /** The model of [lang] is loaded ([ok]) or could not be loaded. */
    data class Loaded(val lang: String, val ok: Boolean) : FromHelper()

    /** Answer to [ToHelper.Decode] [id]; [text] only with [GrammarStatus.OK]. */
    data class Result(
        val id: Int,
        val status: GrammarStatus,
        val text: String = "",
        val decodeMs: Long = 0,
    ) : FromHelper()

    /** Idle for [GrammarService.IDLE_MS]: the model is released, the client should unbind. */
    object Idle : FromHelper()
}

internal enum class GrammarStatus {
    OK,
    /** No model of the request's language loaded (yet); the helper starts loading it. */
    NOT_READY,
    /** A decode is still running (one at a time). */
    BUSY,
    /** The decode threw (bad grammar, Vosk error). */
    ERROR,
    BAD_REQUEST,
}

/** Message codes, bundle keys and the PCM encoding of the grammar helper. */
internal object GrammarProtocol {
    const val MSG_LOAD = 1
    const val MSG_DECODE = 2
    const val MSG_LOADED = 101
    const val MSG_RESULT = 102
    const val MSG_IDLE = 103

    const val RATE = 16_000

    /**
     * Largest PCM a request may carry: the grammar pass skips audio over
     * [GrammarPass.MAX_AUDIO_MS], plus one second of slack. 7 s = 224 KB, inside Binder's limit
     * for one-way calls (half of the 1 MB transaction buffer).
     */
    val MAX_PCM_BYTES: Int = ((GrammarPass.MAX_AUDIO_MS + 1_000L) * RATE / 1000L * 2L).toInt()

    private const val K_ID = "id"
    private const val K_LANG = "lang"
    private const val K_GRAMMAR = "grammar"
    private const val K_PCM = "pcm"
    private const val K_OK = "ok"
    private const val K_STATUS = "status"
    private const val K_TEXT = "text"
    private const val K_MS = "ms"

    /** A language code; it becomes part of a folder name ([VoskRecognizer.modelDir]). */
    private val LANG = Regex("[a-z]{2,3}")

    fun validLang(lang: String): Boolean = LANG.matches(lang)

    fun what(m: ToHelper): Int = when (m) {
        is ToHelper.Load -> MSG_LOAD
        is ToHelper.Decode -> MSG_DECODE
    }

    fun what(m: FromHelper): Int = when (m) {
        is FromHelper.Loaded -> MSG_LOADED
        is FromHelper.Result -> MSG_RESULT
        FromHelper.Idle -> MSG_IDLE
    }

    fun write(m: ToHelper, f: Fields) {
        when (m) {
            is ToHelper.Load -> f.putString(K_LANG, m.lang)
            is ToHelper.Decode -> {
                f.putInt(K_ID, m.id)
                f.putString(K_LANG, m.lang)
                f.putString(K_GRAMMAR, m.grammar)
                f.putBytes(K_PCM, m.pcm)
            }
        }
    }

    fun write(m: FromHelper, f: Fields) {
        when (m) {
            is FromHelper.Loaded -> {
                f.putString(K_LANG, m.lang)
                f.putBoolean(K_OK, m.ok)
            }
            is FromHelper.Result -> {
                f.putInt(K_ID, m.id)
                f.putString(K_STATUS, m.status.name)
                f.putString(K_TEXT, m.text)
                f.putLong(K_MS, m.decodeMs)
            }
            FromHelper.Idle -> Unit
        }
    }

    /** A message for the helper, or null when [what] is unknown or a field is missing / invalid. */
    fun readToHelper(what: Int, f: Fields): ToHelper? = when (what) {
        MSG_LOAD -> f.string(K_LANG)?.takeIf { validLang(it) }?.let { ToHelper.Load(it) }
        MSG_DECODE -> readDecode(f)
        else -> null
    }

    /** The request id of a decode message, also when the rest of it is unusable (for the BAD_REQUEST answer). */
    fun requestId(f: Fields): Int = f.int(K_ID) ?: -1

    private fun readDecode(f: Fields): ToHelper.Decode? {
        val id = f.int(K_ID) ?: return null
        val lang = f.string(K_LANG)?.takeIf { validLang(it) } ?: return null
        val grammar = f.string(K_GRAMMAR)?.takeIf { it.isNotBlank() } ?: return null
        val pcm = f.bytes(K_PCM) ?: return null
        if (pcm.isEmpty() || pcm.size % 2 != 0 || pcm.size > MAX_PCM_BYTES) return null
        return ToHelper.Decode(id, lang, grammar, pcm)
    }

    /** A message from the helper, or null when [what] is unknown or a field is missing. */
    fun readFromHelper(what: Int, f: Fields): FromHelper? = when (what) {
        MSG_LOADED -> {
            val lang = f.string(K_LANG)
            val ok = f.boolean(K_OK)
            if (lang == null || ok == null) null else FromHelper.Loaded(lang, ok)
        }
        MSG_RESULT -> {
            val id = f.int(K_ID)
            val status = f.string(K_STATUS)?.let { s -> GrammarStatus.entries.firstOrNull { it.name == s } }
            if (id == null || status == null) {
                null
            } else {
                FromHelper.Result(id, status, f.string(K_TEXT).orEmpty(), f.long(K_MS) ?: 0L)
            }
        }
        MSG_IDLE -> FromHelper.Idle
        else -> null
    }

    /** The first [n] samples as 16-bit little-endian bytes (Vosk's PCM layout). */
    fun toBytes(pcm: ShortArray, n: Int = pcm.size): ByteArray {
        val out = ByteArray(n * 2)
        for (i in 0 until n) {
            val s = pcm[i].toInt()
            out[2 * i] = s.toByte()
            out[2 * i + 1] = (s shr 8).toByte()
        }
        return out
    }

    /** 16-bit little-endian bytes -> samples (an odd last byte is dropped). */
    fun toShorts(bytes: ByteArray): ShortArray {
        val out = ShortArray(bytes.size / 2)
        for (i in out.indices) {
            out[i] = ((bytes[2 * i].toInt() and 0xff) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
        }
        return out
    }

    /** Hands [pcm] to [fn] in pieces copied into [chunk], with the number of valid samples; zeroes [chunk] after. */
    fun forEachChunk(pcm: ShortArray, chunk: ShortArray, fn: (ShortArray, Int) -> Unit) {
        var i = 0
        while (i < pcm.size) {
            val n = minOf(chunk.size, pcm.size - i)
            System.arraycopy(pcm, i, chunk, 0, n)
            fn(chunk, n)
            i += n
        }
        chunk.fill(0)
    }

    /** The texts of the grammar recognizer's results, empty ones left out, joined by spaces. */
    fun join(parts: List<String>): String = parts.filter { it.isNotEmpty() }.joinToString(" ")
}

/** How one request to the helper ended ([GrammarExchange.call]). */
internal sealed class Outcome {
    data class Reply(val result: FromHelper.Result) : Outcome()
    object Timeout : Outcome()
    object Died : Outcome()
    object NotSent : Outcome()
    object Closed : Outcome()
    object Interrupted : Outcome()
}

/**
 * One request at a time: [call] sends it and waits on a latch until [onResult] brings the answer
 * with the same id, [fail] ends it (helper died, unbound) or the timeout passes. Answers to an
 * earlier request that timed out are ignored.
 */
internal class GrammarExchange {
    private class Pending(val id: Int) {
        val done = CountDownLatch(1)
        @Volatile var outcome: Outcome? = null

        fun complete(o: Outcome) {
            synchronized(this) {
                if (outcome != null) return
                outcome = o
            }
            done.countDown()
        }
    }

    private val ids = AtomicInteger()
    private val pending = AtomicReference<Pending?>()

    /** [send] gets the request id and returns false when nothing was sent. */
    fun call(timeoutMs: Long, send: (Int) -> Boolean): Outcome {
        val p = Pending(ids.incrementAndGet())
        pending.set(p)
        try {
            if (!send(p.id)) {
                p.complete(Outcome.NotSent)
                return p.outcome ?: Outcome.NotSent
            }
            try {
                if (!p.done.await(timeoutMs, TimeUnit.MILLISECONDS)) p.complete(Outcome.Timeout)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                p.complete(Outcome.Interrupted)
            }
            return p.outcome ?: Outcome.Timeout
        } finally {
            pending.compareAndSet(p, null)
        }
    }

    /** A request is waiting for its answer. */
    val waiting: Boolean get() = pending.get() != null

    fun onResult(r: FromHelper.Result) {
        val p = pending.get() ?: return
        if (p.id == r.id) p.complete(Outcome.Reply(r))
    }

    /** Ends the waiting request (if any) with [o]. */
    fun fail(o: Outcome) {
        pending.get()?.complete(o)
    }
}

/** What [GrammarCore] needs from Android; a fake in tests. */
internal interface GrammarLink {
    /** Binds the helper; [GrammarCore.onConnected] / [GrammarCore.onDied] follow with [gen]. False: refused. */
    fun bind(gen: Int): Boolean

    fun unbind()

    /** False when the helper is not connected or gone. */
    fun send(m: ToHelper): Boolean

    fun schedule(delayMs: Long, task: () -> Unit)

    fun cancelScheduled()
}

/**
 * The client's state machine, pure so the timeout / crash handling is covered by JVM tests:
 * bound -> connected -> model of [lang] loaded ([FromHelper.Loaded]) -> requests. Anything
 * short of that makes [decode] return null at once (no waiting for a model load).
 */
internal class GrammarCore(private val link: GrammarLink, private val log: (String) -> Unit) {
    companion object {
        /** First rebind delay after the helper died; doubles per death without a successful load. */
        const val REBIND_MS = 1_000L
        const val MAX_REBIND_MS = 30_000L
        /** Deaths in a row (no successful load between) after which only a request binds again. */
        const val MAX_AUTO_REBINDS = 5

        fun rebindDelay(deaths: Int): Long =
            minOf(MAX_REBIND_MS, REBIND_MS shl (deaths - 1).coerceIn(0, 15))
    }

    private val lock = Any()
    private val exchange = GrammarExchange()

    /** Between [prewarm] and [unbind]. */
    private var wanted = false
    private var gen = 0
    private var bound = false
    private var connected = false
    /** Language the helper should hold. */
    private var lang: String? = null
    /** Language the helper reported loaded (null: none, or loading). */
    private var readyLang: String? = null
    /** Deaths since the last successful load. */
    private var deaths = 0
    /** Why the helper died while a request waited; that request's log line tells it. */
    @Volatile private var deathNote: String? = null

    fun prewarm(lang: String) {
        synchronized(lock) {
            wanted = true
            this.lang = lang
            when {
                !bound -> bindLocked()
                connected && readyLang != lang -> loadLocked(lang)
            }
        }
    }

    fun onConnected(gen: Int) {
        synchronized(lock) {
            if (gen != this.gen || !bound || connected) return
            connected = true
            lang?.let { loadLocked(it) }
        }
    }

    fun onDied(gen: Int, why: String) {
        synchronized(lock) {
            if (gen != this.gen || !bound) return
            dropLocked()
            deaths++
            var note = why
            if (wanted && deaths <= MAX_AUTO_REBINDS) {
                val delay = rebindDelay(deaths)
                note += ", binding again in $delay ms"
                link.schedule(delay) { rebind() }
            }
            if (exchange.waiting) deathNote = note else log("Grammar helper gone ($note)")
        }
        exchange.fail(Outcome.Died)
    }

    fun onMessage(m: FromHelper) {
        when (m) {
            is FromHelper.Loaded -> synchronized(lock) {
                if (!bound) return
                if (m.ok) {
                    if (m.lang == lang) readyLang = m.lang
                    deaths = 0
                } else {
                    if (readyLang == m.lang) readyLang = null
                    log("Grammar helper: model ${m.lang} could not be loaded")
                }
            }
            is FromHelper.Result -> {
                if (m.status == GrammarStatus.NOT_READY) synchronized(lock) { readyLang = null }
                exchange.onResult(m)
            }
            FromHelper.Idle -> synchronized(lock) {
                if (!bound) return
                dropLocked()
                log("Grammar helper idle: model released, unbound until the next request")
            }
        }
    }

    /** See [GrammarClient.decode]. Logs exactly one line. */
    fun decode(lang: String, grammar: String, pcm: ShortArray, timeoutMs: Long): String? {
        val t0 = System.nanoTime()
        deathNote = null
        val why: String? = synchronized(lock) {
            when {
                !wanted -> "not started"
                !bound -> {
                    bindLocked()
                    "not bound, binding"
                }
                !connected -> "connecting"
                readyLang != lang -> {
                    if (this.lang != lang) {
                        this.lang = lang
                        loadLocked(lang)
                    }
                    "model $lang not loaded yet"
                }
                pcm.size * 2 > GrammarProtocol.MAX_PCM_BYTES -> "${pcm.size} samples is too long"
                else -> null
            }
        }
        if (why != null) {
            log("Grammar helper unavailable ($why) -> first pass kept")
            return null
        }
        val bytes = GrammarProtocol.toBytes(pcm)
        val out = try {
            exchange.call(timeoutMs) { id -> link.send(ToHelper.Decode(id, lang, grammar, bytes)) }
        } finally {
            bytes.fill(0)
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        if (out is Outcome.Reply && out.result.status == GrammarStatus.OK) {
            log("Grammar pass via helper: $ms ms (decode ${out.result.decodeMs} ms)")
            return out.result.text
        }
        val what = when (out) {
            is Outcome.Reply -> "unavailable (${out.result.status})"
            Outcome.Timeout -> "unavailable (no answer within $timeoutMs ms)"
            Outcome.Died -> "crashed (${deathNote ?: "died"})"
            Outcome.NotSent -> "unavailable (send failed)"
            Outcome.Closed -> "unavailable (unbound)"
            Outcome.Interrupted -> "unavailable (interrupted)"
        }
        log("Grammar helper $what after $ms ms -> first pass kept")
        return null
    }

    fun unbind() {
        synchronized(lock) {
            wanted = false
            link.cancelScheduled()
            if (bound) dropLocked()
        }
        exchange.fail(Outcome.Closed)
    }

    private fun rebind() {
        synchronized(lock) {
            if (wanted && !bound) bindLocked()
        }
    }

    private fun bindLocked() {
        gen++
        connected = false
        readyLang = null
        bound = link.bind(gen)
        if (!bound) log("Grammar helper: bindService refused")
    }

    private fun loadLocked(lang: String) {
        if (readyLang != lang) readyLang = null
        link.send(ToHelper.Load(lang))
    }

    private fun dropLocked() {
        link.unbind()
        bound = false
        connected = false
        readyLang = null
    }
}
