package ai.pocket.heyclaude.command

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * The pure parts of the grammar helper IPC: [GrammarProtocol] (messages <-> fields, PCM bytes),
 * [GrammarExchange] (one request, timeout) and [GrammarCore] (binding state, crash / timeout
 * handling) with a fake [GrammarLink] instead of bindService / Messenger.
 */
class GrammarClientTest {

    /** A Bundle stand-in. */
    private class MapFields(val map: MutableMap<String, Any> = HashMap()) : Fields {
        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun putLong(key: String, value: Long) { map[key] = value }
        override fun putString(key: String, value: String) { map[key] = value }
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun putBytes(key: String, value: ByteArray) { map[key] = value }
        override fun int(key: String): Int? = map[key] as? Int
        override fun long(key: String): Long? = map[key] as? Long
        override fun string(key: String): String? = map[key] as? String
        override fun boolean(key: String): Boolean? = map[key] as? Boolean
        override fun bytes(key: String): ByteArray? = map[key] as? ByteArray
    }

    private fun roundTrip(m: ToHelper): ToHelper? {
        val f = MapFields()
        GrammarProtocol.write(m, f)
        return GrammarProtocol.readToHelper(GrammarProtocol.what(m), f)
    }

    private fun roundTrip(m: FromHelper): FromHelper? {
        val f = MapFields()
        GrammarProtocol.write(m, f)
        return GrammarProtocol.readFromHelper(GrammarProtocol.what(m), f)
    }

    // ------------------------------------------------------------------ protocol

    @Test
    fun requestsSurviveTheBundle() {
        assertEquals(ToHelper.Load("de"), roundTrip(ToHelper.Load("de")))
        val pcm = GrammarProtocol.toBytes(ShortArray(16_000) { (it * 7 - 30_000).toShort() })
        val got = roundTrip(ToHelper.Decode(42, "en", "[\"timer\", \"[unk]\"]", pcm)) as ToHelper.Decode
        assertEquals(42, got.id)
        assertEquals("en", got.lang)
        assertEquals("[\"timer\", \"[unk]\"]", got.grammar)
        assertArrayEquals(pcm, got.pcm)
    }

    @Test
    fun repliesSurviveTheBundle() {
        assertEquals(FromHelper.Loaded("de", true), roundTrip(FromHelper.Loaded("de", true)))
        assertEquals(FromHelper.Loaded("en", false), roundTrip(FromHelper.Loaded("en", false)))
        val ok = FromHelper.Result(7, GrammarStatus.OK, "timer fünf minuten", 812)
        assertEquals(ok, roundTrip(ok))
        for (s in GrammarStatus.entries) {
            assertEquals(FromHelper.Result(3, s), roundTrip(FromHelper.Result(3, s)))
        }
        assertEquals(FromHelper.Idle, roundTrip(FromHelper.Idle))
    }

    @Test
    fun badRequestsAreRejected() {
        val grammar = CommandGrammar.json("de")
        fun decode(edit: (MutableMap<String, Any>) -> Unit): ToHelper? {
            val f = MapFields()
            GrammarProtocol.write(ToHelper.Decode(5, "de", grammar, ByteArray(3200)), f)
            edit(f.map)
            return GrammarProtocol.readToHelper(GrammarProtocol.MSG_DECODE, f)
        }
        assertTrue(decode { } is ToHelper.Decode)
        assertNull(decode { it.remove("id") })
        assertNull(decode { it.remove("pcm") })
        assertNull(decode { it["pcm"] = ByteArray(0) })
        assertNull(decode { it["pcm"] = ByteArray(3201) })                                 // half a sample
        assertNull(decode { it["pcm"] = ByteArray(GrammarProtocol.MAX_PCM_BYTES + 2) })    // over 7 s
        assertTrue(decode { it["pcm"] = ByteArray(GrammarProtocol.MAX_PCM_BYTES) } is ToHelper.Decode)
        assertNull(decode { it["grammar"] = " " })
        // The language becomes part of a folder name.
        assertNull(decode { it["lang"] = "../x" })
        assertNull(decode { it["lang"] = "DE" })
        assertNull(GrammarProtocol.readToHelper(GrammarProtocol.MSG_LOAD, MapFields(mutableMapOf("lang" to "de/../.."))))
        assertNull(GrammarProtocol.readToHelper(GrammarProtocol.MSG_LOAD, MapFields()))
        assertNull(GrammarProtocol.readToHelper(99, MapFields()))
        // The id is still readable for the BAD_REQUEST answer.
        val f = MapFields(mutableMapOf("id" to 9))
        assertNull(GrammarProtocol.readToHelper(GrammarProtocol.MSG_DECODE, f))
        assertEquals(9, GrammarProtocol.requestId(f))
        assertEquals(-1, GrammarProtocol.requestId(MapFields()))
    }

    @Test
    fun badRepliesAreRejected() {
        assertNull(GrammarProtocol.readFromHelper(GrammarProtocol.MSG_RESULT, MapFields(mutableMapOf("id" to 1))))
        assertNull(
            GrammarProtocol.readFromHelper(
                GrammarProtocol.MSG_RESULT, MapFields(mutableMapOf("id" to 1, "status" to "WHAT")),
            ),
        )
        assertNull(GrammarProtocol.readFromHelper(GrammarProtocol.MSG_LOADED, MapFields(mutableMapOf("lang" to "de"))))
        assertNull(GrammarProtocol.readFromHelper(1, MapFields()))
        // Text and time are optional.
        assertEquals(
            FromHelper.Result(1, GrammarStatus.BUSY),
            GrammarProtocol.readFromHelper(
                GrammarProtocol.MSG_RESULT, MapFields(mutableMapOf("id" to 1, "status" to "BUSY")),
            ),
        )
    }

    @Test
    fun sixSecondsOfAudioFitTheLimit() {
        // The grammar pass never sends more than GrammarPass.MAX_AUDIO_MS; 7 s stay below
        // Binder's one-way limit (512 KB).
        assertEquals(224_000, GrammarProtocol.MAX_PCM_BYTES)
        assertTrue(GrammarPass.MAX_AUDIO_MS * 16 * 2 < GrammarProtocol.MAX_PCM_BYTES)
    }

    @Test
    fun pcmIsLittleEndian16Bit() {
        val pcm = shortArrayOf(0, 1, -1, 0x1234, Short.MIN_VALUE, Short.MAX_VALUE, 255, 256, -256)
        val bytes = GrammarProtocol.toBytes(pcm)
        assertEquals(pcm.size * 2, bytes.size)
        assertArrayEquals(byteArrayOf(0x34, 0x12), bytes.copyOfRange(6, 8))
        assertArrayEquals(byteArrayOf(0x00, 0x80.toByte()), bytes.copyOfRange(8, 10))
        assertArrayEquals(pcm, GrammarProtocol.toShorts(bytes))
        assertArrayEquals(shortArrayOf(1), GrammarProtocol.toShorts(byteArrayOf(1, 0, 7)))   // odd byte dropped
        assertEquals(4, GrammarProtocol.toBytes(pcm, 2).size)
        val all = ShortArray(65_536) { (it - 32_768).toShort() }
        assertArrayEquals(all, GrammarProtocol.toShorts(GrammarProtocol.toBytes(all)))
    }

    @Test
    fun chunksCoverThePcmAndAreZeroedAfter() {
        val pcm = ShortArray(10_500) { (it % 1000).toShort() }
        val chunk = ShortArray(4000)
        val sizes = ArrayList<Int>()
        val got = ArrayList<Short>()
        GrammarProtocol.forEachChunk(pcm, chunk) { c, n ->
            sizes.add(n)
            for (i in 0 until n) got.add(c[i])
        }
        assertEquals(listOf(4000, 4000, 2500), sizes)
        assertEquals(pcm.toList(), got)
        assertTrue(chunk.all { it == 0.toShort() })
        var calls = 0
        GrammarProtocol.forEachChunk(ShortArray(0), chunk) { _, _ -> calls++ }
        assertEquals(0, calls)
    }

    @Test
    fun partsAreJoinedLikeTheInProcessPass() {
        assertEquals("timer fünf minuten", GrammarProtocol.join(listOf("timer", "", "fünf minuten", "")))
        assertEquals("", GrammarProtocol.join(listOf("", "")))
    }

    // ------------------------------------------------------------------ exchange

    @Test
    fun exchangeReturnsTheReplyOfItsRequest() {
        val x = GrammarExchange()
        val out = x.call(2_000) { id ->
            thread {
                Thread.sleep(20)
                x.onResult(FromHelper.Result(id + 100, GrammarStatus.OK, "stale"))   // other id: ignored
                x.onResult(FromHelper.Result(id, GrammarStatus.OK, "pause"))
            }
            true
        }
        assertEquals(Outcome.Reply(FromHelper.Result(1, GrammarStatus.OK, "pause")), out)
    }

    @Test
    fun exchangeTakesAReplyThatCameDuringSend() {
        val x = GrammarExchange()
        val out = x.call(2_000) { id ->
            x.onResult(FromHelper.Result(id, GrammarStatus.BUSY))
            true
        }
        assertEquals(Outcome.Reply(FromHelper.Result(1, GrammarStatus.BUSY)), out)
    }

    @Test
    fun exchangeTimesOut() {
        val x = GrammarExchange()
        val t0 = System.nanoTime()
        assertEquals(Outcome.Timeout, x.call(150) { true })
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("waited $ms ms", ms in 150..1_500)
        // A late answer to the timed-out request does not end the next one.
        var firstId = 0
        val out = x.call(150) { id ->
            firstId = id
            x.onResult(FromHelper.Result(id - 1, GrammarStatus.OK, "late"))
            true
        }
        assertEquals(2, firstId)
        assertEquals(Outcome.Timeout, out)
    }

    @Test
    fun exchangeEndsAtOnceWhenTheHelperDies() {
        val x = GrammarExchange()
        val t0 = System.nanoTime()
        val out = x.call(5_000) {
            thread {
                Thread.sleep(30)
                x.fail(Outcome.Died)
            }
            true
        }
        assertEquals(Outcome.Died, out)
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 2_000)
        assertEquals(Outcome.NotSent, x.call(5_000) { false })
        x.fail(Outcome.Died)   // nothing pending: no effect
        assertEquals(Outcome.Timeout, x.call(50) { true })
    }

    @Test
    fun exchangeReturnsWhenInterrupted() {
        val x = GrammarExchange()
        var out: Outcome? = null
        var flag = false
        val t = thread {
            out = x.call(10_000) { true }
            flag = Thread.currentThread().isInterrupted
        }
        Thread.sleep(50)
        t.interrupt()
        t.join(2_000)
        assertEquals(Outcome.Interrupted, out)
        assertTrue(flag)
    }

    // ------------------------------------------------------------------ core with a fake link

    private class FakeLink : GrammarLink {
        var bindOk = true
        val binds = ArrayList<Int>()
        var unbinds = 0
        var connected = false
        val sent = CopyOnWriteArrayList<ToHelper>()
        val scheduled = ArrayList<Pair<Long, () -> Unit>>()
        var cancels = 0
        /** Runs on every successful send (the decode request), e.g. to answer it. */
        var onDecode: (ToHelper.Decode) -> Unit = {}

        override fun bind(gen: Int): Boolean {
            binds.add(gen)
            return bindOk
        }

        override fun unbind() {
            unbinds++
            connected = false
        }

        override fun send(m: ToHelper): Boolean {
            if (!connected) return false
            // Copy: the core zeroes the PCM after the send, as on the device after parceling.
            sent.add(if (m is ToHelper.Decode) ToHelper.Decode(m.id, m.lang, m.grammar, m.pcm.copyOf()) else m)
            if (m is ToHelper.Decode) onDecode(m)
            return true
        }

        override fun schedule(delayMs: Long, task: () -> Unit) {
            scheduled.add(delayMs to task)
        }

        override fun cancelScheduled() {
            cancels++
            scheduled.clear()
        }

        val loads get() = sent.filterIsInstance<ToHelper.Load>().map { it.lang }
        val decodes get() = sent.filterIsInstance<ToHelper.Decode>()
    }

    private val logs = CopyOnWriteArrayList<String>()
    private val link = FakeLink()
    private val core = GrammarCore(link) { logs.add(it) }
    private val pcm = ShortArray(16_000) { (it % 200 - 100).toShort() }
    private val grammar = CommandGrammar.json("de")

    /** prewarm + connected + model loaded. */
    private fun ready(lang: String = "de") {
        core.prewarm(lang)
        link.connected = true
        core.onConnected(link.binds.last())
        core.onMessage(FromHelper.Loaded(lang, true))
    }

    /** One decode; asserts it logged exactly one line, returns the text and that line. */
    private fun decode(lang: String = "de", timeoutMs: Long = 2_000): Pair<String?, String> {
        val before = logs.size
        val text = core.decode(lang, grammar, pcm, timeoutMs)
        assertEquals("log lines: ${logs.drop(before)}", before + 1, logs.size)
        return text to logs.last()
    }

    private fun answer(text: String, status: GrammarStatus = GrammarStatus.OK) {
        link.onDecode = { d -> thread { core.onMessage(FromHelper.Result(d.id, status, text, 640)) } }
    }

    @Test
    fun nothingIsSentBeforePrewarm() {
        val (text, line) = decode()
        assertNull(text)
        assertTrue(line, line.contains("not started"))
        assertTrue(link.binds.isEmpty())
        assertTrue(link.sent.isEmpty())
    }

    @Test
    fun prewarmBindsOnceAndLoadsOnConnect() {
        core.prewarm("de")
        core.prewarm("de")
        assertEquals(listOf(1), link.binds)
        assertTrue(link.sent.isEmpty())
        link.connected = true
        core.onConnected(1)
        core.onConnected(1)                          // repeated callback: no second load
        assertEquals(listOf("de"), link.loads)
    }

    @Test
    fun aColdHelperAnswersNullAtOnce() {
        core.prewarm("de")
        val t0 = System.nanoTime()
        val (connecting, line1) = decode(timeoutMs = 10_000)
        assertNull(connecting)
        assertTrue(line1, line1.contains("connecting"))
        link.connected = true
        core.onConnected(1)
        val (loading, line2) = decode(timeoutMs = 10_000)  // model still loading in the helper
        assertNull(loading)
        assertTrue(line2, line2.contains("not loaded yet") && line2.endsWith("first pass kept"))
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 1_000)
        assertTrue(link.decodes.isEmpty())
        core.onMessage(FromHelper.Loaded("de", true))
        answer("timer fünf minuten")
        assertEquals("timer fünf minuten", decode().first)
    }

    @Test
    fun aReadyHelperDecodes() {
        ready()
        answer("radio stopp")
        val (text, line) = decode()
        assertEquals("radio stopp", text)
        assertTrue(line, line.startsWith("Grammar pass via helper: ") && line.contains("decode 640 ms"))
        val d = link.decodes.single()
        assertEquals("de", d.lang)
        assertEquals(grammar, d.grammar)
        assertArrayEquals(pcm, GrammarProtocol.toShorts(d.pcm))
        assertTrue(pcm.any { it != 0.toShort() })    // the caller's samples are left alone
    }

    @Test
    fun noAnswerTimesOut() {
        ready()
        val t0 = System.nanoTime()
        val (text, line) = decode(timeoutMs = 200)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertNull(text)
        assertTrue("waited $ms ms", ms in 200..2_000)
        assertTrue(line, line.contains("no answer within 200 ms") && line.endsWith("first pass kept"))
        // Still bound: the next request goes out again (the helper may answer BUSY).
        answer("", GrammarStatus.BUSY)
        val (busy, busyLine) = decode()
        assertNull(busy)
        assertTrue(busyLine, busyLine.contains("BUSY"))
        assertEquals(0, link.unbinds)
    }

    @Test
    fun aCrashDuringTheDecodeKeepsTheFirstPassAndBindsAgain() {
        ready()
        link.onDecode = { thread { Thread.sleep(30); core.onDied(1, "process died") } }
        val t0 = System.nanoTime()
        val (text, line) = decode(timeoutMs = 10_000)
        assertNull(text)
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 2_000)
        val crashed = Regex("Grammar helper crashed \\(process died, binding again in 1000 ms\\) after \\d+ ms -> first pass kept")
        assertTrue(line, crashed.matches(line))
        assertEquals(1, link.unbinds)
        // onServiceDisconnected after binderDied: same binding, ignored.
        core.onDied(1, "disconnected")
        assertEquals(1, link.unbinds)
        assertEquals(1, link.scheduled.size)
        link.scheduled.single().second()             // the rebind timer fires
        assertEquals(listOf(1, 2), link.binds)
        link.connected = true
        core.onConnected(2)
        assertEquals(listOf("de", "de"), link.loads)
        core.onMessage(FromHelper.Loaded("de", true))
        answer("pause")
        assertEquals("pause", decode().first)
        // A late callback of the dead binding does not touch the new one.
        core.onDied(1, "late")
        core.onConnected(1)
        assertEquals(1, link.unbinds)
        assertEquals("pause", decode().first)
    }

    @Test
    fun aRequestAfterADeathBindsAgainWithoutWaitingForTheTimer() {
        ready()
        core.onDied(1, "process died")
        assertEquals("Grammar helper gone (process died, binding again in 1000 ms)", logs.last())
        val (text, line) = decode()
        assertNull(text)
        assertTrue(line, line.contains("not bound, binding"))
        assertEquals(listOf(1, 2), link.binds)
        // The timer that fires later finds the binding in place.
        link.scheduled.single().second()
        assertEquals(listOf(1, 2), link.binds)
    }

    @Test
    fun rebindsBackOffAndStop() {
        core.prewarm("de")
        val delays = ArrayList<Long>()
        repeat(GrammarCore.MAX_AUTO_REBINDS + 1) {
            link.connected = true
            core.onConnected(link.binds.last())
            core.onDied(link.binds.last(), "crash on load")
            val s = link.scheduled.removeLastOrNull()
            if (s != null) {
                delays.add(s.first)
                s.second()
            }
        }
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L), delays)
        // Five deaths without a successful load: no more timers; a request still binds.
        val binds = link.binds.size
        assertNull(decode().first)
        assertEquals(binds + 1, link.binds.size)
        // A successful load resets the count.
        link.connected = true
        core.onConnected(link.binds.last())
        core.onMessage(FromHelper.Loaded("de", true))
        core.onDied(link.binds.last(), "crash")
        assertEquals(1_000L, link.scheduled.single().first)
        assertEquals(30_000L, GrammarCore.rebindDelay(20))
    }

    @Test
    fun notReadyAnswerWaitsForTheHelpersLoad() {
        ready()
        answer("", GrammarStatus.NOT_READY)          // e.g. the helper released its model
        assertNull(decode().first)
        // No request goes out until the helper reports the model loaded again.
        val sent = link.decodes.size
        assertTrue(decode().second.contains("not loaded yet"))
        assertEquals(sent, link.decodes.size)
        core.onMessage(FromHelper.Loaded("de", true))
        answer("ton an")
        assertEquals("ton an", decode().first)
    }

    @Test
    fun idleHelperIsUnboundAndTheNextRequestLoadsAgain() {
        ready()
        core.onMessage(FromHelper.Idle)
        assertEquals(1, link.unbinds)
        assertTrue(link.scheduled.isEmpty())         // no rebind until a request comes
        val (text, line) = decode()
        assertNull(text)
        assertTrue(line, line.contains("not bound, binding"))
        assertEquals(listOf(1, 2), link.binds)
        link.connected = true
        core.onConnected(2)
        assertEquals(listOf("de", "de"), link.loads)
    }

    @Test
    fun languageChangeLoadsTheOtherModel() {
        ready("de")
        core.prewarm("en")
        assertEquals(listOf("de", "en"), link.loads)
        val (text, line) = decode("en")
        assertNull(text)
        assertTrue(line, line.contains("model en not loaded yet"))
        core.onMessage(FromHelper.Loaded("de", true)) // late report of the old language: ignored
        assertNull(decode("en").first)
        core.onMessage(FromHelper.Loaded("en", true))
        answer("volume up")
        assertEquals("volume up", decode("en").first)
        assertEquals(listOf("en"), link.decodes.map { it.lang })
    }

    @Test
    fun aRequestInAnotherLanguageAsksForThatModel() {
        ready("de")
        assertNull(decode("en").first)
        assertEquals(listOf("de", "en"), link.loads)
        assertNull(decode("en").first)               // asked once, not on every request
        assertEquals(listOf("de", "en"), link.loads)
    }

    @Test
    fun failedLoadIsReported() {
        core.prewarm("en")
        link.connected = true
        core.onConnected(1)
        core.onMessage(FromHelper.Loaded("en", false))
        assertTrue(logs.any { it.contains("model en could not be loaded") })
        assertNull(decode("en").first)
        core.prewarm("en")                            // e.g. the model was pushed later
        assertEquals(listOf("en", "en"), link.loads)
    }

    @Test
    fun unbindReleasesAWaitingRequest() {
        ready()
        var out: String? = "x"
        val t = thread { out = core.decode("de", grammar, pcm, 10_000) }
        Thread.sleep(50)
        core.unbind()
        t.join(2_000)
        assertFalse(t.isAlive)
        assertNull(out)
        assertTrue(logs.last(), logs.last().contains("unbound"))
        assertEquals(1, link.unbinds)
        assertTrue(link.cancels > 0)
        // Unbound for good: no timer, no rebind on requests, deaths of the old binding ignored.
        core.onDied(1, "late")
        assertTrue(link.scheduled.isEmpty())
        assertTrue(decode().second.contains("not started"))
        assertEquals(listOf(1), link.binds)
        core.prewarm("de")
        assertEquals(listOf(1, 2), link.binds)
    }

    @Test
    fun refusedBindIsTriedAgainOnTheNextRequest() {
        link.bindOk = false
        core.prewarm("de")
        assertTrue(logs.any { it.contains("bindService refused") })
        link.bindOk = true
        assertTrue(decode().second.contains("not bound, binding"))
        assertEquals(listOf(1, 2), link.binds)
    }

    @Test
    fun sendFailureKeepsTheFirstPass() {
        ready()
        link.connected = false                       // the Messenger is gone, the death callback not yet in
        val (text, line) = decode()
        assertNull(text)
        assertTrue(line, line.contains("send failed"))
    }

    @Test
    fun tooMuchAudioIsNotSent() {
        ready()
        val before = logs.size
        assertNull(core.decode("de", grammar, ShortArray(GrammarProtocol.MAX_PCM_BYTES / 2 + 1), 2_000))
        assertEquals(before + 1, logs.size)
        assertTrue(link.decodes.isEmpty())
    }
}
