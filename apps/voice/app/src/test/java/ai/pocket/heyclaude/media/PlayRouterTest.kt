package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.command.GermanParser
import ai.pocket.heyclaude.command.SearchKind
import ai.pocket.heyclaude.media.PlayRouter.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "spiel X": radio or Spotify, decided without the network. */
class PlayRouterTest {

    private fun route(spoken: String, known: Boolean = false, artist: Double = 0.0, kind: SearchKind = SearchKind.ANY) =
        PlayRouter.route(spoken, GermanParser.stationQuery(spoken), kind, known, artist)

    @Test
    fun table() {
        val cases = listOf(
            // station-like -> radio
            "swr drei" to Route.RADIO,
            "s w r drei" to Route.RADIO,
            "swr3" to Route.RADIO,
            "wdr zwei" to Route.RADIO,
            "eins live" to Route.RADIO,
            "1live" to Route.RADIO,
            "bayern drei" to Route.RADIO,
            "antenne bayern" to Route.RADIO,
            "radio bob" to Route.RADIO,
            "big fm" to Route.RADIO,
            "bigfm" to Route.RADIO,
            "ndr zwei" to Route.RADIO,
            "hr drei" to Route.RADIO,
            "deutschlandfunk" to Route.RADIO,
            "rock antenne" to Route.RADIO,
            "sunshine live" to Route.RADIO,
            "energy fm" to Route.RADIO,
            "radio" to Route.RADIO_RESUME,
            "das radio" to Route.RADIO_RESUME,
            // digits only: radio when a station has exactly that name, else Spotify
            "maroon fünf" to Route.RADIO_OR_SPOTIFY,
            "blink hundert" to Route.RADIO_OR_SPOTIFY,
            // everything else -> Spotify, without a lookup first
            "queen" to Route.SPOTIFY,
            "coldplay" to Route.SPOTIFY,
            "die toten hosen" to Route.SPOTIFY,
            "radiohead" to Route.SPOTIFY,
            "walking on sunshine" to Route.SPOTIFY,
            "fritz kalkbrenner" to Route.SPOTIFY,
            "bayern" to Route.SPOTIFY,
            "entspannte musik" to Route.SPOTIFY,
            "helene fischer" to Route.SPOTIFY,
        )
        val bad = cases.filter { (q, want) -> route(q) != want }.map { (q, want) -> "'$q': want $want, got ${route(q)}" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun knownStationWins() {
        assertEquals(Route.RADIO, route("jazz radio berlin", known = true))
        assertEquals(Route.RADIO, route("klassik", known = true))
    }

    @Test
    fun exactArtistBeatsStationWords() {
        assertEquals(Route.SPOTIFY, route("radio doria", artist = 1.0))
        assertEquals("a fuzzy artist does not", Route.RADIO, route("radio doria", artist = 0.93))
        assertEquals("digits plus artist -> Spotify", Route.SPOTIFY, route("maroon fünf", artist = 0.95))
        assertEquals(Route.SPOTIFY, route("u zwei", artist = 1.0))
    }

    @Test
    fun explicitKindIsAlwaysSpotify() {
        assertEquals(Route.SPOTIFY, route("swr drei", kind = SearchKind.ALBUM))
        assertEquals(Route.SPOTIFY, route("radio", kind = SearchKind.PLAYLIST))
    }

    @Test
    fun strength() {
        assertEquals(PlayRouter.Strength.STRONG, PlayRouter.stationLike("swr3"))
        assertEquals(PlayRouter.Strength.WEAK, PlayRouter.stationLike("maroon 5"))
        assertEquals(PlayRouter.Strength.NONE, PlayRouter.stationLike("queen"))
        assertEquals(PlayRouter.Strength.NONE, PlayRouter.stationLike(""))
    }
}
