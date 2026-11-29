package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Constants
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Spotify artist id for a spoken artist name via the open MusicBrainz database: artist search,
 * then the artist's URL relations (open.spotify.com/artist/<id>). At most one request per
 * second, as MusicBrainz asks; results are cached in memory. Only the artist name is sent.
 */
object MusicBrainz {
    private const val API = "https://musicbrainz.org/ws/2/artist"
    const val USER_AGENT = "SpotVoice/1.1 ( https://github.com/Nachtfux/Echo_spot_second_life )"
    private const val CONNECT_MS = 3_000
    private const val READ_MS = 5_000
    private const val MIN_GAP_MS = 1_000L
    private const val MIN_SCORE = 90
    private const val CACHE_MAX = 64

    data class Candidate(val mbid: String, val name: String, val score: Int)

    private val SPOTIFY_ARTIST = Regex("open\\.spotify\\.com/(?:intl-[a-z]+/)?artist/([A-Za-z0-9]{22})")

    private val cache = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > CACHE_MAX
    }
    private var lastRequestAt = 0L

    /** Spotify artist id (22 characters) for [name], or null. Blocking; call off the main thread. */
    fun spotifyArtistId(name: String): String? {
        val key = ArtistMatcher.normalize(name)
        if (key.isEmpty()) return null
        synchronized(cache) { cache[key] }?.let { return it.ifEmpty { null } }
        val id = try {
            val list = parseSearch(get("$API?query=${URLEncoder.encode(searchQuery(name), "UTF-8")}&fmt=json&limit=5"))
            val found = pick(list, name)
            val sid = found?.let { spotifyIdIn(get("$API/${it.mbid}?inc=url-rels&fmt=json")) }
            Log.i(Constants.TAG, "MusicBrainz: '$name' -> ${found?.name ?: "no match"} (${list.size} candidates), spotify ${sid ?: "none"}")
            sid
        } catch (e: Exception) {
            Log.w(Constants.TAG, "MusicBrainz lookup failed: $e")
            return null                                       // network trouble: not cached
        }
        synchronized(cache) { cache[key] = id.orEmpty() }
        return id
    }

    /** Lucene query on name and aliases. */
    internal fun searchQuery(name: String): String {
        val q = name.replace(Regex("[\\\\\"]"), " ").replace(Regex("\\s+"), " ").trim()
        return "artist:\"$q\" OR alias:\"$q\""
    }

    /** Best candidate: MusicBrainz score >= [MIN_SCORE] and a name close to the one asked for. */
    internal fun pick(list: List<Candidate>, name: String): Candidate? {
        val want = ArtistMatcher.Entry(name).forms
        return list.filter { it.score >= MIN_SCORE }
            .map { it to ArtistMatcher.score(want, ArtistMatcher.Entry(it.name).forms) }
            .filter { it.second >= 0.9 }
            .maxWithOrNull(compareBy<Pair<Candidate, Double>> { it.second }.thenBy { it.first.score })
            ?.first
    }

    /** First open.spotify.com artist link in a lookup answer. */
    internal fun spotifyIdIn(body: String): String? = SPOTIFY_ARTIST.find(body)?.groupValues?.get(1)

    private fun parseSearch(body: String): List<Candidate> {
        val arr = JSONObject(body).optJSONArray("artists") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isEmpty()) null else Candidate(id, o.optString("name"), o.optInt("score"))
        }
    }

    private fun get(link: String): String {
        synchronized(this) {
            val wait = lastRequestAt + MIN_GAP_MS - SystemClock.elapsedRealtime()
            if (wait > 0) Thread.sleep(wait)
            lastRequestAt = SystemClock.elapsedRealtime()
        }
        val con = URL(link).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = CONNECT_MS
            con.readTimeout = READ_MS
            con.setRequestProperty("User-Agent", USER_AGENT)
            con.setRequestProperty("Accept", "application/json")
            if (con.responseCode !in 200..299) throw IOException("HTTP ${con.responseCode}")
            return con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            con.disconnect()
        }
    }
}
