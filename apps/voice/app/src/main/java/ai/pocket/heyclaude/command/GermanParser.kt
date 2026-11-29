package ai.pocket.heyclaude.command

/**
 * German commands as Vosk (vosk-model-small-de) writes them (numbers as words, no punctuation),
 * plus digits for the COMMAND / HEARD test broadcasts:
 *   music  – "spiel Queen", "spiel das Album Thriller", "Pause", "weiter", "nächstes Lied", "lauter",
 *            "Lautstärke fünf", "Ton aus", "was läuft gerade"
 *   radio  – "Radio an", "Radio Bayern drei", "nächster Sender", "Radio aus"
 *   timer  – "Timer zehn Minuten", "wie lange noch", "Timer aus", "Schlaftimer dreißig Minuten"
 *   alarm  – "weck mich werktags um halb sieben", "wann klingelt mein Wecker", "schlummern", "Wecker aus"
 *   info   – "wie spät ist es", "welcher Tag ist morgen", "wie wird das Wetter"
 *   meta   – "was kannst du", "vergiss es"
 * A sentence that starts with a play verb ("spiel …", "leg … auf") is always music, never a
 * control word: "spiel Zurück zum Glück" searches that song.
 */
object GermanParser : CommandParser {
    override val lang = "de"

    // ---------------------------------------------------------------- normalising

    private val WAKE = listOf(
        "alexa", "hey alexa", "jarvis", "hey jarvis", "hey", "hallo", "claude", "cloud",
        "chat gpt", "chat g p t", "chatgpt", "ok", "okay",
    )
    private val LEAD = WAKE + listOf(
        "bitte", "mal", "doch", "also", "äh", "ähm", "und", "so", "ja", "na", "jetzt",
        "kannst du", "könntest du", "würdest du", "kannst du mir", "könntest du mir",
        "ich möchte", "ich möchte gern", "ich möchte gerne", "ich will", "ich würde gern", "ich würde gerne",
        "ich hätte gern", "ich hätte gerne", "lass uns", "sag mal", "sag mir", "sage mir", "zeig mir",
    )
    private val TRAIL = listOf(
        "alexa", "jarvis", "bitte", "mal", "danke", "danke schön", "dankeschön", "jetzt", "sofort",
        "auf spotify", "bei spotify", "von spotify", "über spotify", "mit spotify", "in spotify", "spotify",
    )
    private val JOINS = listOf(
        Regex("\\bnoch (ein)?mal\\b") to "nochmal",
        Regex("\\bwie viel") to "wieviel",
        Regex("\\bwie vielte") to "wievielte",
        Regex("\\b(ein)?(schlaf|schlafen|sleep) ?timer\\b") to "schlaftimer",
        Regex("\\bstumm schalten\\b") to "stummschalten",
        Regex("\\bradio sender\\b") to "radiosender",
        Regex("\\bkurzzeit ?wecker\\b") to "timer",
        Regex("\\beier uhr\\b") to "eieruhr",
        Regex("\\bcount down\\b") to "countdown",
        Regex("\\blaut stärke\\b") to "lautstärke",
        Regex("\\bplay list\\b") to "playlist",
        Regex("\\bschlummer taste\\b") to "schlummertaste",
        Regex("\\büber morgen\\b") to "übermorgen",
        Regex("\\bwochen ende\\b") to "wochenende",
        Regex("\\bweiter spielen\\b") to "weiterspielen",
        // Vosk hears "weck mich" as "weg mich" (both sound [vɛk]).
        Regex("\\bweg mich\\b") to "weck mich",
    )
    /** One word in Vosk's vocabulary for two command words: "spielmusik von den toten hosen". */
    private val SPLITS = mapOf("spielmusik" to "spiel musik", "spielradio" to "spiel radio")
    /** A stray article before the command ("die pause"): the tail of the wake word or a misheard "wie". */
    private val ARTICLE_RESIDUE = setOf("die", "der")

    /** Lower case, numbers as single tokens, word joins, no wake-word residue. */
    private fun prepare(raw: String): String {
        val t = TextNormalizer.splitWords(TextNormalizer.clean(raw), SPLITS)
        return TextNormalizer.trimEdges(TextNormalizer.join(GermanNumbers.joinCompounds(t), JOINS), WAKE, emptyList())
    }

    /** [prepare] plus no filler words at the edges ("bitte", "kannst du", "auf Spotify"). */
    internal fun normalize(raw: String): String = TextNormalizer.trimEdges(prepare(raw), LEAD, TRAIL)

    // ---------------------------------------------------------------- word lists

    private const val UNIT = "(?:sekunden?|sek|minuten?|min|stunden?|std)"
    private val DURATION_TOKEN = Regex("^$UNIT$")
    private val TIMER_WORD = Regex("\\b(timer|countdown|eieruhr|stoppuhr)\\b")
    private val ALARM_WORD = Regex("\\b(wecker|weckruf|weckzeit|alarm|weck|wecke|wecken|weckst|aufwecken)\\b")
    private val RADIO_WORD = Regex("\\b(radio|radiosender|sender)\\b")
    private val CANCEL = Regex(
        "\\b(aus|stopp|stop|stoppen|stoppe|ausschalten|ausmachen|abstellen|abschalten|deaktivieren|deaktiviere" +
            "|beenden|beende|löschen|lösche|lösch|abbrechen|entfernen|entferne|weg|zurücksetzen|anhalten|ausstellen" +
            "|canceln|stornieren|aufheben)\\b" +
            "|\\b(brich|stell|stelle|schalt|schalte|mach|mache)\\b.*\\bab$|\\bkeine?n? (wecker|timer)\\b",
    )
    private val STOP_VERB = Regex(
        "\\b(aus|stopp|stop|stoppen|stoppe|ausschalten|ausmachen|abschalten|abstellen|beenden|beende" +
            "|anhalten|halt|halte|pausieren|pausiere|pause)\\b",
    )
    private val ON_WORDS = setOf(
        "an", "ein", "einschalten", "anschalten", "anmachen", "anstellen", "starten", "weiter", "wieder", "hören",
    )
    private val ON_VERBS = setOf(
        "mach", "mache", "schalt", "schalte", "starte", "start", "stell", "stelle", "dreh", "drehe", "das", "den", "mal",
    )

    // ---------------------------------------------------------------- parse

    override fun parse(raw: String): Action? {
        val t0 = prepare(raw)
        parsePrepared(t0)?.let { return it }
        // "die pause" -> "pause"; only for commands without a name ("der sender ist gut" is no station).
        val rest = TextNormalizer.dropFirstWord(t0, ARTICLE_RESIDUE) ?: return null
        return parsePrepared(rest)?.takeIf { it !is Action.PlaySearch && it !is Action.Radio }
    }

    private fun parsePrepared(t0: String): Action? {
        val t = TextNormalizer.trimEdges(t0, LEAD, TRAIL)
        if (t.isEmpty()) return null
        if (NEVERMIND.matches(t0) || NEVERMIND.matches(t)) return Action.Nevermind
        playVerb(t)?.let { return play(it) }
        return sleep(t) ?: snooze(t) ?: timer(t) ?: alarm(t) ?: volume(t) ?: radio(t) ?: info(t) ?: meta(t)
            ?: music(t) ?: bareDuration(t)
    }

    private val NEVERMIND = Regex(
        "^(vergiss es|vergiss das|vergiss|nichts|nix|gar nichts|nichts weiter|abbrechen|abbruch|egal|ist egal" +
            "|schon gut|lass gut sein|lass es|lass mal|lass|doch nicht|nicht|nein|nein danke|nee|danke|danke schön|dankeschön" +
            "|falscher alarm|tschüss|nicht du|du warst nicht gemeint|ich meinte nicht dich)$",
    )

    // ---------------------------------------------------------------- music: play sentences

    private val PLAY_HEAD = Regex("^(spiel|spiele|spielt|spielen|play|abspielen)(?: (.*))?$")
    private val LEG_HEAD = Regex("^(leg|lege) (.+)$")
    private val PLAY_TAIL = Regex("^(.+) (spielen|abspielen|anspielen|hören|anhören|auflegen)$")
    /** "kannst du mich hören", "willst du was spielen" are no play requests. */
    private val NOT_PLAY_TAIL = setOf(
        "mich", "dich", "ihn", "es", "du", "ich", "wir", "ihr", "nicht", "nichts", "nix", "kein", "keine", "gut",
        "willst", "kannst", "lauter", "leiser",
    )
    private val PLAY_FILLERS = setOf("mal", "bitte", "doch", "uns", "mir", "einfach", "jetzt", "gleich", "nun", "endlich")
    private val PLAY_GENERIC = setOf(
        "", "musik", "weiter", "was", "etwas", "irgendwas", "irgendetwas", "lieder", "songs", "ein lied", "einen song",
        "etwas musik", "was schönes", "etwas schönes", "musik ab", "ab", "wieder", "musik weiter", "die musik",
        "das lied", "den song", "das album", "die playlist", "meine musik", "spotify", "es", "das", "lied", "song",
        "album", "playlist", "musik von", "lieder von",
    )
    private val PLAY_NEXT = Regex("^(das |den )?(nächste|nächstes|nächsten)( (lied|song|titel|stück|track))?$")
    private val PLAY_PREVIOUS = Regex(
        "^(das |den )?((vorherige|vorheriges|vorherigen|letzte|letztes|letzten)( (lied|song|titel|stück|track))?" +
            "|(das )?(lied|stück) nochmal|nochmal)$",
    )
    private val PLAY_RADIO_NEXT = Regex("^(den )?(nächsten|anderen) (radio)?sender$")
    private val PLAY_RADIO = Regex("^(das |den )?(radio|radiosender)$")
    private val PLAY_STATION = Regex("^(?:das |den )?(?:radio|radiosender|sender) (.+)$")
    private val ALBUM = Regex(
        "^(?:das |dem |ein |die |eine |sein |seine |ihr |ihre )?(?:neue |neues |neueste |neuestes |aktuelle |letzte |ganze )?" +
            "(?:album|platte|scheibe)(?: von)? (.+)$",
    )
    private val PLAYLIST = Regex("^(?:die |meine |eine |unsere |deine )?(?:playlist|playliste|wiedergabeliste) (.+)$")
    private val PLAYLIST_TAIL = Regex("^(?:die |meine |eine |unsere )?(.+) (?:playlist|playliste)$")
    private val SONG = Regex("^(?:das |den |ein |einen )?(?:lied|song|titel|stück|track) (.+)$")
    private val ARTIST = Regex(
        "^(?:(?:etwas |ein bisschen |ein paar |mehr |die |die besten |die größten )?(?:musik|lieder|songs|sachen|hits|titel|stücke)" +
            "|was|etwas|irgendwas|ein lied|einen song|alles)? ?von (.+)$",
    )
    private val ARTIST_ARTICLE = Regex("^(den|dem|der) ")
    private val TITLE_BY = Regex("^(.+?) von (.+)$")

    /** What follows the play verb, or null when [t] is no play sentence. */
    private fun playVerb(t: String): String? {
        PLAY_HEAD.matchEntire(t)?.let { return it.groupValues[2] }
        LEG_HEAD.matchEntire(t)?.let { m ->
            if (m.groupValues[2] != "los") return m.groupValues[2].removeSuffix(" auf").removeSuffix(" ab")
        }
        PLAY_TAIL.matchEntire(t)?.let { m ->
            if (TextNormalizer.words(m.groupValues[1]).none { it in NOT_PLAY_TAIL }) return m.groupValues[1]
        }
        return null
    }

    private fun play(rest: String): Action {
        val q = TextNormalizer.dropLeadingWords(rest, PLAY_FILLERS).removeSuffix(" ab").trim()
        if (q in PLAY_GENERIC || q.endsWith(" von")) return Action.Play       // "spiel Musik von" (cut off)
        if (PLAY_NEXT.matches(q)) return Action.Next
        if (PLAY_PREVIOUS.matches(q)) return Action.Previous
        if (PLAY_RADIO_NEXT.matches(q)) return Action.RadioNext
        if (PLAY_RADIO.matches(q)) return Action.RadioResume
        PLAY_STATION.matchEntire(q)?.let { return stationOrControl(it.groupValues[1]) }
        ALBUM.matchEntire(q)?.let { return search(it.groupValues[1], SearchKind.ALBUM) }
        PLAYLIST.matchEntire(q)?.let { return search(it.groupValues[1], SearchKind.PLAYLIST) }
        PLAYLIST_TAIL.matchEntire(q)?.let { return search(it.groupValues[1], SearchKind.PLAYLIST) }
        SONG.matchEntire(q)?.let { return search(it.groupValues[1], SearchKind.SONG) }
        ARTIST.matchEntire(q)?.let { m ->
            val artist = ARTIST_ARTICLE.replace(m.groupValues[1], "").trim()
            return if (artist.isEmpty()) Action.Play else Action.PlaySearch(artist, SearchKind.ARTIST)
        }
        // "was Ruhiges" -> "ruhiges"
        return search(TextNormalizer.dropLeadingWords(q, SOMETHING), SearchKind.ANY)
    }

    private val SOMETHING = setOf("was", "etwas", "irgendwas", "irgendetwas", "bisschen", "paar")

    /** "thriller von michael jackson" -> "thriller michael jackson" (title and artist, for the search). */
    private fun search(q: String, kind: SearchKind): Action {
        val text = TITLE_BY.matchEntire(q)?.let { it.groupValues[1] + " " + ARTIST_ARTICLE.replace(it.groupValues[2], "") } ?: q
        return if (text.isBlank()) Action.Play else Action.PlaySearch(text.trim(), kind)
    }

    // ---------------------------------------------------------------- sleep timer

    private val SLEEP_WORD = Regex("\\bschlaftimer\\b")
    private val IN_DURATION = Regex("\\b(?:in|nach) (.+)$")
    private val SLEEP_FRAME = setOf(
        "schalte", "schalt", "mach", "mache", "stopp", "stoppe", "stop", "beende", "beenden", "halte", "halt",
        "die", "das", "den", "der", "musik", "radio", "wiedergabe", "dich", "alles", "spotify", "lied", "es",
        "aus", "ausschalten", "ausmachen", "abschalten", "stoppen", "anhalten", "pausieren", "pausiere", "ab", "auf",
        "hör", "höre", "aufhören", "mit", "in", "nach", "bitte",
    )

    private fun sleep(t: String): Action? {
        if (SLEEP_WORD.containsMatchIn(t)) {
            (parseDuration(t) ?: bareMinutes(t))?.let { return Action.SleepTimer(it) }
            if (CANCEL.containsMatchIn(t)) return Action.SleepTimerCancel
            return null
        }
        // "schalte die Musik in einer Stunde aus", "stopp die Musik in 20 Minuten"
        if (TIMER_WORD.containsMatchIn(t) || ALARM_WORD.containsMatchIn(t)) return null
        if (!STOP_VERB.containsMatchIn(t) && !t.endsWith(" ab")) return null
        val m = IN_DURATION.find(t) ?: return null
        val seconds = parseDuration(m.groupValues[1]) ?: return null
        val other = TextNormalizer.words(t).filter { w ->
            w !in SLEEP_FRAME && !DURATION_TOKEN.matches(w) && GermanNumbers.parseAmount(w) == null &&
                w !in setOf("viertelstunde", "dreiviertelstunde", "und")
        }
        return if (other.isEmpty()) Action.SleepTimer(seconds) else null
    }

    // ---------------------------------------------------------------- snooze

    private val SNOOZE_WORD = Regex("\\b(schlummern|schlummer|schlummere|schlummertaste|schlummermodus|snooze)\\b")
    private val MORE_MINUTES = Regex("^(nochmal|noch) (.+?)( schlafen)?$")
    private val LET_ME_SLEEP = Regex("^lass mich (noch )?(ein bisschen |ein wenig |etwas )?(.+ )?(weiter)?schlafen$")

    private fun snooze(t: String): Action? {
        if (SNOOZE_WORD.containsMatchIn(t)) return Action.Snooze(snoozeMinutes(t))
        LET_ME_SLEEP.matchEntire(t)?.let { return Action.Snooze(snoozeMinutes(t)) }
        MORE_MINUTES.matchEntire(t)?.let { m ->
            val rest = m.groupValues[2]
            if (rest == "ein paar minuten" || rest == "ein bisschen" || rest == "ein weilchen") return Action.Snooze(0)
            if (isDurationOnly(rest)) return Action.Snooze(snoozeMinutes(rest))
            GermanNumbers.parse(rest)?.takeIf { it in 1..30 }?.let { return Action.Snooze(it) }   // "noch fünf"
        }
        return null
    }

    private fun snoozeMinutes(t: String): Int =
        parseDuration(t)?.let { ((it + 59) / 60).toInt().coerceIn(1, 60) } ?: 0

    // ---------------------------------------------------------------- timer

    private val TIMER_QUERY = Regex(
        "\\b(wie lange|wie lang|wieviel zeit|restzeit|übrig|verbleibend|status|wann klingelt|wann ist|wann läuft)\\b",
    )
    private val TIMER_QUERY_ALONE = Regex(
        "^(wie lange|wie lang) (noch|dauert es noch|dauert das noch|braucht es noch|läuft es noch|ist es noch)$" +
            "|^wieviel zeit( ist| bleibt| habe ich| hab ich| haben wir)?( noch)?( übrig)?$|^restzeit$|^wie lange noch bis .*$",
    )
    private val QUESTION = Regex("^(wie|wann|wieviel|ist|läuft|klingelt)\\b")
    private val REMIND = Regex("^(?:erinnere|erinner) mich (?:in|nach) (.+)$|^(?:in|nach) (.+) bescheid(?: sagen| geben)?$")

    private fun timer(t: String): Action? {
        if (TIMER_QUERY_ALONE.matches(t) && !ALARM_WORD.containsMatchIn(t)) return Action.TimerQuery
        REMIND.matchEntire(t)?.let { m -> parseDuration(m.groupValues[1] + m.groupValues[2])?.let { return Action.Timer(it) } }
        if (!TIMER_WORD.containsMatchIn(t)) return null
        if (QUESTION.containsMatchIn(t)) return Action.TimerQuery          // "wie lange, bis der Timer aus ist"
        if (CANCEL.containsMatchIn(t)) return Action.TimerCancel
        parseDuration(t)?.let { return Action.Timer(it) }
        if (TIMER_QUERY.containsMatchIn(t)) return Action.TimerQuery
        return bareMinutes(t)?.let { Action.Timer(it) }
    }

    /** "Timer zehn", "stell den Timer auf zehn": a number without a unit means minutes (not "… Uhr"). */
    private fun bareMinutes(t: String): Long? {
        if (" uhr" in " $t" || ":" in t) return null
        val n = TextNormalizer.words(t).firstNotNullOfOrNull { w -> GermanNumbers.parse(w)?.takeIf { w !in ARTICLES } }
        return n?.takeIf { it in 1..180 }?.let { it * 60L }
    }

    /** At least 5 s, so "eine Sekunde" (as in "wait a second") is no timer. */
    private fun bareDuration(t: String): Action? =
        if (isDurationOnly(t)) parseDuration(t)?.takeIf { it >= 5 }?.let { Action.Timer(it) } else null

    private val DURATION_ONLY_WORDS = setOf(
        "in", "für", "auf", "und", "eine", "einer", "einen", "ein", "halbe", "halben", "viertelstunde", "dreiviertelstunde",
    )

    /** Only duration words ("zehn minuten", "in einer halben stunde"). */
    private fun isDurationOnly(t: String): Boolean {
        val w = TextNormalizer.words(t)
        return w.any { DURATION_TOKEN.matches(it) || it == "viertelstunde" || it == "dreiviertelstunde" } &&
            w.all { it in DURATION_ONLY_WORDS || DURATION_TOKEN.matches(it) || GermanNumbers.parseAmount(it) != null }
    }

    // ---------------------------------------------------------------- alarm

    private val ALARM_QUERY = Regex(
        "^(wann|um wieviel uhr|wieviel uhr|auf wann|auf wieviel uhr|für wann|wie spät|wie lange|ist|habe ich|hab ich" +
            "|gibt es|welcher|welchen|welche)\\b" +
            "|\\bwecker status\\b|\\bwann (klingelt|weckst|geht)\\b",
    )
    private val ALARM_CANCEL_EXTRA = Regex("\\bweck\\p{L}* mich (morgen |heute |übermorgen )?nicht\\b")

    private fun alarm(t: String): Action? {
        if (!ALARM_WORD.containsMatchIn(t)) return null
        if (ALARM_QUERY.containsMatchIn(t) && !t.startsWith("stell")) return Action.AlarmQuery
        if (ALARM_CANCEL_EXTRA.containsMatchIn(t) || CANCEL.containsMatchIn(t)) return Action.AlarmCancel
        // "weck mich in zwanzig Minuten", "Wecker in einer Stunde" -> timer
        IN_DURATION.find(t)?.let { m -> parseDuration(m.groupValues[1])?.let { return Action.Timer(it) } }
        parseClock(t)?.let { return Action.Alarm(it.first, it.second, parseRepeat(t)) }
        parseDuration(t)?.let { return Action.Timer(it) }
        return null
    }

    // ---------------------------------------------------------------- volume

    private val UNMUTE = Regex(
        "\\bunmute\\b|\\bnicht mehr stumm\\b|\\bstumm\\p{L}* (aus|aufheben|beenden)\\b|\\bstummschaltung\\b.*\\b(aus|aufheben|beenden)\\b" +
            "|^(?:\\p{L}+ )?(?:den |die )?(?:ton|lautsprecher) (?:wieder )?(?:an|ein|einschalten|anschalten|anmachen|zurück)$",
    )
    private val MUTE = Regex(
        "\\b(mute|stumm|stummschalten|lautlos)\\b" +
            "|^(?:\\p{L}+ )?(?:den |die )?(?:ton|lautsprecher) (?:aus|ab|weg|ausschalten|ausmachen|abschalten|abstellen)$",
    )
    private val VOLUME_WORD = Regex("\\b(lautstärke|volume)\\b")
    private val VOLUME_MAX = Regex("\\b(maximum|max|maximal|maximale|volle|voll|höchste|ganz laut)\\b")
    private val VOLUME_MIN = Regex("\\b(minimum|minimal|minimale|niedrigste|ganz leise)\\b")
    private val VOLUME_HALF = Regex("\\b(halb|halbe|hälfte|mittel|mittlere)\\b")
    private val LOUDER = Regex(
        "\\b(lauter|aufdrehen|erhöhen|erhöhe|höher)\\b|\\b(lautstärke|volume) (hoch|rauf|plus|mehr)\\b" +
            "|^(dreh|drehe|mach|mache) (die musik |das radio |es |den ton )?(mal )?(lauter|auf)$",
    )
    private val QUIETER = Regex(
        "\\b(leiser|verringern|verringere|reduzieren|reduziere|senken|senke|niedriger|runterdrehen)\\b" +
            "|\\b(lautstärke|volume) (runter|minus|weniger)\\b",
    )
    private val MUCH = Regex("\\b(viel|deutlich|wesentlich|ganz viel|richtig)\\b")

    private fun volume(t: String): Action? {
        if (RADIO_WORD.containsMatchIn(t) && !LOUDER.containsMatchIn(t) && !QUIETER.containsMatchIn(t) &&
            !VOLUME_WORD.containsMatchIn(t)
        ) return null
        if (UNMUTE.containsMatchIn(t)) return Action.Unmute
        if (MUTE.containsMatchIn(t)) return Action.Mute
        val up = LOUDER.containsMatchIn(t)
        val down = QUIETER.containsMatchIn(t)
        if (up != down) {
            val steps = if (MUCH.containsMatchIn(t)) 4 else 2
            return Action.Volume(if (up) steps else -steps)
        }
        when (t) {
            "leise" -> return Action.Volume(-2)
            "laut" -> return Action.Volume(2)
            "ganz leise" -> return Action.VolumeSet(1)
            "ganz laut" -> return Action.VolumeSet(10)
        }
        if (!VOLUME_WORD.containsMatchIn(t)) return null
        return volumeLevel(t)?.let { Action.VolumeSet(it) }
    }

    /** "Lautstärke fünf" 5, "Lautstärke auf 30 Prozent" 3, "volle Lautstärke" 10 -> level 0..10. */
    private fun volumeLevel(t: String): Int? {
        val words = TextNormalizer.words(t)
        for ((i, w) in words.withIndex()) {
            val n = GermanNumbers.parse(w) ?: continue
            val percent = words.getOrNull(i + 1) == "prozent"
            return when {
                percent || n in 11..100 -> ((n + 5) / 10).coerceIn(0, 10)
                n in 0..10 -> n
                else -> null
            }
        }
        if (VOLUME_MAX.containsMatchIn(t)) return 10
        if (VOLUME_MIN.containsMatchIn(t)) return 1
        if (VOLUME_HALF.containsMatchIn(t)) return 5
        return null
    }

    // ---------------------------------------------------------------- radio

    private val RADIO_NEXT = Regex(
        "\\b(nächste[nrs]?|andere[nrs]?) (radio)?sender\\b|\\b(radio)?sender (wechseln|wechsel|weiter|umschalten)\\b" +
            "|^(wechsle|wechsel|wechsele) (den )?(radio)?sender$|\\bnächste[ns]? radio\\b",
    )
    private val STATION = Regex(
        "^(?:(?:mach|mache|schalt|schalte|starte|start|stell|stelle|dreh|drehe) )?(?:(?:das|den|mal) )*" +
            "(?:radio|radiosender|sender)(?: (?:an|ein|auf))? (.+)$",
    )
    private val SWITCH_TO = Regex(
        "^(?:schalte|schalt) (?:um )?auf (?:den sender |radio )?(.+) um$|^(?:schalte|schalt) um auf (?:den sender |radio )?(.+)$" +
            "|^(?:wechsle|wechsel) (?:zu|auf) (?:dem sender |den sender |radio )?(.+)$",
    )
    private val STOP_LAST = setOf(
        "aus", "stopp", "stop", "stoppen", "ausschalten", "ausmachen", "abschalten", "abstellen", "beenden",
    )
    private val STATION_TAIL = Regex(" (an|ein|einschalten|anschalten|anmachen|starten|hören)$")

    private fun radio(t: String): Action? {
        if (RADIO_NEXT.containsMatchIn(t)) return Action.RadioNext
        SWITCH_TO.matchEntire(t)?.let { m ->
            val name = m.groupValues[1] + m.groupValues[2] + m.groupValues[3]
            if (parseDuration(name) == null) return Action.Radio(stationName(name))
        }
        if (!RADIO_WORD.containsMatchIn(t)) return null
        val w = TextNormalizer.words(t)
        val core = w.dropWhile { it in ON_VERBS }.dropLastWhile { it in ON_WORDS }
        if (core == listOf("radio") || core == listOf("radiosender")) {
            return if (STOP_VERB.containsMatchIn(t)) Action.RadioStop else Action.RadioResume
        }
        if (STOP_VERB.containsMatchIn(t) && (core.size <= 2 || w.first() in STOP_FIRST || w.last() in STOP_LAST)) {
            return Action.RadioStop
        }
        STATION.matchEntire(t)?.let { m ->
            val name = STATION_TAIL.replace(m.groupValues[1], "").trim()
            if (name.isNotEmpty()) return stationOrControl(name)
        }
        return null
    }

    /** "Radio aus und Musik an" is no station called "aus und musik": the first word decides. */
    private fun stationOrControl(name: String): Action {
        val first = TextNormalizer.words(name).first()
        return when {
            first == "lauter" -> Action.Volume(2)
            first == "leiser" -> Action.Volume(-2)
            first in STOP_LAST -> Action.RadioStop
            first in ON_WORDS -> Action.RadioResume
            else -> Action.Radio(stationName(name))
        }
    }

    private val STOP_FIRST = setOf("stopp", "stoppe", "stop", "beende", "halte", "halt", "pausiere")

    /** "eins" alone -> "radio eins" (a number alone finds no station). */
    private fun stationName(n: String): String {
        val name = n.trim()
        return if (GermanNumbers.parse(name) != null) "radio $name" else name
    }

    // ---------------------------------------------------------------- info

    private val TIME_QUERY = Regex(
        "\\bwie spät\\b|\\bwieviel uhr\\b|\\buhrzeit\\b|^(die |welche )?(aktuelle )?(zeit|uhr)( ist es)?$|\\bwas ist die zeit\\b",
    )
    private val DATE_QUERY = Regex(
        "\\bwievielte[nr]?\\b|\\bdatum\\b|\\bwelche[nrs]? (wochen)?tag\\b|\\bwas (ist )?(heute |morgen |übermorgen )?für ein (wochen)?tag\\b" +
            "|\\bwelchen tag haben wir\\b|^(welcher )?wochentag( ist)?( heute| morgen| übermorgen)?$|^was ist (heute|morgen|übermorgen)$",
    )
    private val WEATHER_QUERY = Regex(
        "\\b(wetter|wetterbericht|wettervorhersage|vorhersage|regnet|regnen|regen|schneit|schneien|schnee|regenschirm" +
            "|schirm|temperatur|temperaturen|sonnig|gewitter|jacke)\\b|\\bwie (warm|kalt|heiß)\\b|\\bwieviel grad\\b" +
            "|\\bscheint (die|heute|morgen)\\b.*\\bsonne\\b|^wie wird es( heute| morgen| übermorgen)?( draußen)?$",
    )

    private fun info(t: String): Action? {
        if (TIME_QUERY.containsMatchIn(t)) return Action.TimeQuery
        if (DATE_QUERY.containsMatchIn(t)) return Action.DateQuery(dayOffset(t))
        if (WEATHER_QUERY.containsMatchIn(t)) return Action.WeatherQuery(dayOffset(t))
        return null
    }

    private val DAY_AFTER = Regex("\\bübermorgen\\b")
    private val TOMORROW = Regex("\\bmorgen\\b")

    private fun dayOffset(t: String): Int = when {
        DAY_AFTER.containsMatchIn(t) -> 2
        TOMORROW.containsMatchIn(t) -> 1
        else -> 0
    }

    // ---------------------------------------------------------------- what's playing, help

    private val WHATS_PLAYING = Regex(
        "^was (läuft|spielt|kommt|hören wir|höre ich)( (gerade|da|hier|jetzt|grad|denn|eigentlich|im radio|gerade im radio))*$" +
            "|\\bwas ist das (eigentlich )?für (ein|eine|einen) (lied|song|titel|stück|musik|sender|band|künstler)\\b" +
            "|\\b(welche[srn]?|was für ein) (lied|song|titel|stück|sender|interpret|band|künstler)\\b" +
            ".*\\b(ist das|läuft|spielt|hören wir|ist es|singt)\\b" +
            "|\\bwie heißt (das|dieses|der|dieser|die) (lied|song|stück|titel|sender|band|sängerin|sänger)\\b|\\bwer singt\\b" +
            "|\\bvon wem ist (das|dieses)\\b|\\bwer (ist|spielt) das\\b",
    )
    private val HELP = Regex(
        "^(hilfe|befehle|was kannst du( alles| so| denn| eigentlich)*|was kann ich (sagen|fragen|dich fragen)( alles)?" +
            "|welche befehle( gibt es| kennst du)?|wie funktionierst du|was verstehst du)$",
    )

    private fun meta(t: String): Action? = when {
        WHATS_PLAYING.containsMatchIn(t) -> Action.WhatsPlaying
        HELP.matches(t) -> Action.Help
        else -> null
    }

    // ---------------------------------------------------------------- music controls

    private val NEXT = Regex(
        "\\b(nächste[snr]?|überspringen|überspring|überspringe|skip)\\b|\\bein (lied|song|titel|stück) weiter\\b",
    )
    private val PREVIOUS = Regex(
        "\\b(vorherige[snr]?|zurück|nochmal|wiederholen|wiederhole|von vorne|von vorn)\\b" +
            "|\\bletzte[ns]? (lied|song|titel|stück)\\b",
    )
    private val PAUSE = Regex(
        "^(pause|pausieren|pausiere|anhalten|halt|halt stopp|stopp|stop|stoppen|ruhe|still|stille|aus|ausschalten|ausmachen" +
            "|abschalten|unterbrechen|schluss|aufhören|(hör|höre) (jetzt )?auf( damit)?|alles aus|stopp alles|pause machen|mach pause" +
            "|sei (still|ruhig|leise)" +
            "|(die )?(musik|wiedergabe|lied|song) (aus|stopp|stop|stoppen|pause|pausieren|anhalten|beenden|ausschalten|ausmachen)" +
            "|(stopp|stoppe|stop|beende|pausiere|halte?) (die )?(musik|wiedergabe)( an)?" +
            "|(mach|mache|schalt|schalte) (die musik |das |alles |es )?aus|ruhe bitte)$",
    )
    private val PLAY = Regex(
        "^(weiter|weiterspielen|fortsetzen|fortfahren|play|musik|spotify|starte|start|resume|mach weiter|weitermachen" +
            "|musik (an|ein|starten|weiter|abspielen|einschalten|anmachen)|wiedergabe( fortsetzen| starten)?" +
            "|(mach|mache|schalt|schalte) (die )?musik (an|ein|wieder an)|(starte|start) (die )?musik|(starte|öffne) spotify" +
            "|weiter mit der musik|mit der musik weiter)$",
    )

    private val INNER_FILLER = Regex("\\b(mal|bitte|doch|jetzt|einfach) ")

    private fun music(t: String): Action? {
        if (NEXT.containsMatchIn(t)) return Action.Next
        if (PREVIOUS.containsMatchIn(t)) return Action.Previous
        val s = INNER_FILLER.replace(t, "").trim()          // "mach mal Pause"
        return when {
            PAUSE.matches(s) -> Action.Pause
            PLAY.matches(s) -> Action.Play
            else -> null
        }
    }

    /** German Vosk writes the English "live" as "life" ("eins life" = 1LIVE). */
    override fun stationQuery(spoken: String): String =
        GermanNumbers.digitsAndLetters(spoken.replace(Regex("\\blife\\b"), "live"))

    // ---------------------------------------------------------------- miss handling

    private val COMMAND_VERBS = setOf(
        "spiel", "spiele", "spielt", "leg", "lege", "stell", "stelle", "setz", "setze", "mach", "mache", "schalt", "schalte",
        "dreh", "drehe", "weck", "wecke", "starte", "start", "stopp", "stoppe", "stop", "lösche", "lösch", "beende", "brich",
        "erinnere", "erinner", "pausiere", "wiederhole", "überspring", "überspringe", "wechsle", "wechsel", "nächstes",
        "nächster", "nächste", "lauter", "leiser", "öffne",
    )
    private val COMMAND_NOUNS = Regex(
        "\\b(timer|countdown|wecker|alarm|radio|radiosender|sender|lautstärke|musik|spotify|wetter|uhr|uhrzeit|lied|song" +
            "|album|playlist|titel|ton|datum|schlaftimer|schlummern|minuten?|stunden?|sekunden?|temperatur)\\b",
    )

    /** Starts with a command verb or names something we control: worth a "Das habe ich nicht verstanden". */
    override fun looksLikeCommand(text: String): Boolean {
        val t = normalize(text)
        if (t.isEmpty()) return false
        if (parse(text) != null) return true
        return TextNormalizer.words(t).first() in COMMAND_VERBS || COMMAND_NOUNS.containsMatchIn(t)
    }

    private val INCOMPLETE_HEADS = setOf(
        "spiel", "spiele", "leg", "lege", "stell", "stelle", "setz", "setze", "mach", "mache", "schalt", "schalte",
        "dreh", "drehe", "weck", "wecke", "erinnere", "erinner", "starte", "timer", "wecker", "alarm", "radio", "sender",
        "lautstärke", "schlaftimer", "countdown",
    )
    private val INCOMPLETE_FRAME = INCOMPLETE_HEADS + setOf(
        "mich", "uns", "mir", "einen", "eine", "ein", "den", "die", "das", "der", "dem", "neuen", "neue", "auf", "um", "für",
        "in", "von", "mal", "bitte", "noch", "lied", "song", "album", "playlist", "titel", "lieder", "songs", "was", "etwas",
        "radiosender", "stück", "stellen", "setzen", "starten",
    )
    private val DANGLING = setOf(
        "auf", "um", "für", "von", "in", "nach", "vor", "bis", "mit", "zu", "das", "den", "die", "der", "dem", "einen",
        "eine", "ein", "halb", "viertel", "und", "jeden",
    )

    /** "spiel", "stell einen Timer auf", "weck mich um", "Lautstärke": the argument is still missing. */
    override fun isIncomplete(text: String): Boolean {
        val t = normalize(text)
        val w = TextNormalizer.words(t)
        if (w.isEmpty()) return false
        if (w.all { it in INCOMPLETE_FRAME } && w.any { it in INCOMPLETE_HEADS }) return true
        if (w.last() !in DANGLING || (w.first() !in COMMAND_VERBS && w.none { it in INCOMPLETE_HEADS })) return false
        // "spiel Musik von" parses to the fallback Play; "stopp den Wecker" is complete.
        val a = parse(text)
        return a == null || a == Action.Play || a == Action.RadioResume
    }

    // ---------------------------------------------------------------- durations

    /**
     * "zehn Minuten", "eine Stunde und fünf Minuten", "eine halbe Stunde", "Viertelstunde",
     * "Dreiviertelstunde", "anderthalb Stunden", "zweieinhalb Minuten", "eine Stunde dreißig",
     * "hundertzwanzig Sekunden", "90 Sekunden" -> seconds (1 s .. 24 h).
     */
    fun parseDuration(text: String): Long? {
        val w = TextNormalizer.words(GermanNumbers.joinCompounds(text.lowercase().trim()))
        var total = 0.0
        var lastUnit = 0
        var i = 0
        while (i < w.size) {
            val tok = w[i]
            when {
                tok == "viertelstunde" -> { total += 900; lastUnit = 60 }
                tok == "dreiviertelstunde" -> { total += 2700; lastUnit = 60 }
                unitSeconds(w.getOrNull(i + 1)) != null && GermanNumbers.parseAmount(tok) != null -> {
                    val u = unitSeconds(w[i + 1])!!
                    total += GermanNumbers.parseAmount(tok)!! * u
                    lastUnit = u
                    i++
                }
                // "eine halbe Stunde", "eine dreiviertel Stunde": the article is no amount.
                tok in ARTICLES && GermanNumbers.parseAmount(w.getOrNull(i + 1) ?: "")?.let { it < 1 } == true &&
                    unitSeconds(w.getOrNull(i + 2)) != null -> Unit
                // "eine Stunde und eine halbe"
                tok == "und" && w.getOrNull(i + 1) in ARTICLES && w.getOrNull(i + 2) in HALVES && lastUnit > 0 -> {
                    total += lastUnit / 2.0
                    i += 2
                }
                // "eine Stunde dreißig", "zwei Minuten zwanzig": the next smaller unit.
                lastUnit > 1 && i > 0 && unitSeconds(w[i - 1]) != null && unitSeconds(w.getOrNull(i + 1)) == null &&
                    GermanNumbers.parse(tok)?.let { it in 1..59 } == true -> {
                    total += GermanNumbers.parse(tok)!! * (lastUnit / 60)
                    lastUnit /= 60
                }
            }
            i++
        }
        val s = Math.round(total)
        return s.takeIf { it in 1..(24 * 3600) }
    }

    private val ARTICLES = setOf("ein", "eine", "einer", "einen", "einem")
    private val HALVES = setOf("halbe", "halb", "halben")

    private fun unitSeconds(w: String?): Int? = when {
        w == null -> null
        w.startsWith("sek") -> 1
        w.startsWith("min") -> 60
        w.startsWith("stund") || w == "std" -> 3600
        else -> null
    }.takeIf { w != null && DURATION_TOKEN.matches(w) }

    // ---------------------------------------------------------------- clock times

    private enum class DayPart { NONE, MORNING, NOON, AFTERNOON, NIGHT }

    private val PART_NIGHT = Regex("\\b(nachts|in der nacht|heute nacht|morgen nacht|mitten in der nacht)\\b")
    private val PART_NOON = Regex("\\b(mittags|am mittag|zu mittag|heute mittag|morgen mittag)\\b")
    private val PART_AFTERNOON = Regex(
        "\\b(abends|nachmittags|am abend|am nachmittag|heute abend|morgen abend|heute nachmittag|morgen nachmittag|abend)\\b",
    )
    private val PART_MORNING = Regex("\\b(morgens|früh|frühmorgens|vormittags|am morgen|am vormittag|in der früh|morgen früh)\\b")

    private fun dayPart(t: String): DayPart = when {
        PART_NIGHT.containsMatchIn(t) -> DayPart.NIGHT
        PART_NOON.containsMatchIn(t) -> DayPart.NOON
        PART_AFTERNOON.containsMatchIn(t) -> DayPart.AFTERNOON
        PART_MORNING.containsMatchIn(t) -> DayPart.MORNING
        else -> DayPart.NONE
    }

    private fun applyPart(h: Int, part: DayPart): Int = when (part) {
        DayPart.AFTERNOON -> if (h == 0) 12 else if (h in 1..11) h + 12 else h
        DayPart.NOON -> if (h == 0) 12 else if (h in 1..6) h + 12 else h
        DayPart.NIGHT -> if (h == 12) 0 else if (h in 6..11) h + 12 else h
        else -> h
    }

    private val DIGITS = Regex("\\b(\\d{1,2}):(\\d{2})\\b")
    private val AROUND_HALF = Regex("\\b(\\S+) (?:minuten? )?(vor|nach) halb (\\S+)")
    private val HALF_PAST = Regex("\\bhalb (\\S+)")
    private val THREE_QUARTERS = Regex("\\bdreiviertel (\\S+)")
    private val QUARTER = Regex("\\bviertel (vor|nach) (\\S+)")
    private val QUARTER_EAST = Regex("\\bviertel (\\S+)")
    private val BEFORE_AFTER = Regex("\\b(\\S+) (?:minuten? )?(vor|nach) (\\S+)")
    private val AT_WORDS = setOf("um", "auf", "für", "gegen", "ab")
    private val MIDNIGHT = Regex("\\bmitternacht\\b")
    private val NOON_WORD = Regex("\\b(mittag|mittags)\\b")

    /**
     * "sieben Uhr", "sieben Uhr dreißig", "sieben dreißig", "7:30", "halb acht abends", "viertel nach acht",
     * "dreiviertel acht", "zwanzig nach sieben", "fünf vor halb acht", "nachts um zwei", "zwölf Uhr mittags",
     * "Mitternacht", "auf sechs" -> (hour, minute) in 24-hour time.
     */
    fun parseClock(text: String): Pair<Int, Int>? {
        val t = GermanNumbers.joinCompounds(text.lowercase().trim())
        val part = dayPart(t)
        fun hour(w: String?): Int? = w?.let { GermanNumbers.parse(it) }?.takeIf { it in 0..24 }?.let { it % 24 }
        fun minute(w: String?): Int? = w?.let { GermanNumbers.parse(it) }?.takeIf { it in 0..59 }
        fun at(h: Int, m: Int) = Pair(applyPart(h, part), m)
        fun before(h: Int) = (h + 23) % 24

        DIGITS.find(t)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            if (h in 0..24 && min in 0..59) return at(h % 24, min)
        }
        AROUND_HALF.find(t)?.let { m ->
            val x = minute(m.groupValues[1])?.takeIf { it in 1..29 }
            val h = hour(m.groupValues[3])
            if (x != null && h != null) return at(before(h), if (m.groupValues[2] == "vor") 30 - x else 30 + x)
        }
        HALF_PAST.find(t)?.let { m -> hour(m.groupValues[1])?.let { return at(before(it), 30) } }
        THREE_QUARTERS.find(t)?.let { m -> hour(m.groupValues[1])?.let { return at(before(it), 45) } }
        QUARTER.find(t)?.let { m ->
            hour(m.groupValues[2])?.let { return if (m.groupValues[1] == "nach") at(it, 15) else at(before(it), 45) }
        }
        QUARTER_EAST.find(t)?.let { m -> hour(m.groupValues[1])?.let { return at(before(it), 15) } }
        for (m in BEFORE_AFTER.findAll(t)) {
            val x = minute(m.groupValues[1])?.takeIf { it in 1..29 } ?: continue
            val h = hour(m.groupValues[3]) ?: continue
            return if (m.groupValues[2] == "nach") at(h, x) else at(before(h), 60 - x)
        }
        val words = TextNormalizer.words(t)
        // "sieben Uhr", "sieben Uhr dreißig"
        for (i in 1 until words.size) {
            if (words[i] != "uhr") continue
            val h = hour(words[i - 1]) ?: continue
            val next = words.getOrNull(i + 1)
            return at(h, if (unitSeconds(next) == null) minute(next) ?: 0 else 0)
        }
        // "um sieben", "auf halb …" was handled above; "auf fünf Minuten" is a duration.
        for (i in 0 until words.size - 1) {
            if (words[i] !in AT_WORDS) continue
            val h = hour(words[i + 1]) ?: continue
            val next = words.getOrNull(i + 2)
            if (unitSeconds(next) != null) continue
            return at(h, minute(next) ?: 0)
        }
        if (MIDNIGHT.containsMatchIn(t)) return Pair(0, 0)
        // First number that can be an hour, optionally followed by the minutes ("sieben dreißig").
        for ((i, w) in words.withIndex()) {
            val h = GermanNumbers.parse(w)?.takeIf { it in 0..23 } ?: continue
            val next = words.getOrNull(i + 1)
            if (unitSeconds(next) != null) return null
            return at(h, minute(next) ?: 0)
        }
        if (NOON_WORD.containsMatchIn(t)) return Pair(12, 0)
        return null
    }

    // ---------------------------------------------------------------- alarm repeat

    private val DAYS = listOf(
        "montag" to 1, "dienstag" to 2, "mittwoch" to 3, "donnerstag" to 4, "freitag" to 5,
        "samstag" to 6, "sonnabend" to 6, "sonntag" to 7,
    )
    private val DAY_NAME = DAYS.joinToString("|") { it.first }
    private val DAILY = Regex("\\b(jeden tag|täglich|alle tage|jeden morgen|jeden abend|jede nacht|immer)\\b")
    private val WEEKDAYS = Regex(
        "\\b(werktags|werktag|werktagen|wochentags|wochentagen|arbeitstagen|arbeitstag|unter der woche|in der woche)\\b",
    )
    private val WEEKENDS = Regex("\\b(wochenende|wochenenden|wochenends)\\b")
    private val DAY_RANGE = Regex("\\b($DAY_NAME)s? bis ($DAY_NAME)s?\\b")
    private val DAY_PLURAL = Regex("\\b($DAY_NAME)s\\b")
    private val DAY_SINGLE = Regex("\\b($DAY_NAME)\\b")
    private val EVERY = Regex("\\b(jeden|jede|immer)\\b")

    private val EXCEPT = Regex("\\baußer\\b")

    /**
     * "jeden Tag" DAILY, "werktags" WEEKDAYS, "am Wochenende" WEEKENDS, "montags und mittwochs",
     * "jeden Tag außer sonntags" -> [Repeat] mask.
     */
    fun parseRepeat(t: String): Int {
        EXCEPT.find(t)?.let { m ->
            val base = repeatOf(t.substring(0, m.range.first)).takeIf { it != Repeat.ONCE } ?: Repeat.DAILY
            val except = repeatOf("jeden " + t.substring(m.range.last + 1))
            return (base and except.inv()).takeIf { it != 0 } ?: base
        }
        return repeatOf(t)
    }

    private fun repeatOf(t: String): Int {
        DAY_RANGE.find(t)?.let { m ->
            val from = dayNumber(m.groupValues[1])
            val to = dayNumber(m.groupValues[2])
            var bits = 0
            var d = from
            while (true) {
                bits = bits or Repeat.of(d)
                if (d == to) break
                d = d % 7 + 1
            }
            return bits
        }
        var bits = 0
        for (m in DAY_PLURAL.findAll(t)) bits = bits or Repeat.of(dayNumber(m.groupValues[1]))
        if (EVERY.containsMatchIn(t)) for (m in DAY_SINGLE.findAll(t)) bits = bits or Repeat.of(dayNumber(m.groupValues[1]))
        if (bits != 0) return bits
        if (WEEKDAYS.containsMatchIn(t)) return Repeat.WEEKDAYS
        if (WEEKENDS.containsMatchIn(t)) return Repeat.WEEKENDS
        if (DAILY.containsMatchIn(t)) return Repeat.DAILY
        return Repeat.ONCE
    }

    private fun dayNumber(name: String): Int = DAYS.first { it.first == name }.second
}
