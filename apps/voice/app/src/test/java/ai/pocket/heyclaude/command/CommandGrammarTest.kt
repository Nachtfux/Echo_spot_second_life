package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.command.Action.Alarm
import ai.pocket.heyclaude.command.Action.AlarmCancel
import ai.pocket.heyclaude.command.Action.DateQuery
import ai.pocket.heyclaude.command.Action.Help
import ai.pocket.heyclaude.command.Action.Mute
import ai.pocket.heyclaude.command.Action.Nevermind
import ai.pocket.heyclaude.command.Action.Next
import ai.pocket.heyclaude.command.Action.Pause
import ai.pocket.heyclaude.command.Action.Play
import ai.pocket.heyclaude.command.Action.RadioNext
import ai.pocket.heyclaude.command.Action.RadioResume
import ai.pocket.heyclaude.command.Action.RadioStop
import ai.pocket.heyclaude.command.Action.SleepTimer
import ai.pocket.heyclaude.command.Action.Snooze
import ai.pocket.heyclaude.command.Action.TimeQuery
import ai.pocket.heyclaude.command.Action.Timer
import ai.pocket.heyclaude.command.Action.TimerCancel
import ai.pocket.heyclaude.command.Action.TimerQuery
import ai.pocket.heyclaude.command.Action.Unmute
import ai.pocket.heyclaude.command.Action.Volume
import ai.pocket.heyclaude.command.Action.VolumeSet
import ai.pocket.heyclaude.command.Action.WeatherQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/** The word lists of the Vosk grammar pass ([CommandGrammar]). */
class CommandGrammarTest {

    private val de = CommandGrammar.words("de")
    private val en = CommandGrammar.words("en")

    @Test
    fun shape() {
        for (w in listOf(de, en)) {
            assertEquals(CommandGrammar.UNK, w.last())
            assertEquals("duplicates", w.size, w.toSet().size)
            val bad = w.filter { it.isEmpty() || it != it.lowercase() || it.any { c -> c.isWhitespace() || c == '"' } }
            assertTrue("bad words: $bad", bad.isEmpty())
        }
        assertTrue("German grammar has ${de.size} words", de.size in 400..700)
        assertTrue("English grammar has ${en.size} words", en.size in 250..450)
    }

    @Test
    fun json() {
        val j = CommandGrammar.json("de")
        assertTrue(j.startsWith("[\"alexa\", \""))
        assertTrue(j.endsWith(", \"[unk]\"]"))
        assertEquals(de, Regex("\"([^\"]*)\"").findAll(j).map { it.groupValues[1] }.toList())
        assertEquals(en, Regex("\"([^\"]*)\"").findAll(CommandGrammar.json("en")).map { it.groupValues[1] }.toList())
        assertEquals(de, CommandGrammar.words("fr"))       // unknown languages fall back like CommandParser.forLang
    }

    @Test
    fun germanContent() {
        val want = listOf(
            "timer", "wecker", "radio", "lautstärke", "ton", "musik", "wetter", "uhrzeit", "schlummern", "hilfe",
            "stopp", "stoppen", "pause", "ruhe", "an", "aus", "lösch", "brich", "ab", "weck", "mich", "lauter", "leiser",
            "nächster", "sender", "wie", "warm", "draußen", "spät", "morgen", "übermorgen", "heute",
            "sekunden", "minuten", "stunde", "viertelstunde", "eineinhalb", "zweieinhalb", "anderthalb",
            "uhr", "halb", "viertel", "dreiviertel", "vor", "nach", "mitternacht", "morgens", "abends",
            "montag", "sonntags", "werktags", "wochenende", "täglich", "jeden", "tag", "außer",
            "bitte", "den", "die", "das", "auf", "um", "für", "in", "mal", "schlaf", "stumm", "schalten",
        )
        assertEquals(emptyList<String>(), want.filter { it !in de })
        for (n in 0..100) assertTrue("number $n", de.any { GermanNumbers.parse(it) == n })
        // Names and the words that turned room talk into commands ("ja klar" -> "jacke na") stay out.
        for (w in listOf("queen", "bayern", "beatles", "spielmusik", "jacke", "schirm", "schon")) assertFalse(w, w in de)
    }

    @Test
    fun englishContent() {
        val want = listOf(
            "timer", "alarm", "radio", "volume", "sound", "music", "weather", "time", "snooze", "help",
            "stop", "pause", "cancel", "off", "on", "wake", "me", "up", "louder", "quieter", "next", "station",
            "what's", "what", "is", "it", "tomorrow", "today", "seconds", "minutes", "hour", "half", "quarter", "past",
            "o'clock", "am", "pm", "noon", "midnight", "monday", "sundays", "weekdays", "weekend", "every", "day",
            "please", "the", "a", "an", "for", "at", "to", "in", "sleep", "un", "mute", "never", "mind",
        )
        assertEquals(emptyList<String>(), want.filter { it !in en })
        for (n in 0..19) assertTrue("number $n", en.any { EnglishNumbers.parse(it) == n })
        for (n in 20..99) {
            val words = EnglishNumbers.joinCompounds(spellEnglish(n))
            assertTrue("number $n", spellEnglish(n).split(' ').all { it in en } && EnglishNumbers.parse(words) == n)
        }
        assertTrue("hundred" in en)
        for (w in listOf("queen", "bbc", "jacket", "umbrella")) assertFalse(w, w in en)
    }

    private fun spellEnglish(n: Int): String {
        val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")[n / 10 - 2]
        val units = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")[n % 10]
        return if (units.isEmpty()) tens else "$tens $units"
    }

    /** What the grammar pass can hear is enough for these commands: every word is in the grammar. */
    @Test
    fun germanCommandsFromGrammarWords() = assertTable(
        listOf<Pair<String, Any?>>(
            "timer fünf minuten" to Timer(300),
            "timer zwei minuten" to Timer(120),
            "timer eineinhalb minuten" to Timer(90),
            "timer siebenundvierzig minuten" to Timer(2820),
            "stell einen timer auf zehn minuten" to Timer(600),
            "timer stoppen" to TimerCancel,
            "brich den timer ab" to TimerCancel,
            "wie lange läuft der timer noch" to TimerQuery,
            "stopp" to Pause,
            "pause" to Pause,
            "ruhe" to Pause,
            "ton an" to Unmute,
            "stumm schalten" to Mute,
            "lautstärke fünf" to VolumeSet(5),
            "lauter" to Volume(2),
            "radio stopp" to RadioStop,
            "radio an" to RadioResume,
            "nächster sender" to RadioNext,
            "nächstes lied" to Next,
            "spiel musik" to Play,
            "lösch den wecker" to AlarmCancel,
            "wecker aus" to AlarmCancel,
            "weck mich morgen um halb sieben" to Alarm(6, 30),
            "weck mich werktags um viertel nach sechs" to Alarm(6, 15, Repeat.WEEKDAYS),
            "stell den wecker auf sieben uhr" to Alarm(7, 0),
            "schlummern" to Snooze(0),
            "schlaf timer dreißig minuten" to SleepTimer(1800),
            "wie spät ist es" to TimeQuery,
            "welcher tag ist morgen" to DateQuery(1),
            "wie warm ist es draußen" to WeatherQuery(0),
            "wie wird das wetter morgen" to WeatherQuery(1),
            "was kannst du" to Help,
            "vergiss es" to Nevermind,
        ),
    ) { text -> outsideGrammar(text, de) ?: GermanParser.parse(text) }

    @Test
    fun englishCommandsFromGrammarWords() = assertTable(
        listOf<Pair<String, Any?>>(
            "set a timer for five minutes" to Timer(300),
            "timer twenty five minutes" to Timer(1500),
            "cancel the timer" to TimerCancel,
            "how much time is left" to TimerQuery,
            "stop" to Pause,
            "pause" to Pause,
            "un mute" to Unmute,
            "louder" to Volume(2),
            "volume five" to VolumeSet(5),
            "radio off" to RadioStop,
            "next station" to RadioNext,
            "wake me up at seven every weekday" to Alarm(7, 0, Repeat.WEEKDAYS),
            "wake me up at half past six" to Alarm(6, 30),
            "stop the alarm" to AlarmCancel,
            "snooze" to Snooze(0),
            "sleep timer thirty minutes" to SleepTimer(1800),
            "what time is it" to TimeQuery,
            "what's the weather tomorrow" to WeatherQuery(1),
            "what can you do" to Help,
            "never mind" to Nevermind,
        ),
    ) { text -> outsideGrammar(text, en) ?: EnglishParser.parse(text) }

    private fun outsideGrammar(text: String, grammar: List<String>): String? =
        text.split(' ').filter { it !in grammar }.takeIf { it.isNotEmpty() }?.let { "not in grammar: $it" }

    // ---------------------------------------------------------------- model vocabulary

    /**
     * Vosk drops grammar words that are not in the model. Runs when the model is where
     * ./install.sh puts it (downloads/vosk-model-small-*-0.15[.zip]) or in a folder of
     * $VOSK_MODELS; skipped otherwise.
     */
    @Test
    fun germanWordsAreInTheModel() = checkVocabulary("de", "vosk-model-small-de-0.15")

    @Test
    fun englishWordsAreInTheModel() = checkVocabulary("en", "vosk-model-small-en-us-0.15")

    private fun checkVocabulary(lang: String, model: String) {
        val vocab = ModelVocabulary.load(model)
        assumeTrue("$model not found in downloads/ or \$VOSK_MODELS", vocab != null)
        val missing = CommandGrammar.words(lang).filter { it !in vocab!! }
        assertTrue("not in $model: $missing", missing.isEmpty())
    }
}

/** The word list of a Vosk model: the input symbol table embedded in graph/Gr.fst (OpenFST binary). */
internal object ModelVocabulary {
    private const val FST_MAGIC = 2125659606
    private const val SYMBOLS_MAGIC = 2125658996

    fun load(model: String): Set<String>? {
        val path = "$model/graph/Gr.fst"
        for (dir in searchDirs()) {
            val file = File(dir, path)
            if (file.isFile) return file.inputStream().use { read(it) }
            val zip = File(dir, "$model.zip")
            if (zip.isFile) ZipFile(zip).use { z -> z.getEntry(path)?.let { e -> return z.getInputStream(e).use { read(it) } } }
        }
        return null
    }

    private fun searchDirs(): List<File> {
        val dirs = ArrayList<File>()
        System.getenv("VOSK_MODELS")?.split(File.pathSeparatorChar)?.filter { it.isNotEmpty() }?.forEach { dirs.add(File(it)) }
        var d: File? = File("").absoluteFile
        repeat(6) {
            d?.let { dirs.add(File(it, "downloads")) }
            d = d?.parentFile
        }
        return dirs
    }

    private fun read(input: InputStream): Set<String> {
        val r = LittleEndian(DataInputStream(BufferedInputStream(input, 1 shl 16)))
        check(r.int() == FST_MAGIC) { "no OpenFST file" }
        r.string()                                      // fst type ("ngram")
        r.string()                                      // arc type
        r.int()                                         // version
        val flags = r.int()
        repeat(4) { r.long() }                          // properties, start, states, arcs
        check(flags and 1 != 0) { "no input symbols" }
        check(r.int() == SYMBOLS_MAGIC) { "no symbol table" }
        r.string()                                      // table name
        r.long()                                        // available key
        val n = r.long().toInt()
        val words = HashSet<String>(n * 2)
        repeat(n) {
            words.add(r.string())
            r.long()                                    // key
        }
        return words
    }

    private class LittleEndian(private val input: DataInputStream) {
        fun int(): Int = Integer.reverseBytes(input.readInt())
        fun long(): Long = java.lang.Long.reverseBytes(input.readLong())
        fun string(): String = ByteArray(int()).also { input.readFully(it) }.toString(Charsets.UTF_8)
    }
}
