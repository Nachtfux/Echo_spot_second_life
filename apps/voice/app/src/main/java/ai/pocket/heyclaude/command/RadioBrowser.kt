package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.Constants
import android.os.SystemClock
import android.util.Log
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Station lookup in the free, open radio-browser.info directory (no account, no key).
 * Only the spoken station name is sent. Mirrors are tried in turn (the last one that worked
 * first) with short timeouts; one lookup takes at most [BUDGET_MS].
 */
object RadioBrowser {
    data class Station(val name: String, val url: String, val favicon: String?, val votes: Int, val country: String? = null)

    sealed class Lookup {
        data class Found(val station: Station) : Lookup()
        /** The directory answered, but no station fits. */
        object NotFound : Lookup()
        /** No mirror answered. */
        object Offline : Lookup()
    }

    const val BUDGET_MS = 7_500L
    private const val CONNECT_MS = 3_000
    private const val READ_MS = 5_000
    private const val MIN_LEFT_MS = 800L
    private const val STRICT_MIN_VOTES = 20
    private const val USER_AGENT = "SpotVoice/1.1"

    /** Known API servers; all.api.radio-browser.info resolves to whichever are up. */
    internal val MIRRORS = listOf(
        "de1.api.radio-browser.info", "de2.api.radio-browser.info", "fi1.api.radio-browser.info",
        "at1.api.radio-browser.info", "all.api.radio-browser.info",
    )
    @Volatile private var preferred = 0

    internal fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9äöüß]"), "")

    /**
     * Best station for [spokenName] (numbers already as digits, see [CommandParser.stationQuery]).
     * [strict]: the name must match exactly (used when a play request only looks like a station).
     * One worldwide search (up to 40 hits); stations in [preferredCountry] are sorted first (see
     * [pick]). Blocking; call off the main thread.
     */
    fun find(spokenName: String, strict: Boolean, preferredCountry: String?): Lookup {
        val deadline = SystemClock.elapsedRealtime() + BUDGET_MS
        var answered = false
        for (query in linkedSetOf(spokenName.trim(), spokenName.replace(" ", ""))) {
            if (query.isEmpty()) continue
            val list = search(query, deadline) ?: break
            answered = true
            pick(list, query, strict, preferredCountry)?.let { return Lookup.Found(it) }
        }
        return if (answered) Lookup.NotFound else Lookup.Offline
    }

    /**
     * Choice among the results of one worldwide search: exact name first (strict: with at least
     * [STRICT_MIN_VOTES] votes), else (not strict) a name starting with the query, else the most
     * voted. Within each rule, stations from [preferredCountry] come first.
     */
    internal fun pick(list: List<Station>, query: String, strict: Boolean, preferredCountry: String?): Station? {
        val want = norm(query)
        if (want.isEmpty()) return null
        val order = compareByDescending<Station> { preferredCountry != null && it.country.equals(preferredCountry, ignoreCase = true) }
            .thenByDescending { it.votes }
        val exact = list.filter { norm(it.name) == want }.sortedWith(order).firstOrNull()
        if (exact != null && (!strict || exact.votes >= STRICT_MIN_VOTES)) return exact
        if (strict) return null
        list.filter { norm(it.name).startsWith(want) }.sortedWith(order).firstOrNull()?.let { return it }
        return list.sortedWith(order).firstOrNull()
    }

    /** One search over the mirrors; null when none answered before [deadline]. */
    private fun search(name: String, deadline: Long): List<Station>? {
        val start = preferred
        for (k in MIRRORS.indices) {
            val idx = (start + k) % MIRRORS.size
            val left = deadline - SystemClock.elapsedRealtime()
            if (left < MIN_LEFT_MS) break
            val url = buildString {
                append("https://").append(MIRRORS[idx]).append("/json/stations/search?name=")
                append(URLEncoder.encode(name, "UTF-8"))
                append("&hidebroken=true&order=votes&reverse=true&limit=40")
            }
            try {
                val body = get(url, left)
                preferred = idx
                return parse(body)
            } catch (e: Exception) {
                Log.w(Constants.TAG, "radio-browser ${MIRRORS[idx]} failed: $e")
            }
        }
        return null
    }

    private fun get(link: String, leftMs: Long): String {
        val con = URL(link).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = minOf(CONNECT_MS.toLong(), leftMs).toInt()
            con.readTimeout = minOf(READ_MS.toLong(), leftMs).toInt()
            con.setRequestProperty("User-Agent", USER_AGENT)
            if (con.responseCode !in 200..299) throw IOException("HTTP ${con.responseCode}")
            return con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            con.disconnect()
        }
    }

    private fun parse(body: String): List<Station> {
        val arr = JSONArray(body)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val stream = o.optString("url_resolved").ifEmpty { o.optString("url") }
            if (!stream.startsWith("http")) null
            else Station(
                o.optString("name").trim(), stream, o.optString("favicon").ifEmpty { null }, o.optInt("votes"),
                o.optString("countrycode").ifEmpty { null },
            )
        }
    }
}
