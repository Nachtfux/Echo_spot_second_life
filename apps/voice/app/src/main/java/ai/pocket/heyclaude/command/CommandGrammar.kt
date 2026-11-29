package ai.pocket.heyclaude.command

/**
 * Closed word lists for Vosk's grammar second pass in [VoskRecognizer]: the words [GermanParser]
 * and [EnglishParser] need for a command WITHOUT a free-form name (timer, alarm, volume, radio
 * control, music control, time/date/weather, help), plus [UNK] for everything else. Artist, song
 * and station names stay with the unconstrained first pass ([GrammarPass.judge] never takes a
 * PlaySearch or Radio(station) from the grammar text).
 *
 * Vosk only allows words of the model's vocabulary in a grammar (vosk-model-small-de-0.15,
 * vosk-model-small-en-us-0.15; words.txt is embedded in graph/Gr.fst). The lists below were
 * checked against those vocabularies; CommandGrammarTest repeats the check when the models are
 * in downloads/. Words the models only know as two words ("schlaf timer", "stumm schalten",
 * "un mute") are listed as their parts; the parsers' joins put them together again.
 */
internal object CommandGrammar {
    const val UNK = "[unk]"

    /** Grammar words of a command language, [UNK] last. */
    fun words(lang: String): List<String> = if (lang == "en") english else german

    /** Vosk grammar JSON: `["timer", "fünf", …, "[unk]"]` (Recognizer(model, rate, grammar)). */
    fun json(lang: String): String = if (lang == "en") englishJson else germanJson

    private val german: List<String> by lazy { build(GERMAN_WORDS + germanNumbers()) }
    private val english: List<String> by lazy { build(ENGLISH_WORDS + ENGLISH_NUMBERS) }
    private val germanJson: String by lazy { toJson(german) }
    private val englishJson: String by lazy { toJson(english) }

    private fun build(lines: List<String>): List<String> =
        (lines.flatMap { it.split(' ') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() } - UNK)
            .distinct() + UNK

    private fun toJson(words: List<String>): String = words.joinToString(", ", "[", "]") { w ->
        "\"" + w.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }

    // ---------------------------------------------------------------- German

    /** 0..99 as Vosk writes them ("fünfundzwanzig"), "hundert", and the halves ("zweieinhalb"). */
    private fun germanNumbers(): List<String> {
        val stems = listOf("ein", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun")
        val teens = listOf(
            "zehn", "elf", "zwölf", "dreizehn", "vierzehn", "fünfzehn", "sechzehn", "siebzehn", "achtzehn", "neunzehn",
        )
        val tens = listOf("zwanzig", "dreißig", "vierzig", "fünfzig", "sechzig", "siebzig", "achtzig", "neunzig")
        val compounds = tens.flatMap { t -> stems.map { u -> u + "und" + t } }
        val halves = (stems + listOf("zehn", "elf")).map { it + "einhalb" }
        return listOf("null", "eins", "eine", "einen", "einer", "einem", "zwo", "hundert") +
            stems + teens + tens + compounds + halves
    }

    private val GERMAN_WORDS = listOf(
        // wake-word residue and fillers the parser trims
        "alexa jarvis claude hey hallo okay ok bitte mal doch also äh ähm und so ja na jetzt sofort danke dankeschön schön",
        "kannst könntest würdest du mir ich möchte gern gerne will würde hätte lass uns sag sage zeig",
        "der die das den dem des ein auf um für in im am an zu zum zur von vom mit nach vor bei über bis",
        // music control (closed)
        "spiel spiele spielen play leg lege musik lied lieder song titel stück weiter wieder nochmal noch",
        "nächste nächstes nächsten nächster vorherige vorheriges vorherigen letzte letztes letzten",
        "überspringen skip zurück wiederholen wiederhole vorne vorn",
        "pause pausieren pausiere anhalten halt halte stopp stop stoppen stoppe ruhe still stille",
        "aus ausschalten ausmachen abschalten abstellen ausstellen unterbrechen schluss aufhören hör höre damit alles machen",
        "sei ruhig leise wiedergabe beenden beende fortsetzen fortfahren weiterspielen weitermachen starte start starten",
        "einschalten anschalten anmachen anstellen öffne spotify mach mache schalt schalte dreh drehe stell stelle",
        // cancel / delete
        "löschen lösche lösch abbrechen brich ab entfernen entferne weg zurücksetzen deaktivieren deaktiviere",
        "canceln stornieren aufheben kein keine keinen nicht",
        // timer, sleep timer, snooze
        "timer countdown eieruhr stoppuhr kurzzeit schlaf schlafen sleep",
        "wie lange lang viel zeit restzeit übrig verbleibend status wann ist läuft dauert es braucht habe hab haben wir bleibt",
        "erinnere erinner mich bescheid sagen geben",
        "schlummern schlummer schlummere schlummertaste bisschen wenig etwas paar weilchen weiterschlafen",
        // durations
        "sekunde sekunden minute minuten stunde stunden viertelstunde dreiviertelstunde halbe halben halb viertel",
        "dreiviertel einhalb anderthalb",
        // alarm, clock times, days
        "wecker weckruf alarm weck wecke wecken weckst aufwecken klingelt klingeln geht mein meinen meine",
        "uhr gegen mitternacht mittag mittags morgens früh frühmorgens vormittags vormittag abends nachmittags abend",
        "nachmittag nachts nacht mitten morgen heute übermorgen",
        "jeden jede tag täglich alle tage immer werktags werktag werktagen wochentags wochentagen arbeitstag arbeitstagen",
        "unter woche wochenende wochenenden außer",
        "montag dienstag mittwoch donnerstag freitag samstag sonnabend sonntag",
        "montags dienstags mittwochs donnerstags freitags samstags sonnabends sonntags",
        // volume
        "lauter leiser laut aufdrehen erhöhen erhöhe höher lautstärke volume hoch rauf plus mehr runter minus weniger",
        "verringern verringere reduzieren reduziere senken senke niedriger deutlich wesentlich ganz richtig",
        "maximum max maximal maximale volle voll höchste minimum minimal minimale niedrigste hälfte mittel mittlere prozent",
        "stumm schalten lautlos mute unmute ton lautsprecher",
        // radio control (station names stay with the first pass)
        "radio radiosender sender andere anderen anderer anderes wechseln wechsel wechsle wechsele umschalten",
        // time, date, weather
        "spät uhrzeit aktuelle welche welcher welches welchen datum wochentag was",
        "wetter wetterbericht wettervorhersage vorhersage regnet regnen regen schneit schneien schnee",
        "temperatur temperaturen sonnig gewitter warm kalt heiß grad scheint sonne wird draußen",
        // what's playing, help
        "spielt kommt hören gerade da hier grad denn eigentlich band künstler interpret singt heißt dieses dieser",
        "sängerin sänger wer wem hilfe befehle kann fragen dich gibt kennst funktionierst verstehst",
        // never mind
        "vergiss nichts nix gar abbruch egal gut sein nein nee falscher tschüss warst gemeint meinte",
    )

    // ---------------------------------------------------------------- English

    /** 0..19 and the tens (Vosk writes "twenty five" as two words), "hundred", "oh" ("seven oh five"). */
    private val ENGLISH_NUMBERS = listOf(
        "zero oh one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen",
        "seventeen eighteen nineteen twenty thirty forty fifty sixty seventy eighty ninety hundred",
    )

    private val ENGLISH_WORDS = listOf(
        // wake-word residue and fillers the parser trims
        "alexa jarvis claude hey hi hello ok okay please can could would will you i want to i'd like wanna just um uh",
        "so and now tell me let's let us go ahead do know need for right thanks thank on from in spotify",
        "the a an my it this that of at by",
        // music control (closed)
        "play playing start put listen hear music some songs song something track title again next previous last one",
        "skip back over beginning repeat pause stop halt silence quiet be shut up enough off turn switch",
        "resume continue keep going open un",
        // cancel
        "cancel cancelled canceled delete clear remove end kill disable reset dismiss",
        // timer, sleep timer, snooze
        "timer timers countdown how much long time left remaining status is do have got we longer remind after when",
        "what are does sleep playback everything yourself snooze more minutes few couple little bit",
        // durations
        "second seconds minute hour hours half quarter quarters",
        // alarm, clock times, days
        "alarm alarms wake wakeup call don't not no o'clock am pm p m past till noon midday midnight",
        "morning afternoon evening tonight night tomorrow today",
        "every everyday daily each day days weekday weekdays workday workdays work working during week business",
        "weekend weekends through thru until except but",
        "monday tuesday wednesday thursday friday saturday sunday",
        "mondays tuesdays wednesdays thursdays fridays saturdays sundays",
        // volume
        "louder quieter softer less loud volume down increase raise decrease lower reduce crank pump mute sound",
        "silent max maximum full highest all way min minimum lowest medium middle percent lot set",
        // radio control (station names stay with the first pass)
        "radio station another different other change tune",
        // time, date, weather
        "what's current date today's tomorrow's which",
        "weather forecast rain raining rainy snow snowing temperature sunny degrees warm cold hot nice",
        // what's playing, help
        "moment band artist who's who singing sings listening name help else say ask commands there work understand",
        // never mind
        "nevermind never mind forget about nothing nope that's ignore false wasn't talking wrong",
    )
}

/**
 * When [VoskRecognizer] runs the grammar pass and whether it takes its text over the first pass.
 * Pure, so the rule is covered by JVM tests. It runs when the first pass parsed to no command
 * ([wanted]), or only to a one-word station: "radio shop" / "radio staub" for "radio stopp" (then
 * only a RadioStop may replace it). The grammar maps every sound onto a command word, so room
 * talk could turn into a command; the grammar text is taken only when it
 *  - has no [CommandGrammar.UNK] (part of the audio was no command word),
 *  - parses to an [Action] without a free-form name (no PlaySearch / Radio(station): names need
 *    the first pass),
 *  - has at most one word more than the first pass, and
 *  - re-reads the first pass. One word: always ("shop" -> "stopp", "hause" -> "pause"). Two or
 *    three words: they share a key word, a word the action depends on (without it the grammar
 *    text parses to something else): "palma stoppen" -> "timer stoppen", "schon an" -> "ton an";
 *    "mit schneiden" -> "mit schneit" is no weather question. Four or more words: at least half of
 *    them are in the grammar text and those include a content word (no article, pronoun, particle
 *    or generic verb) that is a key word ("die bricht den timer ab" -> "brich den timer ab"), or
 *    three quarters are ("wie waren ist es draußen" -> "wie warm ist es draußen").
 */
internal object GrammarPass {
    /** Longer audio is not decoded again (CPU time on the Spot's A53). */
    const val MAX_AUDIO_MS = 6_000L
    /** A first pass with more words is talk, not a misheard command. */
    const val MAX_FIRST_WORDS = 10
    /** Up to this many first-pass words, one shared key word is enough. */
    const val SHORT_WORDS = 3

    data class Verdict(val accepted: Boolean, val reason: String) {
        override fun toString(): String = (if (accepted) "accepted: " else "rejected: ") + reason
    }

    /** Words that prove nothing when both passes have them: articles, pronouns, particles, fillers, generic verbs. */
    private val WEAK = setOf(
        // German
        "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einer", "einem", "und", "oder", "es", "ist",
        "sind", "bin", "bist", "hat", "habe", "hab", "haben", "hast", "ich", "du", "er", "sie", "wir", "ihr", "mich",
        "mir", "dich", "dir", "uns", "auf", "um", "für", "in", "im", "am", "an", "zu", "zum", "zur", "von", "vom", "mit",
        "nach", "vor", "bei", "über", "bis", "aus", "ab", "so", "ja", "na", "mal", "bitte", "doch", "noch", "jetzt",
        "dann", "also", "nicht", "kein", "keine", "wie", "was", "wer", "wann", "da", "hier", "denn", "schon", "gut",
        "äh", "ähm", "kannst", "kann", "könntest", "würdest", "würde", "möchte", "will", "willst", "hätte", "sag", "sage",
        "lass", "zeig", "mach", "mache", "machen", "stell", "stelle", "schalt", "schalte", "dreh", "drehe", "gib", "geh",
        "gehe", "geht", "kommt", "wird", "weg",
        // English
        "the", "a", "an", "and", "or", "it", "is", "are", "be", "i", "you", "he", "she", "we", "they", "me", "us", "my",
        "to", "of", "at", "by", "for", "from", "on", "off", "up", "in", "this", "that", "what", "how", "when", "who",
        "do", "does", "please", "just", "now", "um", "uh", "so", "oh", "yes", "no", "not", "can", "could", "would",
        "will", "want", "make", "set", "turn", "put", "get", "let", "tell", "give", "go", "have", "has",
    )

    /**
     * Is the first pass's command ([parsed], null = none) worth a grammar pass? No command, or a
     * station of one word ("radio shop"); names of more words ("radio bayern drei") and play
     * requests are taken as heard.
     */
    fun wanted(parsed: ParsedHeard?): Boolean {
        val a = parsed?.action ?: return true
        return a is Action.Radio && a.station.isNotBlank() && ' ' !in a.station.trim()
    }

    /** Why the grammar pass does not run for this first pass, or null when it runs. */
    fun skipReason(first: Heard, audioMs: Long, overflow: Boolean): String? {
        val n = TextNormalizer.words(TextNormalizer.clean(first.text)).size
        return when {
            n == 0 -> "nothing heard"
            overflow || audioMs > MAX_AUDIO_MS -> "$audioMs ms of audio"
            n > MAX_FIRST_WORDS -> "$n words"
            else -> null
        }
    }

    /**
     * Should the grammar pass's [second] text replace what the first pass heard ([first])?
     * [firstAction] is what the first pass parsed to (a one-word station, see [wanted]) or null.
     */
    fun judge(parser: CommandParser, first: Heard, second: String, firstAction: Action? = null): Verdict {
        if (CommandGrammar.UNK in second) return Verdict(false, "unknown word")
        val sw = TextNormalizer.words(TextNormalizer.clean(second))
        if (sw.isEmpty()) return Verdict(false, "nothing")
        val action = parser.parse(second) ?: return Verdict(false, "no command")
        if (action is Action.PlaySearch || action is Action.Radio) return Verdict(false, "free-form $action")
        if (firstAction != null && action != Action.RadioStop) return Verdict(false, "first pass has $firstAction")
        val fw = TextNormalizer.words(TextNormalizer.clean(first.text))
        if (fw.isEmpty()) return Verdict(false, "first pass empty")
        if (sw.size > fw.size + 1) return Verdict(false, "${sw.size} words for ${fw.size}")
        if (fw.size == 1) return Verdict(true, "one word, $action")
        val keys = keyWords(parser, sw, action)
        if (fw.size <= SHORT_WORDS) {
            val key = fw.firstOrNull { it in keys } ?: return Verdict(false, "no key word in common")
            return Verdict(true, "keeps '$key', $action")
        }
        val inSecond = sw.toSet()
        val shared = fw.filter { it in inSecond }
        if (shared.size * 2 < fw.size) return Verdict(false, "shares ${shared.size} of ${fw.size} words")
        val content = shared.filter { it !in WEAK }
        if (content.isEmpty()) return Verdict(false, "no shared content word")
        content.firstOrNull { it in keys }?.let { return Verdict(true, "keeps '$it', $action") }
        if (shared.size * 4 >= fw.size * 3) return Verdict(true, "shares ${shared.size} of ${fw.size} words, $action")
        return Verdict(false, "key words ${keys.joinToString("/")} not in first pass")
    }

    /** The words of [sw] that [action] depends on: without one of them the text parses to something else. */
    internal fun keyWords(parser: CommandParser, sw: List<String>, action: Action): Set<String> =
        sw.indices.filter { i -> parser.parse((sw.subList(0, i) + sw.subList(i + 1, sw.size)).joinToString(" ")) != action }
            .map { sw[it] }.toSet()

    /** The accepted grammar text as [Heard.text]; the first pass stays among the alternatives. */
    fun heard(first: Heard, second: String): Heard {
        val alts = (listOf(second, first.text) + first.alternatives).filter { it.isNotEmpty() }.distinct()
        return Heard(second, alts.take(VoskResults.MAX_ALTERNATIVES))
    }
}
