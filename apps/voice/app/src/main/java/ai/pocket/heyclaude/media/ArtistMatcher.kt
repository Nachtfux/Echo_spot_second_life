package ai.pocket.heyclaude.media

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Corrects artist names that the offline recognizer misheard ("king of lienz" -> "Kings of Leon",
 * "kohl play" -> "Coldplay"). Each comparison takes the better of the spelling (Jaro-Winkler)
 * and the sound (Kölner Phonetik / Double Metaphone codes; may lift the spelling score by at
 * most [PHONETIC_LIFT], less for short words):
 *  - several words on both sides: word by word (token alignment), so a shared first name alone
 *    ("Herbert …") is not enough;
 *  - one word on a side: the letters without spaces ("kohl play" ~ "coldplay"), and a single
 *    word also against the last word of a name by spelling ("grönemeyer" -> "Herbert Grönemeyer").
 * A name is accepted when the best score reaches [ACCEPT] (more for short texts) and leads the
 * runner-up by [MARGIN]. Leading articles ("the", "die", …) are set aside before comparing.
 */
object ArtistMatcher {
    /**
     * Minimum score of the best name. Tuned in ArtistMatcherTest: everyday phrases score at most
     * about 0.90 against the seed, the misheard names of its table at least about 0.93.
     */
    const val ACCEPT = 0.92
    /** Extra score needed when the heard text has at most [SHORT_LEN] letters. */
    const val SHORT_EXTRA = 0.05
    const val SHORT_LEN = 5
    /** Minimum lead of the best name over the second best. */
    const val MARGIN = 0.03
    /** Phonetic similarity may lift a score at most this far above the spelling similarity… */
    private const val PHONETIC_LIFT = 0.10
    /** …and less for short words, where sound-alikes are many ("winter" ~ "wind"). */
    private const val PHONETIC_LIFT_SHORT = 0.07
    private const val SHORT_WORD = 6
    private const val ARTICLE_PENALTY = 0.02
    /** A surname alone is a little less certain than the full name. */
    private const val SURNAME_PENALTY = 0.05
    /** Per letter of length difference beyond one, when single words are compared ("winter" vs "wind"). */
    private const val LENGTH_PENALTY = 0.02
    /** Only identical letters score 1. */
    private const val MAX_FUZZY = 0.99
    /** Scores below this cannot decide anything: the phonetic codes are skipped (speed). */
    private const val FAR_BELOW = 0.78

    private val ARTICLES = setOf("the", "die", "der", "das")
    /**
     * Words of play requests that name no artist (genres, moods, "musik", "hits"): a text made
     * only of these is never corrected, only matched exactly ("schlager" is not "Slayer").
     */
    private val GENERIC = setOf(
        "musik", "music", "lieder", "lied", "songs", "song", "hits", "hit", "charts", "schlager", "rock", "pop",
        "jazz", "klassik", "classic", "classical", "techno", "house", "rap", "hiphop", "metal", "blues", "soul",
        "funk", "reggae", "country", "folk", "punk", "oper", "opera", "disco", "electro", "elektro", "dance",
        "chill", "chillout", "lounge", "ambient", "party", "radio", "playlist", "podcast", "horbuch", "hoerbuch",
        "nachrichten", "news", "rockmusik", "popmusik", "partymusik", "kinderlieder", "weihnachtslieder",
        "weihnachtsmusik", "entspannung", "meditation", "relax", "etwas", "was", "irgendwas", "mal", "mein",
        "meine", "meinen", "my", "some", "something", "and", "von", "of", "zum", "zur", "fur", "for", "mit",
        "with", "ein", "eine", "einen", "gute", "laune", "neue", "neuen", "neuesten", "besten", "top", "alte",
        "alten", "deutsche", "deutschen", "deutschrap", "englische", "ruhige", "ruhiges", "ruhig", "entspannte",
    )
    private val NUMBERS = mapOf(
        "zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
        "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10", "eleven" to "11",
        "twelve" to "12", "twenty" to "20", "fifty" to "50", "hundred" to "100",
        "null" to "0", "eins" to "1", "zwei" to "2", "drei" to "3", "vier" to "4", "funf" to "5",
        "sechs" to "6", "sieben" to "7", "acht" to "8", "neun" to "9", "zehn" to "10", "elf" to "11",
        "zwolf" to "12", "zwanzig" to "20", "funfzig" to "50", "hundert" to "100",
    )

    data class Match(val name: String, val score: Double, val margin: Double, val heard: String)

    /** One word with its phonetic codes. */
    class Word internal constructor(val text: String) {
        val koelner: String = Phonetics.koelner(text)
        val metaphone: Pair<String, String> = Phonetics.doubleMetaphone(text)
    }

    /** One way to write a name or a heard text, with everything the scoring needs. */
    class Form internal constructor(val text: String, val article: Boolean) {
        val compact: String = text.replace(" ", "")
        val words: List<Word> = text.split(' ').filter { it.isNotEmpty() }.map { Word(it) }
        /** The whole text as one word (codes of the joined letters). */
        val whole: Word = if (words.size == 1) words[0] else Word(compact)
    }

    /** A known name; [boost] favours learned names and favourites slightly. */
    class Entry(val name: String, val boost: Double = 0.0) {
        val forms: List<Form> = ArtistMatcher.forms(name, numbers = false)
        val key: String = forms.firstOrNull()?.compact.orEmpty()
    }

    /** Lower case, no accents (ß -> ss), "&"/"+"/"und"/"n" -> "and", only letters, digits and single spaces. */
    fun normalize(s: String): String {
        val t = Normalizer.normalize(
            s.lowercase().replace("ß", "ss").replace("&", " and ").replace("+", " and "),
            Normalizer.Form.NFD,
        ).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
        if (t.isEmpty()) return t
        return t.split(' ').joinToString(" ") { if (it == "und" || it == "n") "and" else it }
    }

    /** Comparable forms: article set aside (flagged), and for heard texts also number words as digits. */
    internal fun forms(s: String, numbers: Boolean): List<Form> {
        val base = normalize(s)
        if (base.isEmpty()) return emptyList()
        val variants = linkedSetOf(base)
        if (numbers) variants += base.split(' ').joinToString(" ") { NUMBERS[it] ?: it }
        return variants.map { v ->
            val words = v.split(' ')
            if (words.size > 1 && words[0] in ARTICLES) Form(words.drop(1).joinToString(" "), article = true)
            else Form(v, article = false)
        }
    }

    /** Best known name for any of [heard] (the recognizer's text first, then its alternatives), or null. */
    fun match(heard: List<String>, entries: List<Entry>): Match? {
        var best: Match? = null
        for (h in heard.distinct()) {
            val m = matchOne(h, entries) ?: continue
            if (m.score >= 1.0) return m
            if (best == null || m.score > best.score) best = m
        }
        return best
    }

    /** Scores [heard] against every entry; null when no name is clearly the one meant. */
    fun matchOne(heard: String, entries: List<Entry>): Match? {
        val qs = forms(heard, numbers = true)
        if (qs.isEmpty() || entries.isEmpty()) return null
        var top: Entry? = null
        var topScore = 0.0
        var second = 0.0
        for (e in entries) {
            val raw = score(qs, e.forms)
            val sc = if (raw >= 1.0) 1.0 else min(MAX_FUZZY, raw + e.boost)
            if (sc > topScore) {
                if (top == null || top.key != e.key) second = topScore
                top = e
                topScore = sc
            } else if (sc > second && top?.key != e.key) {
                second = sc
            }
        }
        val t = top ?: return null
        if (topScore >= 1.0) return Match(t.name, topScore, topScore - second, heard)
        if (qs[0].words.all { it.text in GENERIC }) return null
        val need = ACCEPT + if (qs[0].compact.length <= SHORT_LEN) SHORT_EXTRA else 0.0
        if (topScore < need || topScore - second < MARGIN) return null
        return Match(t.name, topScore, topScore - second, heard)
    }

    /** Best score over all form pairs. */
    fun score(heard: List<Form>, name: List<Form>): Double {
        var best = 0.0
        for (q in heard) for (n in name) best = max(best, score(q, n))
        return best
    }

    fun score(q: Form, n: Form): Double {
        val articlePenalty = if (q.article != n.article) ARTICLE_PENALTY else 0.0
        if (q.compact == n.compact) return 1.0 - articlePenalty
        val s = if (q.words.size >= 2 && n.words.size >= 2) severalWords(q, n) else oneWord(q, n)
        return min(MAX_FUZZY, s) - articlePenalty
    }

    /** Word by word; [jaro] of the joined letters (no prefix bonus) catches words split differently. */
    private fun severalWords(q: Form, n: Form): Double {
        if (!lengthsFit(q.compact, n.compact)) return 0.0
        val aligned = min(directed(q.words, n.words), directed(n.words, q.words))
        return max(aligned, jaro(q.compact, n.compact))
    }

    private fun oneWord(q: Form, n: Form): Double {
        var best = 0.0
        if (lengthsFit(q.compact, n.compact)) {
            val extra = maxOf(0, abs(q.compact.length - n.compact.length) - 1)
            best = similarity(q.whole, n.whole, q.compact, n.compact) - extra * LENGTH_PENALTY
        }
        // A surname alone: spelling only, sound-alike surnames are too many.
        if (q.words.size == 1 && n.words.size >= 2 && q.compact.length >= 5) {
            best = max(best, jaroWinkler(q.compact, n.words.last().text) - SURNAME_PENALTY)
        }
        return best
    }

    private fun lengthsFit(a: String, b: String): Boolean {
        val short = min(a.length, b.length)
        return short > 0 && short.toDouble() / max(a.length, b.length) >= 0.55
    }

    /** Spelling, lifted by the sound when the phonetic codes agree. */
    private fun similarity(a: Word, b: Word, aText: String, bText: String): Double {
        val spelling = jaroWinkler(aText, bText)
        val lift = if (max(aText.length, bText.length) <= SHORT_WORD) PHONETIC_LIFT_SHORT else PHONETIC_LIFT
        if (spelling + lift < FAR_BELOW) return spelling
        return max(spelling, min(phonetic(a, b), spelling + lift))
    }

    /** Similarity of the phonetic codes; a code of one sound says too little. */
    private fun phonetic(a: Word, b: Word): Double {
        var best = 0.0
        if (a.koelner.length >= 2 && b.koelner.length >= 2) best = jaroWinkler(a.koelner, b.koelner)
        val (a1, a2) = a.metaphone
        val (b1, b2) = b.metaphone
        if (a1.length >= 2 && b1.length >= 2) {
            best = max(best, jaroWinkler(a1, b1))
            best = max(best, jaroWinkler(a2, b2))
            best = max(best, jaroWinkler(a1, b2))
            best = max(best, jaroWinkler(a2, b1))
        }
        return best
    }

    /**
     * Every word of [from] to its best partner in [to], weighted by length. Taking the weaker of
     * both directions makes missing or extra words count.
     */
    private fun directed(from: List<Word>, to: List<Word>): Double {
        var sum = 0.0
        var weight = 0.0
        for (w in from) {
            var best = 0.0
            for (u in to) best = max(best, if (w.text == u.text) 1.0 else similarity(w, u, w.text, u.text))
            sum += best * w.text.length
            weight += w.text.length
        }
        return if (weight == 0.0) 0.0 else sum / weight
    }

    /** Jaro similarity (no prefix bonus). */
    fun jaro(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val window = max(0, max(a.length, b.length) / 2 - 1)
        val aHit = BooleanArray(a.length)
        val bHit = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            val lo = max(0, i - window)
            val hi = min(b.length - 1, i + window)
            for (j in lo..hi) {
                if (bHit[j] || a[i] != b[j]) continue
                aHit[i] = true
                bHit[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0.0
        var transpositions = 0
        var k = 0
        for (i in a.indices) {
            if (!aHit[i]) continue
            while (!bHit[k]) k++
            if (a[i] != b[k]) transpositions++
            k++
        }
        val m = matches.toDouble()
        return (m / a.length + m / b.length + (m - transpositions / 2.0) / m) / 3.0
    }

    /** Jaro-Winkler similarity (prefix scale 0.1, at most 4 prefix letters). */
    fun jaroWinkler(a: String, b: String): Double {
        val j = jaro(a, b)
        if (j >= 1.0 || j == 0.0) return j
        var prefix = 0
        while (prefix < min(4, min(a.length, b.length)) && a[prefix] == b[prefix]) prefix++
        return j + prefix * 0.1 * (1 - j)
    }
}
