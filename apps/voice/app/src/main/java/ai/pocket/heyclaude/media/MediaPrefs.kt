package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.Prefs
import android.content.Context

/** Spotify strategies (see [SpotifyPlayer]). */
enum class Strategy {
    /** The clock's media controller: playFromSearch. */
    S1,
    /** Cold start: MEDIA_PLAY_FROM_SEARCH to a freshly started Spotify. */
    S2,
    /** Accessibility: open Spotify's search and tap the first result's play control. */
    S3,
    /** MusicBrainz artist -> Spotify artist id -> playFromUri / VIEW spotify:artist:<id>. */
    S4,
}

/**
 * Media settings in the app's shared prefs: Spotify strategy order ([KEY_STRATEGIES], adb:
 * `SET_MEDIA --es spotify_strategies "S2,S1"`), whether S3 may use the accessibility service
 * ([KEY_A11Y], `--ez spotify_a11y false`), the volume before "stumm", the radio stations and
 * favourite artists.
 */
object MediaPrefs {
    const val KEY_STRATEGIES = "spotify_strategies"
    const val KEY_A11Y = "spotify_a11y"
    // Measured on the Spot (Spotify 9.2): S1 (playFromSearch) and S2 (MEDIA_PLAY_FROM_SEARCH) are
    // ignored. Spotify's own search plus accessibility taps (S3) start artists, albums, songs and
    // playlists; S4 needs MusicBrainz, which often answers 503 (rate limit), so it comes second.
    const val DEFAULT_STRATEGIES = "S3,S4"
    private const val KEY_PREMUTE = "media_premute_index"
    private const val KEY_STATIONS = "media_stations"
    private const val KEY_FAVOURITES = "artist_favourites"

    /** "S2, s1;S4" -> [S2, S1, S4]; unknown names are skipped, duplicates dropped; empty -> default. */
    fun parseStrategies(raw: String?): List<Strategy> = parseList(raw).ifEmpty { parseList(DEFAULT_STRATEGIES) }

    private fun parseList(raw: String?): List<Strategy> =
        (raw ?: "").split(Regex("[,;\\s]+"))
            .mapNotNull { t -> Strategy.entries.firstOrNull { it.name.equals(t, ignoreCase = true) } }
            .distinct()

    fun strategies(ctx: Context): List<Strategy> = parseStrategies(Prefs.sp(ctx).getString(KEY_STRATEGIES, DEFAULT_STRATEGIES))

    /** Stores the normalised order; returns it. */
    fun setStrategies(ctx: Context, raw: String): List<Strategy> {
        val list = parseStrategies(raw)
        Prefs.sp(ctx).edit().putString(KEY_STRATEGIES, list.joinToString(",")).apply()
        return list
    }

    fun a11yAllowed(ctx: Context): Boolean = Prefs.sp(ctx).getBoolean(KEY_A11Y, true)

    fun setA11yAllowed(ctx: Context, on: Boolean) {
        Prefs.sp(ctx).edit().putBoolean(KEY_A11Y, on).apply()
    }

    /** STREAM_MUSIC index before Mute, -1 = none. */
    fun premuteIndex(ctx: Context): Int = Prefs.sp(ctx).getInt(KEY_PREMUTE, -1)

    fun setPremuteIndex(ctx: Context, index: Int) {
        Prefs.sp(ctx).edit().putInt(KEY_PREMUTE, index).apply()
    }

    fun stations(ctx: Context): String = Prefs.sp(ctx).getString(KEY_STATIONS, "").orEmpty()

    fun setStations(ctx: Context, encoded: String) {
        Prefs.sp(ctx).edit().putString(KEY_STATIONS, encoded).apply()
    }

    fun artistFavourites(ctx: Context): List<String> = parseNames(Prefs.sp(ctx).getString(KEY_FAVOURITES, ""))

    fun setArtistFavourites(ctx: Context, names: List<String>) {
        Prefs.sp(ctx).edit().putString(KEY_FAVOURITES, names.joinToString(";")).apply()
    }

    /** "Coldplay; Die Ärzte" -> [Coldplay, Die Ärzte]. */
    fun parseNames(raw: String?): List<String> =
        (raw ?: "").split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}
