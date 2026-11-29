package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.command.RadioBrowser
import android.content.Context

/**
 * Radio stations played before (app-private prefs, at most [MAX]): "Radio an" plays the last
 * one, "nächster Sender" cycles through them (most played first), and a known name plays
 * without asking radio-browser.info again.
 */
object StationStore {
    const val MAX = 12

    data class Entry(val station: RadioBrowser.Station, val plays: Int, val lastMs: Long)

    @Volatile private var cache: List<Entry>? = null

    fun all(ctx: Context): List<Entry> = cache ?: decode(MediaPrefs.stations(ctx)).also { cache = it }

    /** The station played most recently. */
    fun last(ctx: Context): RadioBrowser.Station? = all(ctx).maxByOrNull { it.lastMs }?.station

    /** A stored station whose name fits the spoken [query] (see [RadioBrowser.norm]). */
    fun find(ctx: Context, query: String): RadioBrowser.Station? = match(all(ctx), query)

    /** Remembers [station] as played now; [counted] = asked for by name (not by "next station"). */
    @Synchronized
    fun remember(ctx: Context, station: RadioBrowser.Station, counted: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val next = update(all(ctx), station, counted, nowMs)
        cache = next
        MediaPrefs.setStations(ctx, encode(next))
    }

    /** The directory has a new stream address for stored [old]: keep its plays, take [fresh]'s address. */
    @Synchronized
    fun replaceUrl(ctx: Context, old: RadioBrowser.Station, fresh: RadioBrowser.Station) {
        val list = all(ctx)
        if (list.none { it.station.url == old.url }) return
        val next = list.map { e ->
            if (e.station.url != old.url) e
            else e.copy(station = e.station.copy(url = fresh.url, favicon = fresh.favicon ?: e.station.favicon))
        }
        cache = next
        MediaPrefs.setStations(ctx, encode(next))
    }

    /** The station after (dir > 0) or before [currentUrl] in [rotation]; the first one if it is unknown. */
    fun cycle(ctx: Context, currentUrl: String?, dir: Int): RadioBrowser.Station? = step(rotation(all(ctx)), currentUrl, dir)

    internal fun update(list: List<Entry>, station: RadioBrowser.Station, counted: Boolean, nowMs: Long): List<Entry> {
        val old = list.firstOrNull { it.station.url == station.url || RadioBrowser.norm(it.station.name) == RadioBrowser.norm(station.name) }
        val entry = Entry(station, (old?.plays ?: 0) + if (counted) 1 else 0, nowMs)
        val rest = list.filter { it !== old }
        // Full: drop the least played, oldest first.
        val kept = if (rest.size >= MAX) rest.sortedWith(compareByDescending<Entry> { it.plays }.thenByDescending { it.lastMs }).take(MAX - 1) else rest
        return listOf(entry) + kept
    }

    /** Stable order for cycling: most played first, then by name. */
    internal fun rotation(list: List<Entry>): List<RadioBrowser.Station> =
        list.sortedWith(compareByDescending<Entry> { it.plays }.thenBy { it.station.name.lowercase() }).map { it.station }

    internal fun step(order: List<RadioBrowser.Station>, currentUrl: String?, dir: Int): RadioBrowser.Station? {
        if (order.isEmpty()) return null
        val i = order.indexOfFirst { it.url == currentUrl }
        if (i < 0) return order[0]
        val n = order.size
        return order[((i + if (dir >= 0) 1 else -1) % n + n) % n]
    }

    internal fun match(list: List<Entry>, query: String): RadioBrowser.Station? {
        val q = RadioBrowser.norm(query)
        if (q.isEmpty()) return null
        list.firstOrNull { RadioBrowser.norm(it.station.name) == q }?.let { return it.station }
        if (q.length < 4) return null
        return list.filter {
            val n = RadioBrowser.norm(it.station.name)
            (n.startsWith(q) || q.startsWith(n)) && minOf(n.length, q.length) * 10 >= maxOf(n.length, q.length) * 6
        }.maxByOrNull { it.plays }?.station
    }

    private fun clean(s: String?) = s.orEmpty().replace('\t', ' ').replace('\n', ' ')

    /** One station per line: name, url, favicon, country, plays, lastMs (tab separated). */
    internal fun encode(list: List<Entry>): String = list.joinToString("\n") { e ->
        val s = e.station
        listOf(clean(s.name), clean(s.url), clean(s.favicon), clean(s.country), e.plays.toString(), e.lastMs.toString()).joinToString("\t")
    }

    internal fun decode(raw: String): List<Entry> = raw.split('\n').mapNotNull { line ->
        val f = line.split('\t')
        if (f.size < 6 || f[0].isEmpty() || !f[1].startsWith("http")) return@mapNotNull null
        Entry(
            RadioBrowser.Station(f[0], f[1], f[2].ifEmpty { null }, 0, f[3].ifEmpty { null }),
            f[4].toIntOrNull() ?: 0, f[5].toLongOrNull() ?: 0L,
        )
    }.take(MAX)
}
