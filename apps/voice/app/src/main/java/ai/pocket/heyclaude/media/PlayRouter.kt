package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.command.SearchKind

/**
 * Where "spiel X" goes, without asking the network first: known stations and names that look
 * like a station ("SWR3", "Antenne Bayern", "1LIVE", "Radio Bob", "bigFM") -> radio; names with
 * digits only ("Maroon 5") -> radio if a station has exactly that name, else Spotify;
 * everything else -> Spotify.
 */
object PlayRouter {
    enum class Route {
        /** "spiel Radio": the last station. */
        RADIO_RESUME,
        RADIO,
        /** Radio only for an exact station name, else Spotify. */
        RADIO_OR_SPOTIFY,
        SPOTIFY,
    }

    private val STATION_WORDS = setOf(
        "radio", "fm", "welle", "antenne", "sender", "swr", "wdr", "ndr", "mdr", "rbb", "dlf",
        "deutschlandfunk", "deutschlandradio", "bigfm", "ffh", "ffn", "rpr", "njoy", "dasding",
        "youfm", "egofm", "rockantenne", "radioeins", "hitradio", "klassikradio", "bbc", "einslive", "1live",
        "jamfm", "kissfm", "radiobob", "bayern", "hr", "br",
    )
    /** Broadcaster plus channel number: swr3, wdr2, ndr2, hr3, br24, bayern3, bremen4. */
    private val STATION_CODE = Regex("^(swr|wdr|ndr|mdr|hr|br|sr|rbb|bayern|bremen|mdrjump)\\d+$")
    private val RESUME_WORDS = setOf("radio", "dasradio", "radioan", "densender", "sender", "theradio")

    enum class Strength { NONE, WEAK, STRONG }

    /**
     * [stationQuery] = the parser's station text ("swr3", "bayern 3"); [knownStation]: a stored
     * station fits it; [artistScore]: score of the artist match (0 = none).
     */
    fun route(query: String, stationQuery: String, kind: SearchKind, knownStation: Boolean, artistScore: Double): Route {
        if (kind != SearchKind.ANY) return Route.SPOTIFY
        if (RadioWords.compact(stationQuery) in RESUME_WORDS) return Route.RADIO_RESUME
        if (knownStation) return Route.RADIO
        // An exactly known artist beats station words ("Radio Doria"); a fuzzy one does not.
        if (artistScore >= 0.99) return Route.SPOTIFY
        return when (stationLike(stationQuery)) {
            Strength.STRONG -> Route.RADIO
            Strength.WEAK -> if (artistScore > 0) Route.SPOTIFY else Route.RADIO_OR_SPOTIFY
            Strength.NONE -> Route.SPOTIFY
        }
    }

    fun stationLike(stationQuery: String): Strength {
        val tokens = RadioWords.tokens(stationQuery)
        if (tokens.isEmpty()) return Strength.NONE
        val compact = tokens.joinToString("")
        if (STATION_CODE.matches(compact) || compact.contains("1live") || compact.contains("einslive") ||
            compact.contains("sunshinelive")
        ) return Strength.STRONG
        if (tokens.any { it in STATION_WORDS && (it != "bayern" && it != "hr" && it != "br" || tokens.size > 1) }) return Strength.STRONG
        if (compact.length > 3 && compact.endsWith("fm")) return Strength.STRONG
        if (compact.any { it.isDigit() }) return Strength.WEAK
        return Strength.NONE
    }

    /** Lower case letters and digits, umlauts kept, split into words. */
    private object RadioWords {
        fun tokens(s: String): List<String> =
            s.lowercase().split(Regex("[^a-z0-9äöüß]+")).filter { it.isNotEmpty() }

        fun compact(s: String) = tokens(s).joinToString("")
    }
}
