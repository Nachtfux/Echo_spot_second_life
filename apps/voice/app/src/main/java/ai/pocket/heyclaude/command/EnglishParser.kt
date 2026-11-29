package ai.pocket.heyclaude.command

/**
 * English commands as Vosk (vosk-model-small-en-us) writes them, plus digits for the
 * COMMAND / HEARD test broadcasts:
 *   music  – "play Queen", "play the album Thriller", "pause", "resume", "next", "louder",
 *            "volume 5", "mute", "what's playing"
 *   radio  – "radio on", "play radio BBC one", "next station", "radio off"
 *   timer  – "set a timer for 5 minutes", "how much time is left", "cancel the timer",
 *            "sleep timer 30 minutes"
 *   alarm  – "wake me up at 7 every weekday", "when is my alarm", "snooze", "stop the alarm"
 *   info   – "what time is it", "what's the date tomorrow", "what's the weather"
 *   meta   – "what can you do", "never mind"
 * A sentence that starts with a play verb ("play …", "put on …", "listen to …") is always music:
 * "play hey jude" searches that song.
 */
object EnglishParser : CommandParser {
    override val lang = "en"

    // ---------------------------------------------------------------- normalising

    private val WAKE = listOf(
        "alexa", "hey alexa", "jarvis", "hey jarvis", "hey", "hi", "hello", "ok", "okay", "claude", "clod", "cloud",
        "chat gpt", "chat g p t", "chatgpt",
    )
    private val LEAD = WAKE + listOf(
        "please", "can you", "could you", "would you", "will you", "can you please", "i want to", "i'd like to",
        "i would like to", "i wanna", "i want", "i'd like", "just", "um", "uh", "so", "and", "now", "tell me",
        "let's", "let us", "go ahead and", "do you know", "i need",
    )
    private val TRAIL = listOf(
        "alexa", "jarvis", "please", "for me", "now", "right now", "thanks", "thank you",
        "on spotify", "from spotify", "in spotify", "spotify",
    )
    private val A_M = Regex("\\b([ap])\\.\\s?m\\.?")
    private val JOINS = listOf(
        Regex("(\\d)([ap]m)\\b") to "$1 $2",
        Regex("\\b([ap]) m\\b") to "$1m",                       // Vosk: "six p m"
        Regex("\\bnever mind\\b") to "nevermind",
        Regex("\\bun mute\\b") to "unmute",
        Regex("\\bwake up call\\b") to "wakeup call",
        Regex("\\bo clock\\b") to "o'clock",
        Regex("\\bwhats\\b") to "what's",
    )

    /** Lower case, "a.m." -> "am", "6pm" -> "6 pm", "6.30" -> "6:30", no punctuation, no wake-word residue. */
    private fun prepare(raw: String): String {
        var t = A_M.replace(raw.lowercase()) { it.groupValues[1] + "m" }
        t = TextNormalizer.join(TextNormalizer.clean(t), JOINS)
        return EnglishNumbers.joinCompounds(TextNormalizer.trimEdges(t, WAKE, emptyList()))
    }

    /** [prepare] plus no filler words at the edges ("please", "can you", "on Spotify"). */
    internal fun normalize(raw: String): String = TextNormalizer.trimEdges(prepare(raw), LEAD, TRAIL)

    // ---------------------------------------------------------------- word lists

    private const val UNITS = "hours?|hrs?|minutes?|mins?|seconds?|secs?"
    private val UNIT_WORD = Regex("^($UNITS)$")
    private val DURATION_WORDS = setOf("a", "an", "and", "half", "quarter", "quarters", "of", "for", "in")

    private val TIMER_WORD = Regex("\\b(timers?|countdown)\\b")
    private val ALARM_WORD = Regex("\\b(alarms?|wake me|wake up|wakeup call|wake-up)\\b")
    private val RADIO_WORD = Regex("\\b(radio|station)\\b")
    private val CANCEL = Regex(
        "\\b(cancel|cancell?ed|stop|delete|clear|remove|end|kill|disable|off|reset|dismiss)\\b" +
            "|\\b(turn|switch|shut) (it |that |the \\S+ )?off\\b",
    )
    private val STOP_VERB = Regex("\\b(stop|pause|end|off|turn off|switch off|shut off|silence)\\b")

    // ---------------------------------------------------------------- parse

    override fun parse(raw: String): Action? {
        val t0 = prepare(raw)
        val t = TextNormalizer.trimEdges(t0, LEAD, TRAIL)
        if (t.isEmpty()) return null
        if (NEVERMIND.matches(t0) || NEVERMIND.matches(t)) return Action.Nevermind
        playVerb(t)?.let { return play(it) }
        return sleep(t) ?: snooze(t) ?: timer(t) ?: alarm(t) ?: volume(t) ?: radio(t) ?: info(t) ?: meta(t)
            ?: music(t) ?: bareDuration(t)
    }

    private val NEVERMIND = Regex(
        "^(nevermind|cancel|cancel that|forget it|forget about it|nothing|no|nope|no thanks|no thank you|thanks|thank you" +
            "|that's all|that's it|ignore that|ignore me|not you|false alarm|i wasn't talking to you|wrong)$",
    )

    // ---------------------------------------------------------------- music: play sentences

    private val PLAY_HEAD = Regex("^(?:play|start playing|put on|listen to|let me hear|hear)(?: (.*))?$")
    /** "can you hear me" is no play request. */
    private val NOT_PLAY = setOf("me", "us", "you", "him", "her", "it", "that", "this", "anything", "nothing", "something")
    private val PUT_ON = Regex("^put (.+) on$")
    private val PLAY_FILLERS = setOf("me", "us", "just", "please")
    private val PLAY_GENERIC = setOf(
        "", "music", "some music", "songs", "some songs", "something", "anything", "a song", "my music", "it",
        "spotify", "the music", "song", "album", "playlist", "the song", "the album", "the playlist", "something nice",
        "music by", "songs by",
    )
    private val PLAY_PREVIOUS = Regex(
        "^(the )?(previous|last)( song| track| one| title)?$|^(that|this|the) (song|track) again$|^again$",
    )
    private val PLAY_NEXT = Regex("^(the )?next( song| track| one| title)?$")
    private val PLAY_RADIO_NEXT = Regex("^(the )?(next|another|a different) (radio )?station$")
    private val PLAY_RADIO = Regex("^(the |some )?radio$")
    private val PLAY_STATION = Regex("^(?:the )?(?:radio|station|radio station)(?: station)? (.+)$")
    private val ALBUM = Regex("^(?:the |an |a |his |her |their )?(?:new |newest |latest |last |whole )?album(?: by| from)? (.+)$")
    private val PLAYLIST = Regex("^(?:the |my |a |our )?playlist (.+)$")
    private val PLAYLIST_TAIL = Regex("^(?:the |my |a |our )?(.+) playlist$")
    private val SONG = Regex("^(?:the |a )?(?:song|track|title|tune) (.+)$")
    private val ARTIST = Regex(
        "^(?:(?:some |more |the best |the greatest |a few )?(?:music|songs|tracks|hits|stuff|tunes)" +
            "|something|anything|a song|some)? ?(?:by|from) (.+)$",
    )
    private val TITLE_BY = Regex("^(.+?) by (.+)$")

    private fun playVerb(t: String): String? {
        PLAY_HEAD.matchEntire(t)?.let { m ->
            val first = TextNormalizer.words(m.groupValues[1]).firstOrNull()
            if (!t.startsWith("hear") || (first != null && first !in NOT_PLAY)) return m.groupValues[1]
        }
        PUT_ON.matchEntire(t)?.let { m ->
            if (!RADIO_WORD.containsMatchIn(t) && !TIMER_WORD.containsMatchIn(t)) return m.groupValues[1]
        }
        return null
    }

    private fun play(rest: String): Action {
        val q = TextNormalizer.dropLeadingWords(rest, PLAY_FILLERS)
        if (q in PLAY_GENERIC || q.endsWith(" by") || q.endsWith(" from")) return Action.Play  // cut off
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
            val artist = m.groupValues[1].trim()
            return if (artist.isEmpty()) Action.Play else Action.PlaySearch(artist, SearchKind.ARTIST)
        }
        // "some jazz" -> "jazz", "something relaxing" -> "relaxing"
        return search(TextNormalizer.dropLeadingWords(q, SOMETHING), SearchKind.ANY)
    }

    private val SOMETHING = setOf("some", "something")

    /** "thriller by michael jackson" -> "thriller michael jackson" (title and artist, for the search). */
    private fun search(q: String, kind: SearchKind): Action {
        val text = TITLE_BY.matchEntire(q)?.let { it.groupValues[1] + " " + it.groupValues[2] } ?: q
        return if (text.isBlank()) Action.Play else Action.PlaySearch(text.trim(), kind)
    }

    // ---------------------------------------------------------------- sleep timer

    private val SLEEP_WORD = Regex("\\bsleep timer\\b")
    private val IN_DURATION = Regex("\\b(?:in|after) (.+)$")
    private val SLEEP_FRAME = setOf(
        "stop", "pause", "end", "turn", "switch", "shut", "off", "the", "music", "radio", "playback", "it", "everything",
        "playing", "spotify", "in", "after", "and", "a", "an", "of", "please", "yourself",
    )

    private fun sleep(t: String): Action? {
        if (SLEEP_WORD.containsMatchIn(t)) {
            (parseDuration(t) ?: bareMinutes(t))?.let { return Action.SleepTimer(it) }
            if (CANCEL.containsMatchIn(t)) return Action.SleepTimerCancel
            return null
        }
        // "stop the music in 20 minutes", "turn off the radio in an hour"
        if (TIMER_WORD.containsMatchIn(t) || ALARM_WORD.containsMatchIn(t) || !STOP_VERB.containsMatchIn(t)) return null
        val m = IN_DURATION.find(t) ?: return null
        val seconds = parseDuration(m.groupValues[1]) ?: return null
        val other = TextNormalizer.words(t).filter { w ->
            w !in SLEEP_FRAME && w !in DURATION_WORDS && !UNIT_WORD.matches(w) && w != "hour" && EnglishNumbers.parse(w) == null
        }
        return if (other.isEmpty()) Action.SleepTimer(seconds) else null
    }

    // ---------------------------------------------------------------- snooze

    private val SNOOZE_WORD = Regex("\\bsnooze\\b")
    private val MORE_MINUTES = Regex("^(\\S+|a few|a couple of|a couple) more minutes?( of sleep)?$")
    private val LET_ME_SLEEP = Regex("^let me sleep( a (little|bit))?( longer| more)?$")

    private fun snooze(t: String): Action? {
        if (SNOOZE_WORD.containsMatchIn(t)) return Action.Snooze(snoozeMinutes(t))
        if (LET_ME_SLEEP.matches(t)) return Action.Snooze(0)
        MORE_MINUTES.matchEntire(t)?.let { m ->
            val n = EnglishNumbers.parse(m.groupValues[1])
            return Action.Snooze(n?.coerceIn(1, 60) ?: 0)
        }
        return null
    }

    private fun snoozeMinutes(t: String): Int =
        parseDuration(t)?.let { ((it + 59) / 60).toInt().coerceIn(1, 60) } ?: 0

    // ---------------------------------------------------------------- timer

    private val TIMER_QUERY = Regex("\\b(how (much|long)|time left|time remaining|remaining time|left on|status)\\b")
    private val TIMER_QUERY_ALONE = Regex(
        "^(how much time|how long|how much longer)( is| do i have| have i got| do we have)?( left| remaining| to go)?$" +
            "|^(how much )?time (is )?(left|remaining)$|^how much longer$",
    )
    private val REMIND = Regex("^remind me (?:in|after) (.+)$")
    private val QUESTION = Regex("^(how|when|what|is|are|does|do)\\b")

    private fun timer(t: String): Action? {
        if (TIMER_QUERY_ALONE.matches(t)) return Action.TimerQuery
        REMIND.matchEntire(t)?.let { m -> parseDuration(m.groupValues[1])?.let { return Action.Timer(it) } }
        if (!TIMER_WORD.containsMatchIn(t)) return null
        if (QUESTION.containsMatchIn(t)) return Action.TimerQuery          // "how long until the timer goes off"
        if (CANCEL.containsMatchIn(t)) return Action.TimerCancel
        parseDuration(t)?.let { return Action.Timer(it) }
        if (TIMER_QUERY.containsMatchIn(t)) return Action.TimerQuery
        return bareMinutes(t)?.let { Action.Timer(it) }
    }

    /** "timer ten", "set the timer to ten": a number without a unit means minutes (not "… o'clock"). */
    private fun bareMinutes(t: String): Long? {
        if ("o'clock" in t || ":" in t || Regex("\\b(am|pm)\\b").containsMatchIn(t)) return null
        val n = TextNormalizer.words(t).firstNotNullOfOrNull { EnglishNumbers.parse(it) }
        return n?.takeIf { it in 1..180 }?.let { it * 60L }
    }

    /** At least 5 s, so "a second" (as in "wait a second") is no timer. */
    private fun bareDuration(t: String): Action? =
        if (isBareDuration(t)) parseDuration(t)?.takeIf { it >= 5 }?.let { Action.Timer(it) } else null

    /** Only duration words ("ten minutes", "half an hour", "in an hour and a half"). */
    private fun isBareDuration(t: String): Boolean {
        val words = TextNormalizer.words(t)
        return words.any { UNIT_WORD.matches(it) || it == "hour" } &&
            words.all { it in DURATION_WORDS || UNIT_WORD.matches(it) || EnglishNumbers.parse(it) != null }
    }

    // ---------------------------------------------------------------- alarm

    private val ALARM_QUERY = Regex(
        "^(when|what time|is|are|do i have|did i|have i|which|what alarms?|what's my alarm|what is my alarm|status)\\b" +
            "|\\balarm status\\b",
    )
    private val ALARM_CANCEL_EXTRA = Regex("\\b(don't|do not) wake me\\b|\\bno alarm\\b")

    private fun alarm(t: String): Action? {
        if (!ALARM_WORD.containsMatchIn(t)) return null
        if (ALARM_QUERY.containsMatchIn(t)) return Action.AlarmQuery
        if (ALARM_CANCEL_EXTRA.containsMatchIn(t) || CANCEL.containsMatchIn(t)) return Action.AlarmCancel
        // "wake me up in twenty minutes" is a timer.
        IN_DURATION.find(t)?.let { m -> parseDuration(m.groupValues[1])?.let { return Action.Timer(it) } }
        parseClock(t)?.let { return Action.Alarm(it.first, it.second, parseRepeat(t)) }
        return null
    }

    // ---------------------------------------------------------------- volume

    private val MUCH = Regex("\\b(much|a lot|lot|way)\\b")
    private val LOUDER = Regex(
        "\\b(louder|volume up|turn (it |the volume |the music |the radio )?up|increase (the )?volume|raise (the )?volume|crank it up|pump it up)\\b",
    )
    private val QUIETER = Regex(
        "\\b(quieter|softer|less loud|volume down|turn (it |the volume |the music |the radio )?down" +
            "|decrease (the )?volume|lower (the )?volume|reduce (the )?volume)\\b",
    )
    private val UNMUTE = Regex("\\bunmute\\b|\\b(turn|switch) (the )?sound (back )?on\\b|^sound (back )?on$")
    private val MUTE = Regex("\\bmute\\b|\\b(turn|switch) (the )?sound off\\b|^sound off$|^(go )?silent$")
    private val VOLUME_WORD = Regex("\\bvolume\\b")
    private val VOLUME_MAX = Regex("\\b(max|maximum|full|highest|all the way up)\\b")
    private val VOLUME_MIN = Regex("\\b(min|minimum|lowest)\\b")
    private val VOLUME_HALF = Regex("\\b(half|medium|middle)\\b")

    private fun volume(t: String): Action? {
        if (UNMUTE.containsMatchIn(t)) return Action.Unmute
        if (MUTE.containsMatchIn(t)) return Action.Mute
        val up = LOUDER.containsMatchIn(t)
        val down = QUIETER.containsMatchIn(t)
        if (up != down) {
            val steps = if (MUCH.containsMatchIn(t)) 4 else 2
            return Action.Volume(if (up) steps else -steps)
        }
        if (!VOLUME_WORD.containsMatchIn(t)) return null
        return volumeLevel(t)?.let { Action.VolumeSet(it) }
    }

    /** "volume 5", "set the volume to 3", "volume 50 percent" 5, "max volume" 10 -> level 0..10. */
    private fun volumeLevel(t: String): Int? {
        val words = TextNormalizer.words(t)
        for ((i, w) in words.withIndex()) {
            val n = EnglishNumbers.parse(w) ?: continue
            val percent = words.getOrNull(i + 1) == "percent" || words.getOrNull(i + 1) == "%"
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
        "\\b(next|another|different|other) (radio )?station\\b|\\b(change|switch|skip) (the |this )?(radio )?station\\b" +
            "|^(change|switch) the radio$",
    )
    private val RADIO_RESUME = Regex(
        "^((turn|switch) on (the )?radio|(turn|switch) (the )?radio (back )?on|(the )?radio( back)? on|(start|resume) (the )?radio" +
            "|radio|the radio|listen to the radio)$",
    )
    private val RADIO_STOP = Regex(
        "^((the )?radio (off|stop)|(stop|pause|end|turn off|switch off|shut off)( the)? radio|(turn|switch|shut) (the )?radio off)$",
    )
    private val STATION = Regex("^(?:turn on |switch on |start |put on |tune (?:in )?to )?(?:the )?(?:radio|station)(?: station)?\\s+(.+)$")

    private val TUNE_IN = Regex("^tune (?:in )?to (?:the )?(?:radio |station )?(.+)$")

    private fun radio(t: String): Action? {
        if (RADIO_NEXT.containsMatchIn(t)) return Action.RadioNext
        TUNE_IN.matchEntire(t)?.let { return Action.Radio(stationName(it.groupValues[1])) }
        if (!RADIO_WORD.containsMatchIn(t)) return null
        if (RADIO_STOP.matches(t)) return Action.RadioStop
        if (RADIO_RESUME.matches(t)) return Action.RadioResume
        STATION.matchEntire(t)?.let { m ->
            val name = m.groupValues[1].removeSuffix(" on").trim()
            if (name.isNotEmpty()) return stationOrControl(name)
        }
        return null
    }

    /** "radio off and music on" is no station called "off and music": the first word decides. */
    private fun stationOrControl(name: String): Action = when (TextNormalizer.words(name).first()) {
        "louder" -> Action.Volume(2)
        "quieter", "softer" -> Action.Volume(-2)
        "off", "stop" -> Action.RadioStop
        "on" -> Action.RadioResume
        else -> Action.Radio(stationName(name))
    }

    /** "one" alone -> "radio one" (a number alone finds no station). */
    private fun stationName(n: String): String {
        val name = n.trim()
        return if (EnglishNumbers.parse(name) != null) "radio $name" else name
    }

    // ---------------------------------------------------------------- info

    private val TIME_QUERY = Regex(
        "\\bwhat time is it\\b|\\bwhat(?:'s| is) the time\\b|^(the |current |the current )?time$|\\bwhat time it is\\b" +
            "|\\bhave you got the time\\b|^time please$",
    )
    private val DATE_QUERY = Regex(
        "\\bwhat(?:'s| is) (?:the |today's |tomorrow's )?date\\b|\\b(today's|tomorrow's) date\\b|\\bthe date\\b" +
            "|\\b(what|which) day (is it|is today|is tomorrow|is the day after tomorrow|will it be|of the week)\\b" +
            "|^(what|which) day$|^what is today$",
    )
    private val WEATHER_QUERY = Regex(
        "\\b(weather|forecast|rain|raining|rainy|snow|snowing|umbrella|temperature|sunny|degrees|jacket)\\b" +
            "|\\bhow (warm|cold|hot)\\b|\\bwill it be (warm|cold|hot|nice)\\b",
    )

    private fun info(t: String): Action? {
        if (TIME_QUERY.containsMatchIn(t)) return Action.TimeQuery
        if (DATE_QUERY.containsMatchIn(t)) return Action.DateQuery(dayOffset(t))
        if (WEATHER_QUERY.containsMatchIn(t)) return Action.WeatherQuery(dayOffset(t))
        return null
    }

    private fun dayOffset(t: String): Int = when {
        Regex("\\bday after tomorrow\\b").containsMatchIn(t) -> 2
        Regex("\\btomorrow('s)?\\b").containsMatchIn(t) -> 1
        else -> 0
    }

    // ---------------------------------------------------------------- what's playing, help

    private val WHATS_PLAYING = Regex(
        "^what(?:'s| is) (playing|on)( the radio)?( right now| now| at the moment)?$" +
            "|\\bwhat (song|track|station|music|band|artist) is (this|that|playing|on)\\b|\\bwhat(?:'s| is) (this|that) (song|track|station)\\b" +
            "|\\bwho(?:'s| is) (singing|playing|this)\\b|\\bwho sings (this|that)\\b|\\bwhat am i listening to\\b" +
            "|\\bname of (this|the|that) (song|track)\\b|\\bwhich (song|track|station) is (this|playing|that)\\b|\\bwhat song is playing\\b",
    )
    private val HELP = Regex(
        "^(help|what can you do|what else can you do|what can i say|what can i ask( you)?|what commands( are there| do you know)?" +
            "|how do you work|what do you understand)$",
    )

    private fun meta(t: String): Action? = when {
        WHATS_PLAYING.containsMatchIn(t) -> Action.WhatsPlaying
        HELP.matches(t) -> Action.Help
        else -> null
    }

    // ---------------------------------------------------------------- music controls

    private val PREVIOUS = Regex(
        "\\b(previous|go back|skip back|last (song|track|one|title)|start over|from the beginning)\\b|^back$|^again$" +
            "|^repeat (this|the|that) (song|track|one)$",
    )
    private val NEXT = Regex("\\b(next|skip)\\b")
    private val PAUSE = Regex(
        "^(pause|stop|halt|silence|quiet|be quiet|stop it|stop playing|stop playback|(stop|pause) (the )?music" +
            "|pause it|pause playback|music (off|stop|pause)|shut up|enough|turn it off|turn the music off|turn off the music|off" +
            "|turn off|switch off|switch it off|stop everything|stop all)$",
    )
    private val PLAY = Regex(
        "^(resume|continue|play|unpause|go on|keep playing|keep going|continue playing|resume (the )?music|resume playback" +
            "|music( on)?|start (the )?music|(turn|switch) (the )?music on|(turn|switch) on (the )?music|spotify|start spotify|open spotify" +
            "|continue (the )?music)$",
    )

    private fun music(t: String): Action? = when {
        PREVIOUS.containsMatchIn(t) -> Action.Previous
        NEXT.containsMatchIn(t) -> Action.Next
        PAUSE.matches(t) -> Action.Pause
        PLAY.matches(t) -> Action.Play
        else -> null
    }

    override fun stationQuery(spoken: String): String = EnglishNumbers.digitsAndLetters(spoken)

    // ---------------------------------------------------------------- miss handling

    private val COMMAND_VERBS = setOf(
        "play", "put", "set", "turn", "switch", "start", "stop", "pause", "resume", "skip", "cancel", "wake", "remind",
        "snooze", "mute", "unmute", "louder", "quieter", "next", "previous", "tune", "listen", "delete", "change",
    )
    private val COMMAND_NOUNS = Regex(
        "\\b(timers?|alarms?|radio|station|volume|music|spotify|weather|song|track|album|playlist|sound|date" +
            "|minutes?|hours?|seconds?|temperature|o'clock|forecast)\\b|\\bwhat time\\b",
    )

    /** Starts with a command verb or names something we control: worth a "Sorry, I didn't get that". */
    override fun looksLikeCommand(text: String): Boolean {
        val t = normalize(text)
        if (t.isEmpty()) return false
        if (parse(text) != null) return true
        return TextNormalizer.words(t).first() in COMMAND_VERBS || COMMAND_NOUNS.containsMatchIn(t)
    }

    private val INCOMPLETE_HEADS = setOf(
        "play", "put", "set", "timer", "alarm", "wake", "volume", "radio", "turn", "switch", "remind", "listen", "station",
    )
    private val INCOMPLETE_FRAME = INCOMPLETE_HEADS + setOf(
        "a", "an", "the", "for", "at", "to", "me", "us", "up", "on", "some", "song", "album", "playlist", "track", "new",
        "my", "please", "by", "in", "of",
    )
    private val DANGLING = setOf(
        "at", "for", "to", "by", "in", "the", "a", "an", "of", "and", "past", "every", "on",
    )

    /** "play", "set a timer", "wake me up at", "volume": the argument is still missing. */
    override fun isIncomplete(text: String): Boolean {
        val t = normalize(text)
        val w = TextNormalizer.words(t)
        if (w.isEmpty()) return false
        if (w.all { it in INCOMPLETE_FRAME } && w.any { it in INCOMPLETE_HEADS }) return true
        if (w.last() !in DANGLING || (w.first() !in COMMAND_VERBS && w.none { it in INCOMPLETE_HEADS })) return false
        // "play some music by" parses to the fallback Play; "stop the alarm" is complete.
        val a = parse(text)
        return a == null || a == Action.Play || a == Action.RadioResume
    }

    // ---------------------------------------------------------------- durations

    /**
     * "five minutes", "an hour and a half", "one and a half hours", "half an hour", "half a minute",
     * "a quarter of an hour", "1 hour 30 minutes", "ninety seconds", "a hundred and twenty seconds"
     * -> seconds (max 24 h).
     */
    fun parseDuration(text: String): Long? {
        var rest = EnglishNumbers.joinCompounds(text.lowercase().trim())
        var total = 0L
        fun take(re: Regex, value: (MatchResult) -> Long?) {
            rest = re.replace(rest) { m ->
                val v = value(m)
                if (v == null) m.value else {
                    total += v
                    " "
                }
            }
        }
        // "one and a half hours", "two and a half minutes"
        take(Regex("\\b(\\S+) and a half (hours?|minutes?)\\b")) { m ->
            amount(m.groupValues[1])?.let { it * unit(m.groupValues[2]) + unit(m.groupValues[2]) / 2 }
        }
        // "an hour and a half", "two hours and a half"
        take(Regex("\\b(\\S+) (hours?|minutes?) and a half\\b")) { m ->
            amount(m.groupValues[1])?.let { it * unit(m.groupValues[2]) + unit(m.groupValues[2]) / 2 }
        }
        take(Regex("\\bhalf (?:an |a )?(hour|minute)\\b")) { m -> unit(m.groupValues[1]) / 2 }
        take(Regex("\\b(three )?quarters? (?:of )?(?:an )?hour\\b")) { m -> if (m.groupValues[1].isEmpty()) 900L else 2700L }
        take(Regex("\\b(\\S+) ($UNITS)\\b")) { m -> amount(m.groupValues[1])?.let { it * unit(m.groupValues[2]) } }
        return total.takeIf { it in 1..(24 * 3600) }
    }

    private fun unit(u: String): Long = when {
        u.startsWith("h") -> 3600L
        u.startsWith("m") -> 60L
        else -> 1L
    }

    private fun amount(w: String): Long? = if (w == "a" || w == "an") 1L else EnglishNumbers.parse(w)?.toLong()

    // ---------------------------------------------------------------- clock times

    private val PM = Regex("\\bpm\\b|\\b(in the|this) (afternoon|evening)\\b|\\b(tomorrow|tonight) (afternoon|evening)\\b|\\bin the evening\\b")
    private val NIGHT = Regex("\\b(at night|tonight|in the night)\\b")
    private val AM = Regex("\\bam\\b|\\b(in the|this|tomorrow) morning\\b")

    /**
     * "7", "seven", "6:30", "seven thirty", "seven oh five", "half past seven", "half seven",
     * "quarter to eight", "ten past six", "6 am", "6 pm", "11 at night", "noon", "midnight"
     * -> (hour, minute) in 24-hour time.
     */
    fun parseClock(text: String): Pair<Int, Int>? {
        val t = EnglishNumbers.joinCompounds(text.lowercase().trim())
        val pm = PM.containsMatchIn(t)
        val night = !pm && NIGHT.containsMatchIn(t)
        val am = !pm && !night && AM.containsMatchIn(t)
        fun n(w: String?) = w?.let { EnglishNumbers.parse(it) }
        fun hour(w: String?): Int? {
            val h = n(w)?.takeIf { it in 0..23 } ?: return null
            return when {
                pm && h in 1..11 -> h + 12
                night && h in 6..11 -> h + 12
                night && h == 12 -> 0
                am && h == 12 -> 0
                else -> h
            }
        }
        if (Regex("\\b(noon|midday)\\b").containsMatchIn(t)) return Pair(12, 0)
        if (Regex("\\bmidnight\\b").containsMatchIn(t)) return Pair(0, 0)
        Regex("\\bhalf past (\\S+)").find(t)?.let { m -> hour(m.groupValues[1])?.let { return Pair(it, 30) } }
        Regex("\\b(?:a )?quarter past (\\S+)").find(t)?.let { m -> hour(m.groupValues[1])?.let { return Pair(it, 15) } }
        Regex("\\b(?:a )?quarter (?:to|till|of) (\\S+)").find(t)?.let { m ->
            hour(m.groupValues[1])?.let { return Pair((it + 23) % 24, 45) }
        }
        for (m in Regex("\\b(\\S+) (?:minutes? )?(past|to|after|till) (\\S+)").findAll(t)) {
            val min = n(m.groupValues[1])?.takeIf { it in 1..30 } ?: continue
            val h = hour(m.groupValues[3]) ?: continue
            val after = m.groupValues[2] == "past" || m.groupValues[2] == "after"
            return if (after) Pair(h, min) else Pair((h + 23) % 24, 60 - min)
        }
        Regex("\\b(\\d{1,2}):(\\d{2})\\b").find(t)?.let { m ->
            val h = hour(m.groupValues[1])
            val min = m.groupValues[2].toInt()
            if (h != null && min in 0..59) return Pair(h, min)
        }
        // British "half seven" = 7:30
        Regex("\\bhalf (\\S+)").find(t)?.let { m -> hour(m.groupValues[1])?.let { return Pair(it, 30) } }
        // First number that can be an hour, optionally followed by minutes ("thirty", "oh five").
        val words = TextNormalizer.words(t)
        for ((i, w) in words.withIndex()) {
            val h = hour(w) ?: continue
            val next = words.getOrNull(i + 1)
            if (next != null && UNIT_WORD.matches(next)) return null
            val min = if (next == "oh" || next == "o") {
                n(words.getOrNull(i + 2))?.takeIf { it in 0..9 } ?: 0
            } else {
                n(next)?.takeIf { it in 0..59 } ?: 0
            }
            return Pair(h, min)
        }
        return null
    }

    // ---------------------------------------------------------------- alarm repeat

    private val DAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
    private val DAY_NAME = DAYS.joinToString("|")
    private val DAILY = Regex("\\b(every ?day|daily|each day|every morning|every night|every evening)\\b")
    private val WEEKDAYS = Regex("\\b(weekdays?|workdays?|work days|working days|during the week|every weekday|business days)\\b")
    private val WEEKENDS = Regex("\\b(weekends?)\\b")
    private val DAY_RANGE = Regex("\\b($DAY_NAME)s? (?:to|through|thru|till|until) ($DAY_NAME)s?\\b")
    private val DAY_PLURAL = Regex("\\b($DAY_NAME)s\\b")
    private val DAY_SINGLE = Regex("\\b($DAY_NAME)\\b")
    private val EVERY = Regex("\\b(every|each)\\b")

    private val EXCEPT = Regex("\\b(except|but not)\\b")

    /**
     * "every day" DAILY, "on weekdays" WEEKDAYS, "on weekends" WEEKENDS, "mondays and fridays",
     * "every day except sundays" -> [Repeat] mask.
     */
    fun parseRepeat(t: String): Int {
        EXCEPT.find(t)?.let { m ->
            val base = repeatOf(t.substring(0, m.range.first)).takeIf { it != Repeat.ONCE } ?: Repeat.DAILY
            val except = repeatOf("every " + t.substring(m.range.last + 1))
            return (base and except.inv()).takeIf { it != 0 } ?: base
        }
        return repeatOf(t)
    }

    private fun repeatOf(t: String): Int {
        DAY_RANGE.find(t)?.let { m ->
            val from = DAYS.indexOf(m.groupValues[1]) + 1
            val to = DAYS.indexOf(m.groupValues[2]) + 1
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
        for (m in DAY_PLURAL.findAll(t)) bits = bits or Repeat.of(DAYS.indexOf(m.groupValues[1]) + 1)
        if (EVERY.containsMatchIn(t)) {
            for (m in DAY_SINGLE.findAll(t)) bits = bits or Repeat.of(DAYS.indexOf(m.groupValues[1]) + 1)
        }
        if (bits != 0) return bits
        if (WEEKDAYS.containsMatchIn(t)) return Repeat.WEEKDAYS
        if (WEEKENDS.containsMatchIn(t)) return Repeat.WEEKENDS
        if (DAILY.containsMatchIn(t)) return Repeat.DAILY
        return Repeat.ONCE
    }
}
