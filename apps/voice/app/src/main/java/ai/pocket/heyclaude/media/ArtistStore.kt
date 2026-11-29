package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.Executors

/**
 * Names for [ArtistMatcher]: the seed list in assets/artists/seed.txt (Wikidata, CC0), artists
 * learned from what the clock reports as playing, and favourites ([MediaPrefs.artistFavourites]).
 * Learned names stay in app-private storage (capped at [MAX_LEARNED]); they are never logged.
 */
object ArtistStore {
    private const val SEED_ASSET = "artists/seed.txt"
    private const val LEARNED_FILE = "artists_learned.txt"
    const val MAX_LEARNED = 300
    private const val LEARNED_BOOST = 0.01
    private const val FAVOURITE_BOOST = 0.02

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "artist-store").apply { isDaemon = true } }
    private val lock = Any()
    private var seed: List<String> = emptyList()
    /** Most recent first. */
    private var learned: List<String> = emptyList()
    private var favourites: List<String> = emptyList()
    private var app: Context? = null
    @Volatile private var loaded = false

    @Volatile private var snapshot: List<ArtistMatcher.Entry> = emptyList()

    /** Names for matching; the first call loads the lists (blocking: not on the main thread). */
    fun entries(ctx: Context): List<ArtistMatcher.Entry> {
        if (!loaded) load(ctx.applicationContext)
        return snapshot
    }

    /** Loads the lists in the background, so the first command does not wait. */
    fun preload(ctx: Context) {
        val c = ctx.applicationContext
        if (!loaded) io.execute { load(c) }
    }

    @Synchronized
    private fun load(c: Context) {
        if (loaded) return
        val s = try {
            c.assets.open(SEED_ASSET).bufferedReader().use { parseList(it.readLines()) }
        } catch (e: Exception) {
            Log.w(Constants.TAG, "Artist seed not loaded: $e")
            emptyList()
        }
        val stored = try {
            File(c.filesDir, LEARNED_FILE).takeIf { it.isFile }?.readLines()?.let { parseList(it) } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val fav = MediaPrefs.artistFavourites(c)
        val count: Int
        synchronized(lock) {
            app = c
            seed = s
            // Names learned before loading are newer than the stored ones.
            learned = merge(learned, stored, MAX_LEARNED)
            favourites = fav
            count = learned.size
        }
        rebuild()
        loaded = true
        Log.i(Constants.TAG, "Artists: ${s.size} seed, $count learned, ${fav.size} favourites")
    }

    /** An artist reported as playing (any thread; the work runs in the background). "A, B" are learned one by one. */
    fun learn(artist: String?) {
        val raw = artist ?: return
        io.execute {
            val names = splitArtists(raw)
            if (names.isEmpty()) return@execute
            val (changed, c, list) = synchronized(lock) {
                val next = names.reversed().fold(learned) { acc, n -> remember(acc, n, MAX_LEARNED) }
                val changed = next != learned
                learned = next
                Triple(changed, app, next)
            }
            if (!changed || !loaded) return@execute
            snapshot = withLearned(snapshot, names)
            try {
                if (c != null) File(c.filesDir, LEARNED_FILE).writeText(list.joinToString("\n", postfix = "\n"))
            } catch (e: Exception) {
                Log.w(Constants.TAG, "Learned artists not saved: $e")
            }
        }
    }

    fun setFavourites(ctx: Context, names: List<String>) {
        MediaPrefs.setArtistFavourites(ctx, names)
        val fav = MediaPrefs.artistFavourites(ctx)
        synchronized(lock) { favourites = fav }
        if (loaded) io.execute { rebuild() }
    }

    private fun rebuild() {
        val (s, l, f) = synchronized(lock) { Triple(seed, learned, favourites) }
        snapshot = buildEntries(s, l, f)
    }

    /** [names] as learned entries in front of [entries] (favourites keep their place and boost). */
    internal fun withLearned(entries: List<ArtistMatcher.Entry>, names: List<String>): List<ArtistMatcher.Entry> {
        val fresh = names.map { ArtistMatcher.Entry(it, LEARNED_BOOST) }
            .filter { n -> n.key.isNotEmpty() && entries.none { it.key == n.key && it.boost >= FAVOURITE_BOOST } }
        if (fresh.isEmpty()) return entries
        val keys = fresh.map { it.key }.toSet()
        return fresh + entries.filter { it.key !in keys }
    }

    /** Favourites first, then learned names, then the seed; one entry per name. */
    internal fun buildEntries(seed: List<String>, learned: List<String>, favourites: List<String>): List<ArtistMatcher.Entry> {
        val seen = HashSet<String>()
        val out = ArrayList<ArtistMatcher.Entry>(seed.size + learned.size + favourites.size)
        fun add(names: List<String>, boost: Double) {
            for (n in names) {
                val e = ArtistMatcher.Entry(n, boost)
                if (e.key.isNotEmpty() && seen.add(e.key)) out += e
            }
        }
        add(favourites, FAVOURITE_BOOST)
        add(learned, LEARNED_BOOST)
        add(seed, 0.0)
        return out
    }

    /** Lines of a name list: trimmed, no comments ("#") or blanks. */
    internal fun parseList(lines: List<String>): List<String> =
        lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    /** [name] moved to the front of the most-recent-first [list], at most [cap] names. */
    internal fun remember(list: List<String>, name: String, cap: Int): List<String> {
        val key = ArtistMatcher.normalize(name)
        if (key.isEmpty()) return list
        if (list.isNotEmpty() && ArtistMatcher.normalize(list[0]) == key) return list
        return (listOf(name) + list.filter { ArtistMatcher.normalize(it) != key }).take(cap)
    }

    /** [newer] in front of [older] (both most recent first), without duplicates, at most [cap]. */
    internal fun merge(newer: List<String>, older: List<String>, cap: Int): List<String> {
        val seen = HashSet<String>()
        return (newer + older).filter { seen.add(ArtistMatcher.normalize(it)) }.take(cap)
    }

    /** "A, B feat. C" -> [A, B, C]; ignores labels like "Radio" and implausible values. */
    internal fun splitArtists(raw: String): List<String> =
        raw.split(Regex(",\\s+|\\s+(feat\\.?|ft\\.?|featuring)\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.length in 2..60 && !it.equals("radio", ignoreCase = true) && ArtistMatcher.normalize(it).isNotEmpty() }
}
