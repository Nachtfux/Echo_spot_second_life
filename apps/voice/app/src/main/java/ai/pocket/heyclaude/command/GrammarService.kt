package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The grammar second pass of [VoskRecognizer] in its own process (":grammar" in the manifest):
 * openfst's lookahead composition in libvosk.so now and then segfaults on the Spot, and a native
 * crash here only ends this helper, not the wake-word service ([GrammarClient] keeps the first
 * pass and binds again).
 *
 * Bound only by [GrammarClient] (not exported, never started). Holds its own Vosk model of the
 * requested language, from the same folder as the main process ([VoskRecognizer.modelDir] under
 * getExternalFilesDir(null)); a model of another language is released before the new one loads.
 * Decodes one request at a time on its worker thread; the PCM only lives in memory and is zeroed
 * after the decode. After [IDLE_MS] without a message it releases the model and asks the client
 * to unbind, so the process can go. No UI, no assistant, nothing else of the app runs here.
 */
class GrammarService : Service() {
    companion object {
        /** No message for this long: release the model and let the process go. */
        const val IDLE_MS = 30 * 60_000L
        /** A decode still running after this long is wedged: end the process (the client binds again). */
        const val WATCHDOG_MS = 15_000L
        /** Samples per acceptWaveForm call (0.25 s), as in the in-process pass before. */
        private const val CHUNK = 4000
        /** Worker stack, above the 1 MB default in case openfst's composition recurses deeply. */
        private const val STACK_BYTES = 8L shl 20

        /** All of [pcm] through a recognizer limited to [grammar]; its results joined. */
        internal fun decodePcm(model: Model, grammar: String, pcm: ShortArray): String {
            val rec = Recognizer(model, GrammarProtocol.RATE.toFloat(), grammar)
            try {
                val parts = ArrayList<String>()
                GrammarProtocol.forEachChunk(pcm, ShortArray(CHUNK)) { chunk, n ->
                    if (rec.acceptWaveForm(chunk, n)) parts.add(VoskResults.heard(rec.result).text)
                }
                parts.add(VoskResults.heard(rec.finalResult).text)
                return GrammarProtocol.join(parts)
            } finally {
                rec.close()
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val incoming = Messenger(Handler(Looper.getMainLooper()) { msg -> onMessage(msg); true })
    private val work: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(null, r, "grammar-work", STACK_BYTES)
    }

    // Main thread only.
    private var client: Messenger? = null
    /** Language whose model is loaded and not being replaced. */
    private var readyLang: String? = null
    private var loadingLang: String? = null
    private var busy = false
    private var destroyed = false

    // Worker thread only.
    private var model: Model? = null
    private var modelLang: String? = null

    /** Latest language asked for; a queued load of another language is skipped. */
    @Volatile private var wantLang: String? = null

    private val idle = Runnable { onIdle() }
    private val watchdog = Runnable {
        Log.e(Constants.TAG, "Grammar helper: decode stuck for $WATCHDOG_MS ms, ending process ${Process.myPid()}")
        Process.killProcess(Process.myPid())
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(Constants.TAG, "Grammar helper started (pid ${Process.myPid()})")
        armIdle()
    }

    override fun onBind(intent: Intent?): IBinder = incoming.binder

    /** Never started, only bound; a stray start does not keep it running. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
        wantLang = null
        work.execute { closeModel() }
        work.shutdown()
        Log.i(Constants.TAG, "Grammar helper stopped")
        super.onDestroy()
    }

    private fun onMessage(msg: Message) {
        if (destroyed) return
        msg.replyTo?.let { client = it }
        armIdle()
        val fields = BundleFields(msg.data)
        when (val m = GrammarProtocol.readToHelper(msg.what, fields)) {
            is ToHelper.Load -> load(m.lang)
            is ToHelper.Decode -> decode(m, msg.replyTo ?: client)
            null -> if (msg.what == GrammarProtocol.MSG_DECODE) {
                Log.w(Constants.TAG, "Grammar helper: bad request")
                send(msg.replyTo ?: client, FromHelper.Result(GrammarProtocol.requestId(fields), GrammarStatus.BAD_REQUEST))
            }
        }
    }

    private fun decode(req: ToHelper.Decode, to: Messenger?) {
        if (loadingLang != null || readyLang != req.lang) {
            req.pcm.fill(0)
            send(to, FromHelper.Result(req.id, GrammarStatus.NOT_READY))
            load(req.lang)
            return
        }
        if (busy) {
            req.pcm.fill(0)
            send(to, FromHelper.Result(req.id, GrammarStatus.BUSY))
            return
        }
        busy = true
        main.postDelayed(watchdog, WATCHDOG_MS)
        work.execute {
            val t0 = SystemClock.elapsedRealtime()
            val pcm = GrammarProtocol.toShorts(req.pcm)
            req.pcm.fill(0)
            val result = try {
                val m = model
                if (m == null || modelLang != req.lang) {
                    FromHelper.Result(req.id, GrammarStatus.NOT_READY)
                } else {
                    val text = decodePcm(m, req.grammar, pcm)
                    FromHelper.Result(req.id, GrammarStatus.OK, text, SystemClock.elapsedRealtime() - t0)
                }
            } catch (e: Throwable) {
                Log.w(Constants.TAG, "Grammar helper: decode failed", e)
                FromHelper.Result(req.id, GrammarStatus.ERROR)
            } finally {
                pcm.fill(0)
            }
            main.post {
                main.removeCallbacks(watchdog)
                busy = false
                if (!destroyed) {
                    send(to, result)
                    armIdle()
                }
            }
        }
    }

    /** Loads [lang] on the worker (after a running decode); answers [FromHelper.Loaded] when done. */
    private fun load(lang: String) {
        if (loadingLang == lang) return
        if (loadingLang == null && readyLang == lang) {
            send(client, FromHelper.Loaded(lang, true))
            return
        }
        loadingLang = lang
        readyLang = null
        wantLang = lang
        work.execute {
            if (wantLang != lang) return@execute
            val ok = loadOnWorker(lang)
            main.post {
                if (destroyed || loadingLang != lang) return@post
                loadingLang = null
                readyLang = if (ok) lang else null
                send(client, FromHelper.Loaded(lang, ok))
            }
        }
    }

    private fun loadOnWorker(lang: String): Boolean {
        if (model != null && modelLang == lang) return true
        closeModel()   // the old language first: never two models in memory
        val dir = File(getExternalFilesDir(null), VoskRecognizer.modelDir(lang))
        if (!File(dir, "am").isDirectory) {
            Log.w(Constants.TAG, "Grammar helper: no Vosk model in $dir")
            return false
        }
        return try {
            val t0 = SystemClock.elapsedRealtime()
            model = Model(dir.absolutePath)
            modelLang = lang
            Log.i(Constants.TAG, "Grammar helper: model ${VoskRecognizer.modelDir(lang)} ready in ${SystemClock.elapsedRealtime() - t0} ms")
            true
        } catch (e: Throwable) {
            Log.e(Constants.TAG, "Grammar helper: model ${VoskRecognizer.modelDir(lang)} failed to load", e)
            false
        }
    }

    private fun closeModel() {
        val m = model ?: return
        model = null
        modelLang = null
        try {
            m.close()
        } catch (e: Throwable) {
            Log.w(Constants.TAG, "Grammar helper: model close failed", e)
        }
    }

    private fun armIdle() {
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_MS)
    }

    private fun onIdle() {
        if (destroyed) return
        if (busy || loadingLang != null) {
            armIdle()
            return
        }
        readyLang = null
        wantLang = null
        work.execute { closeModel() }
        Log.i(Constants.TAG, "Grammar helper idle for ${IDLE_MS / 60_000} min: model released")
        send(client, FromHelper.Idle)
        stopSelf()
    }

    private fun send(to: Messenger?, m: FromHelper) {
        val target = to ?: return
        val msg = Message.obtain(null, GrammarProtocol.what(m))
        msg.data = Bundle().also { GrammarProtocol.write(m, BundleFields(it)) }
        try {
            target.send(msg)
        } catch (e: RemoteException) {
            // The client is gone; the system unbinds and destroys this service.
        }
    }
}
