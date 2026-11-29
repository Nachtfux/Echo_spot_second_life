package ai.pocket.heyclaude.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Misheard artist names -> the right artist, everyday phrases -> no artist. Runs against the
 * real seed list (assets/artists/seed.txt), so a new seed is checked as well.
 */
class ArtistMatcherTest {

    companion object {
        private val seed: List<String> by lazy {
            val f = listOf("src/main/assets/artists/seed.txt", "app/src/main/assets/artists/seed.txt").map { File(it) }.first { it.isFile }
            ArtistStore.parseList(f.readLines())
        }
        private val entries by lazy { ArtistStore.buildEntries(seed, emptyList(), emptyList()) }

        /** Heard (German or English Vosk) -> meant. */
        val MISHEARD = listOf(
            "king of lienz" to "Kings of Leon",
            "kings of leon" to "Kings of Leon",
            "kohl play" to "Coldplay",
            "cold play" to "Coldplay",
            "die toten hosen" to "Die Toten Hosen",
            "toten hosen" to "Die Toten Hosen",
            "die ärzte" to "Die Ärzte",
            "die aerzte" to "Die Ärzte",
            "helene fischer" to "Helene Fischer",
            "helen fischer" to "Helene Fischer",
            "imagine dragon" to "Imagine Dragons",
            "linking park" to "Linkin Park",
            "ed schiran" to "Ed Sheeran",
            "ed shiran" to "Ed Sheeran",
            "red hot chili pepper" to "Red Hot Chili Peppers",
            "beyonse" to "Beyoncé",
            "beyonce" to "Beyoncé",
            "metallika" to "Metallica",
            "depesch mode" to "Depeche Mode",
            "taylor swift" to "Taylor Swift",
            "tailor swift" to "Taylor Swift",
            "pink floid" to "Pink Floyd",
            "maikel jackson" to "Michael Jackson",
            "michael jackson" to "Michael Jackson",
            "herbert grönemeier" to "Herbert Grönemeyer",
            "grönemeyer" to "Herbert Grönemeyer",
            "ramm stein" to "Rammstein",
            "rammstein" to "Rammstein",
            "billy eilish" to "Billie Eilish",
            "dua lipa" to "Dua Lipa",
            "bon jowi" to "Bon Jovi",
            "guns and roses" to "Guns N' Roses",
            "simon und garfunkel" to "Simon & Garfunkel",
            "udo lindenberg" to "Udo Lindenberg",
            "lady gaga" to "Lady Gaga",
            "bruno mars" to "Bruno Mars",
            "justin biber" to "Justin Bieber",
            "the weekend" to "The Weeknd",
            "maroon fünf" to "Maroon 5",
            "u zwei" to "U2",
            "one republic" to "OneRepublic",
            "fantastischen vier" to "Die Fantastischen Vier",
            "peter fox" to "Peter Fox",
            "mark forster" to "Mark Forster",
            "sarah conner" to "Sarah Connor",
            "andrea berg" to "Andrea Berg",
            "a b b a" to "ABBA",
            "queen" to "Queen",
            "nirwana" to "Nirvana",
            "eminem" to "Eminem",
            "avicii" to "Avicii",
            "daft punk" to "Daft Punk",
            "the beatles" to "The Beatles",
            "beatles" to "The Beatles",
        )

        /** Play requests and room talk that must stay as they are. */
        val NO_ARTIST = listOf(
            "entspannte musik", "musik zum einschlafen", "etwas ruhiges", "die charts", "die neuesten hits",
            "kinderlieder", "weihnachtslieder", "meine playlist", "meine lieblingslieder", "was schönes",
            "irgendwas", "gute laune musik", "musik zum kochen", "die nachrichten", "ein hörbuch",
            "einen podcast", "klassische musik", "jazz zum abendessen", "schlager", "rockmusik",
            "deutschen rap", "achtziger hits", "neunziger musik", "partymusik", "musik für die küche",
            "guten morgen", "wie spät ist es", "ich weiß nicht", "das ist gut", "was machst du",
            "kannst du das", "noch einmal", "mach mal lauter", "das lied von gestern", "den song von vorhin",
            "etwas zum tanzen", "lieder zum mitsingen", "ruhige klaviermusik", "regengeräusche", "meditation",
            "relax music", "something calm", "my playlist", "the news", "good morning", "some jazz",
            "music for sleeping", "workout music", "top hits", "christmas songs", "das wetter", "fußball",
            "einkaufsliste", "der kaffee ist fertig", "komm mal her", "wo ist mein handy", "hallo",
            "dankeschön", "tschüss", "bis später", "na klar", "gute nacht",
            "sonne", "regen", "liebe", "sommer", "winter", "freunde", "kaffee", "zeit", "leben", "herz",
            "nacht", "himmel", "feuer", "wasser", "sterne", "engel", "träume", "frieden", "glück", "heimat",
            "was von früher", "etwas fröhliches", "das neue album", "musik zum aufwachen", "die besten songs",
            "lieder aus den achtzigern", "mein lieblingslied", "das lied aus der werbung", "irgendwas mit gitarre",
            "volksmusik", "kirchenmusik", "filmmusik", "hörspiel für kinder", "die sendung mit der maus",
            "einschlafmusik", "geburtstagslied", "happy birthday", "stille nacht", "oh tannenbaum",
        )
    }

    private fun corrected(heard: String) = ArtistMatcher.match(listOf(heard), entries)?.name

    @Test
    fun seedHasTheArtistsOfTheTable() {
        val keys = entries.map { it.key }.toSet()
        val missing = MISHEARD.map { it.second }.distinct().filter { ArtistMatcher.Entry(it).key !in keys }
        assertTrue("seed lacks: $missing", missing.isEmpty())
        assertTrue("seed has ${seed.size} names", seed.size in 1000..3000)
    }

    @Test
    fun misheardNamesAreCorrected() {
        val bad = MISHEARD.mapNotNull { (heard, want) ->
            val m = ArtistMatcher.match(listOf(heard), entries)
            if (m?.name == want) null else "'$heard': want '$want', got ${m?.let { "'${it.name}' %.3f".format(it.score) }} ${explain(heard)}"
        }
        assertTrue("${bad.size} of ${MISHEARD.size} wrong:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun everydayPhrasesMatchNoArtist() {
        val bad = NO_ARTIST.mapNotNull { heard ->
            ArtistMatcher.match(listOf(heard), entries)?.let { "'$heard' -> '${it.name}' %.3f (margin %.3f)".format(it.score, it.margin) }
        }
        assertTrue("${bad.size} of ${NO_ARTIST.size} matched:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Artists that may be missing from the seed: either found as themselves or left alone. */
    @Test
    fun lesserKnownArtistsAreNotTurnedIntoOthers() {
        val names = listOf(
            "giant rooks", "faber", "provinz", "betterov", "paula hartmann", "nina chuba", "ski aggu", "zartmann",
            "jeremias", "majan", "kaffkiez", "edwin rosen", "lea", "badmómzjay", "domiziana", "sondaschule",
            "von wegen lisbeth", "kettcar", "tocotronic", "element of crime", "annett louisan", "joris",
        )
        val bad = names.mapNotNull { heard ->
            val m = ArtistMatcher.match(listOf(heard), entries) ?: return@mapNotNull null
            if (ArtistMatcher.normalize(m.name) == ArtistMatcher.normalize(heard)) null
            else "'$heard' -> '${m.name}' %.3f".format(m.score)
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun alternativesHelpWhenTheFirstReadingIsWrong() {
        val m = ArtistMatcher.match(listOf("kinderlieder", "kings of lienz"), entries)
        assertEquals("Kings of Leon", m?.name)
        assertEquals("an exact first reading wins", "Queen", ArtistMatcher.match(listOf("queen", "green"), entries)?.name)
    }

    @Test
    fun learnedNamesWin() {
        val withLearned = ArtistStore.buildEntries(seed, listOf("Kraftklub"), emptyList())
        assertEquals("Kraftklub", ArtistMatcher.match(listOf("kraft club"), withLearned)?.name)
    }

    @Test
    fun normalizing() {
        assertEquals("guns and roses", ArtistMatcher.normalize("Guns N' Roses"))
        assertEquals("simon and garfunkel", ArtistMatcher.normalize("Simon & Garfunkel"))
        assertEquals("simon and garfunkel", ArtistMatcher.normalize("simon und garfunkel"))
        assertEquals("beyonce", ArtistMatcher.normalize("Beyoncé"))
        assertEquals("die arzte", ArtistMatcher.normalize("Die Ärzte"))
        assertEquals("blink 182", ArtistMatcher.normalize("Blink-182"))
        assertEquals("strasse", ArtistMatcher.normalize("Straße"))
        assertNull(ArtistMatcher.match(listOf(""), entries))
        assertNull(ArtistMatcher.match(listOf("queen"), emptyList()))
    }

    @Test
    fun jaroWinkler() {
        assertEquals(1.0, ArtistMatcher.jaroWinkler("abc", "abc"), 1e-9)
        assertEquals(0.0, ArtistMatcher.jaroWinkler("abc", ""), 1e-9)
        assertEquals(0.961, ArtistMatcher.jaroWinkler("martha", "marhta"), 0.001)
        assertEquals(0.840, ArtistMatcher.jaroWinkler("dwayne", "duane"), 0.001)
        assertEquals(0.813, ArtistMatcher.jaroWinkler("dixon", "dicksonx"), 0.001)
    }

    @Test
    fun koelnerPhonetik() {
        assertEquals("65752682", Phonetics.koelner("Müller-Lüdenscheidt"))
        assertEquals("3412", Phonetics.koelner("Wikipedia"))
        assertEquals(Phonetics.koelner("Meier"), Phonetics.koelner("Mayr"))
        assertEquals(Phonetics.koelner("Schmidt"), Phonetics.koelner("Schmitt"))
    }

    @Test
    fun doubleMetaphone() {
        assertEquals("SM0" to "XMT", Phonetics.doubleMetaphone("Smith"))
        assertEquals("XMT" to "SMT", Phonetics.doubleMetaphone("Schmidt"))
        assertEquals("NT" to "NT", Phonetics.doubleMetaphone("Knight"))
        assertEquals("HS", Phonetics.doubleMetaphone("Jose").first)
        assertEquals("KLTPL", Phonetics.doubleMetaphone("Coldplay").first)
        assertEquals("KLPL", Phonetics.doubleMetaphone("kohl play").first)
        assertEquals(Phonetics.doubleMetaphone("Philips").first, Phonetics.doubleMetaphone("Filips").first)
    }

    private fun explain(heard: String): String {
        val q = ArtistMatcher.forms(heard, numbers = true)
        val top = entries.map { it.name to ArtistMatcher.score(q, it.forms) }.sortedByDescending { it.second }.take(3)
        return top.joinToString(", ") { "%s %.3f".format(it.first, it.second) }
    }
}
