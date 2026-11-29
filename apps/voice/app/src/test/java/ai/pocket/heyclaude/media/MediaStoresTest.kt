package ai.pocket.heyclaude.media

import ai.pocket.heyclaude.command.RadioBrowser
import ai.pocket.heyclaude.command.RadioBrowser.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure parts of MediaPrefs, StationStore, RadioBrowser, Volume, SleepTimer, MusicBrainz and ArtistStore. */
class MediaStoresTest {

    // ------------------------------------------------------------------ MediaPrefs

    @Test
    fun strategyParsing() {
        val s = Strategy.entries.associateBy { it.name }
        assertEquals(listOf(s["S1"], s["S2"], s["S4"], s["S3"]), MediaPrefs.parseStrategies(null))
        assertEquals(listOf(s["S1"], s["S2"], s["S4"], s["S3"]), MediaPrefs.parseStrategies(""))
        assertEquals(listOf(s["S2"], s["S1"]), MediaPrefs.parseStrategies("S2,S1"))
        assertEquals(listOf(s["S2"], s["S1"], s["S4"]), MediaPrefs.parseStrategies(" s2 ; S1  s4,"))
        assertEquals("duplicates and unknown names dropped", listOf(s["S3"], s["S1"]), MediaPrefs.parseStrategies("S3,x,S3,S9,s1"))
        assertEquals("nothing usable -> default", MediaPrefs.parseStrategies(null), MediaPrefs.parseStrategies("foo,bar"))
    }

    @Test
    fun nameLists() {
        assertEquals(listOf("Coldplay", "Die Ärzte"), MediaPrefs.parseNames(" Coldplay ;Die Ärzte;;Coldplay"))
        assertTrue(MediaPrefs.parseNames(null).isEmpty())
    }

    // ------------------------------------------------------------------ StationStore

    private val swr3 = Station("SWR3", "https://example.org/swr3", "https://example.org/swr3.png", 0, "DE")
    private val live = Station("1LIVE", "https://example.org/1live", null, 0, "DE")
    private val bob = Station("RADIO BOB!", "https://example.org/bob", null, 0, null)

    @Test
    fun stationsRoundTrip() {
        val list = listOf(StationStore.Entry(swr3, 3, 100L), StationStore.Entry(live, 1, 200L), StationStore.Entry(bob, 0, 300L))
        assertEquals(list, StationStore.decode(StationStore.encode(list)))
        assertTrue(StationStore.decode("garbage\nno\ttabs").isEmpty())
        val tab = Station("A\tB", "https://example.org/a", null, 0)
        assertEquals("A B", StationStore.decode(StationStore.encode(listOf(StationStore.Entry(tab, 1, 1)))).single().station.name)
    }

    @Test
    fun rememberCountsAndCaps() {
        var list = emptyList<StationStore.Entry>()
        list = StationStore.update(list, swr3, counted = true, nowMs = 1)
        list = StationStore.update(list, live, counted = true, nowMs = 2)
        list = StationStore.update(list, swr3.copy(url = "https://example.org/swr3-new"), counted = true, nowMs = 3)
        assertEquals(2, list.size)
        assertEquals("same name replaces the old address", "https://example.org/swr3-new", list[0].station.url)
        assertEquals(2, list[0].plays)
        list = StationStore.update(list, live, counted = false, nowMs = 4)
        assertEquals("next station does not count", 1, list[0].plays)
        for (i in 0 until 20) list = StationStore.update(list, Station("S$i", "https://example.org/$i", null, 0), true, 10L + i)
        assertEquals(StationStore.MAX, list.size)
        assertTrue("most played kept", list.any { it.station.name == "SWR3" })
    }

    @Test
    fun cyclingIsStable() {
        val list = listOf(StationStore.Entry(live, 1, 5), StationStore.Entry(swr3, 3, 1), StationStore.Entry(bob, 1, 9))
        val order = StationStore.rotation(list)
        assertEquals(listOf("SWR3", "1LIVE", "RADIO BOB!"), order.map { it.name })
        assertEquals(live, StationStore.step(order, swr3.url, 1))
        assertEquals(bob, StationStore.step(order, live.url, 1))
        assertEquals(swr3, StationStore.step(order, bob.url, 1))
        assertEquals(bob, StationStore.step(order, swr3.url, -1))
        assertEquals("unknown current -> first", swr3, StationStore.step(order, "https://other", 1))
        assertNull(StationStore.step(emptyList(), null, 1))
    }

    @Test
    fun storedStationMatching() {
        val list = listOf(StationStore.Entry(swr3, 3, 1), StationStore.Entry(live, 1, 2), StationStore.Entry(bob, 0, 3))
        assertEquals(swr3, StationStore.match(list, "swr3"))
        assertEquals(live, StationStore.match(list, "1 live"))
        assertEquals(bob, StationStore.match(list, "radio bob"))
        assertNull(StationStore.match(list, "swr1"))
        assertNull(StationStore.match(list, "queen"))
        assertNull(StationStore.match(list, ""))
    }

    // ------------------------------------------------------------------ RadioBrowser.pick

    @Test
    fun stationPick() {
        val list = listOf(
            Station("SWR3", "https://a", null, 5000, "DE"),
            Station("SWR3 Live", "https://b", null, 100, "DE"),
            Station("swr 3", "https://c", null, 9000, "US"),
            Station("Antenne Bayern", "https://d", null, 4000, "DE"),
            Station("Antenne Bayern", "https://e", null, 6000, "AT"),
        )
        assertEquals("exact, preferred country first", "https://a", RadioBrowser.pick(list, "swr3", strict = true, preferredCountry = "DE")?.url)
        assertEquals("without country: most votes", "https://c", RadioBrowser.pick(list, "swr3", strict = true, preferredCountry = null)?.url)
        assertEquals("https://d", RadioBrowser.pick(list, "antenne bayern", strict = false, preferredCountry = "DE")?.url)
        assertEquals("prefix", "https://b", RadioBrowser.pick(list, "swr3 li", strict = false, preferredCountry = "DE")?.url)
        assertNull("strict needs an exact name", RadioBrowser.pick(list, "swr", strict = true, preferredCountry = "DE"))
        assertNull("strict needs votes", RadioBrowser.pick(listOf(Station("Maroon 5", "https://x", null, 3)), "maroon 5", true, null))
        assertEquals("not strict: most voted in the country", "https://a", RadioBrowser.pick(list, "bayern", strict = false, preferredCountry = "DE")?.url)
        assertTrue(RadioBrowser.MIRRORS.size >= 4)
    }

    // ------------------------------------------------------------------ Volume, SleepTimer

    @Test
    fun volumeScale() {
        assertEquals(0, Volume.levelToIndex(0, 15))
        assertEquals(2, Volume.levelToIndex(1, 15))
        assertEquals(8, Volume.levelToIndex(5, 15))
        assertEquals(15, Volume.levelToIndex(10, 15))
        assertEquals(15, Volume.levelToIndex(42, 15))
        assertEquals(0, Volume.levelToIndex(-3, 15))
        assertEquals(1, Volume.levelToIndex(1, 5))
        assertEquals(0, Volume.indexToLevel(0, 15))
        assertEquals(1, Volume.indexToLevel(1, 25))
        assertEquals(10, Volume.indexToLevel(15, 15))
        for (level in 0..10) assertEquals(level, Volume.indexToLevel(Volume.levelToIndex(level, 15), 15))
        for (level in 0..10) assertEquals(level, Volume.indexToLevel(Volume.levelToIndex(level, 25), 25))
    }

    @Test
    fun fadeOut() {
        val f = SleepTimer.fadeLevels(12, 4)
        assertEquals(listOf(9, 6, 3, 0), f)
        assertTrue(SleepTimer.fadeLevels(0, 4).isEmpty())
        assertEquals(0, SleepTimer.fadeLevels(15, 12).last())
    }

    // ------------------------------------------------------------------ MusicBrainz

    @Test
    fun spotifyIdFromRelations() {
        val body = """{"relations":[{"type":"free streaming","url":{"resource":"https://open.spotify.com/artist/4gzpq5DPGxSnKTe4SA8HAU"}}]}"""
        assertEquals("4gzpq5DPGxSnKTe4SA8HAU", MusicBrainz.spotifyIdIn(body))
        assertEquals("4gzpq5DPGxSnKTe4SA8HAU", MusicBrainz.spotifyIdIn("https://open.spotify.com/intl-de/artist/4gzpq5DPGxSnKTe4SA8HAU?si=1"))
        assertNull(MusicBrainz.spotifyIdIn("""{"relations":[{"url":{"resource":"https://www.deezer.com/artist/892"}}]}"""))
        assertNull(MusicBrainz.spotifyIdIn("open.spotify.com/album/4gzpq5DPGxSnKTe4SA8HAU"))
    }

    @Test
    fun musicBrainzCandidate() {
        val list = listOf(
            MusicBrainz.Candidate("a", "Coldplay Tribute", 95),
            MusicBrainz.Candidate("b", "Coldplay", 100),
            MusicBrainz.Candidate("c", "Coldplay", 60),
        )
        assertEquals("b", MusicBrainz.pick(list, "coldplay")?.mbid)
        assertEquals("b", MusicBrainz.pick(list, "Coldplay")?.mbid)
        assertNull(MusicBrainz.pick(list, "Queen"))
        assertEquals("artist:\"Kings of Leon\" OR alias:\"Kings of Leon\"", MusicBrainz.searchQuery("Kings of \"Leon"))
    }

    // ------------------------------------------------------------------ ArtistStore

    @Test
    fun artistLists() {
        assertEquals(listOf("A", "B"), ArtistStore.parseList(listOf("# comment", " A ", "", "B")))
        assertEquals(listOf("Coldplay", "Rihanna"), ArtistStore.splitArtists("Coldplay, Rihanna"))
        assertEquals(listOf("David Guetta", "Sia"), ArtistStore.splitArtists("David Guetta feat. Sia"))
        assertEquals(listOf("Simon & Garfunkel"), ArtistStore.splitArtists("Simon & Garfunkel"))
        assertTrue(ArtistStore.splitArtists("Radio").isEmpty())
        var l = emptyList<String>()
        l = ArtistStore.remember(l, "Coldplay", 3)
        l = ArtistStore.remember(l, "Queen", 3)
        l = ArtistStore.remember(l, "coldplay", 3)
        assertEquals(listOf("coldplay", "Queen"), l)
        l = ArtistStore.remember(ArtistStore.remember(l, "ABBA", 3), "Adele", 3)
        assertEquals(listOf("Adele", "ABBA", "coldplay"), l)
        assertEquals(listOf("X", "adele", "ABBA"), ArtistStore.merge(listOf("X", "adele"), listOf("Adele", "ABBA", "Queen"), 3))
        val entries = ArtistStore.buildEntries(listOf("Queen", "Coldplay"), listOf("coldplay"), listOf("Die Ärzte"))
        assertEquals(listOf("Die Ärzte", "coldplay", "Queen"), entries.map { it.name })
        assertTrue(entries[0].boost > entries[1].boost && entries[1].boost > entries[2].boost)
        val more = ArtistStore.withLearned(entries, listOf("Queen", "Kraftklub", "die ärzte"))
        assertEquals(listOf("Queen", "Kraftklub", "Die Ärzte", "coldplay"), more.map { it.name })
        assertTrue("a favourite stays a favourite", more.first { it.name == "Die Ärzte" }.boost > more[0].boost)
    }
}
