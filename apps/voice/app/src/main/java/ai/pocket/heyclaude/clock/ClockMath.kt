package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance
import ai.pocket.heyclaude.speech.WeatherCondition
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Pure logic for the clock actions (JVM-tested): WMO codes, remaining time, alarm days and every
 * overlay text Spot Voice shows on the Spot Clock (see "overlay"). Alarm times follow the clock's rules
 * (apps/clock AlarmMath): next occurrence strictly after now, DST-safe.
 */
internal object ClockMath {
    /** WMO weather code (Open-Meteo) -> condition. */
    fun condition(wmo: Int?): WeatherCondition = when (wmo) {
        0 -> WeatherCondition.CLEAR
        1 -> WeatherCondition.MAINLY_CLEAR
        2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY
        45, 48 -> WeatherCondition.FOG
        51, 53, 55 -> WeatherCondition.DRIZZLE
        56, 57, 66, 67 -> WeatherCondition.FREEZING_RAIN
        61, 63 -> WeatherCondition.RAIN
        65, 82 -> WeatherCondition.HEAVY_RAIN
        80, 81 -> WeatherCondition.RAIN_SHOWERS
        71, 73, 75, 77 -> WeatherCondition.SNOW
        85, 86 -> WeatherCondition.SNOW_SHOWERS
        95, 96, 99 -> WeatherCondition.THUNDERSTORM
        else -> WeatherCondition.UNKNOWN
    }

    private val RAINY = setOf(
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN,
        WeatherCondition.FREEZING_RAIN, WeatherCondition.RAIN_SHOWERS, WeatherCondition.THUNDERSTORM,
    )

    /** Rain is likely: a rain code, or a precipitation probability of 50 % or more. */
    fun rainLikely(c: WeatherCondition, rainProbMax: Int?): Boolean = c in RAINY || (rainProbMax ?: 0) >= 50

    /** Whole seconds left until [endMs], rounded up (4.2 s left -> 5); 0 when over. */
    fun remainingSeconds(endMs: Long, nowMs: Long): Long = if (endMs <= nowMs) 0 else (endMs - nowMs + 999) / 1000

    /** First instant after [nowMs] with local time [hour]:[minute] on a day of [repeat] (0 = any); -1 if invalid. */
    fun nextAlarm(nowMs: Long, hour: Int, minute: Int, repeat: Int, zone: ZoneId): Long {
        if (hour !in 0..23 || minute !in 0..59) return -1
        val mask = repeat and Repeat.DAILY
        val t = LocalTime.of(hour, minute)
        val d = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        for (i in 0..8) {
            val day = d.plusDays(i.toLong())
            if (mask != Repeat.ONCE && (mask and Repeat.of(day.dayOfWeek.value)) == 0) continue
            val ms = ZonedDateTime.of(day, t, zone).toInstant().toEpochMilli()
            if (ms > nowMs) return ms
        }
        return -1
    }

    /** Calendar days from the local date of [nowMs] to that of [atMs] (0 = today, 1 = tomorrow). */
    fun dayOffset(nowMs: Long, atMs: Long, zone: ZoneId): Int {
        val a = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val b = Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(a, b).toInt()
    }

    /**
     * AlarmSet.dayOffset: for a one-off alarm 0 (still ahead today) or 1 (tomorrow), from the
     * clock's [alarmAtMs] when known, else computed; always 0 for repeating alarms.
     */
    fun alarmSetDayOffset(nowMs: Long, hour: Int, minute: Int, repeat: Int, zone: ZoneId, alarmAtMs: Long = 0): Int {
        if ((repeat and Repeat.DAILY) != Repeat.ONCE) return 0
        val at = if (alarmAtMs > nowMs) alarmAtMs else nextAlarm(nowMs, hour, minute, Repeat.ONCE, zone)
        return if (at < 0) 0 else dayOffset(nowMs, at, zone).coerceIn(0, 1)
    }

    /** Local date [offset] days after the date of [nowMs]. */
    fun date(nowMs: Long, offset: Int, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().plusDays(offset.toLong())

    // ------------------------------------------------------------ overlay --
    //
    // The overlay protocol of the Spot Clock (ClockApi "overlay"): text = line 1, optionally
    // "\n" and line 2. Line 1 may start with an icon token ":<name>: " ([Icon]); the clock draws
    // that line icon in its card (else the icon of the overlay kind) and never draws emoji.
    // Everything here is sentence case in the command language; the clock sets its own labels.

    /** Icon tokens the Spot Clock draws; the token is the lower-case name, e.g. ":timer: ". */
    enum class Icon {
        TIMER, ALARM, SNOOZE, SLEEP, TIME, DATE, WEATHER, RAIN, MUSIC, RADIO, VOLUME, MUTE, HELP,
        QUESTION, ERROR, CHECK, MIC;

        val token: String get() = ":" + name.lowercase(Locale.ROOT) + ": "
    }

    /** One line stays well inside the clock's 120 characters for the whole text. */
    private const val MAX_LINE = 52
    private const val SEP = " · "

    private val DAYS_DE = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    private val DAYS_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun de(lang: String) = lang != "en"

    private val SPACES = Regex("\\s+")

    /** One line: no line breaks or runs of spaces, at most [max] characters ("…" when cut). */
    private fun line(s: String, max: Int = MAX_LINE): String {
        val t = s.replace(SPACES, " ").trim()
        return if (t.length <= max) t else t.take(max - 1).trimEnd() + "…"
    }

    /** ":<icon>: line1" plus "\n" line2 when there is one. */
    fun card(icon: Icon?, line1: String, line2: String? = null): String {
        val first = (icon?.token ?: "") + line(line1)
        val second = line2?.let { line(it) }?.takeIf { it.isNotEmpty() }
        return if (second == null) first else "$first\n$second"
    }

    /**
     * Words of the command vocabulary that are written with a capital letter (Vosk writes
     * everything in lower case): German nouns, English "I" and days. Words that are a noun only
     * sometimes ("morgen", "viertel") stay as heard.
     */
    private val CAPITALIZED_DE = (
        "musik lied lieder song titel stück pause ruhe stille wiedergabe spotify timer countdown eieruhr stoppuhr " +
            "schlaf zeit restzeit status schlummertaste weilchen sekunde sekunden minute minuten stunde stunden " +
            "viertelstunde dreiviertelstunde wecker weckruf alarm uhr uhrzeit mitternacht mittag vormittag nachmittag " +
            "abend nacht tag tage woche wochenende wochenenden werktag werktagen arbeitstag arbeitstagen wochentag " +
            "wochentagen montag dienstag mittwoch donnerstag freitag samstag sonnabend sonntag lautstärke maximum " +
            "minimum hälfte prozent ton lautsprecher radio radiosender sender datum wetter wetterbericht " +
            "wettervorhersage vorhersage regen schnee sonne temperatur temperaturen gewitter grad band künstler " +
            "interpret sänger sängerin hilfe befehle abbruch alexa claude jarvis"
        ).split(' ').toSet()
    private val CAPITALIZED_EN = (
        "i i'd i'm i'll i've monday tuesday wednesday thursday friday saturday sunday spotify alexa claude jarvis"
        ).split(' ').toSet()

    private fun capital(s: String) = s.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

    /**
     * What was heard, in quotes, with a capital first letter (and, as Vosk writes everything in
     * lower case, capital nouns in German): „Timer zehn Minuten“ / “Timer ten minutes”; "" for nothing.
     */
    fun quote(heard: String?, lang: String): String {
        val t = line(heard.orEmpty(), MAX_LINE - 2)
        if (t.isEmpty()) return ""
        val words = if (de(lang)) CAPITALIZED_DE else CAPITALIZED_EN
        val text = capital(t.split(' ').joinToString(" ") { w -> if (w.lowercase(Locale.ROOT) in words) capital(w) else w })
        return if (de(lang)) "„$text“" else "“$text”"
    }

    /** [overlay] with what was heard as line 2, unless it has a line 2 already or nothing was heard. */
    fun withHeard(overlay: String, heard: String?, lang: String): String {
        val q = quote(heard, lang)
        return if (q.isEmpty() || '\n' in overlay) overlay else "$overlay\n$q"
    }

    fun hhmm(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    /** "10:00", "1:05:00". */
    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
        else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }

    /** "" once, "täglich" / "daily", else runs of days: "Mo–Fr", "Sa, So", "Mo, Mi, Fr". */
    fun repeatLabel(repeat: Int, lang: String): String {
        val mask = repeat and Repeat.DAILY
        if (mask == Repeat.ONCE) return ""
        if (mask == Repeat.DAILY) return if (de(lang)) "täglich" else "daily"
        val names = if (de(lang)) DAYS_DE else DAYS_EN
        val parts = mutableListOf<String>()
        var i = 0
        while (i < 7) {
            if ((mask and (1 shl i)) == 0) {
                i++
                continue
            }
            var j = i
            while (j + 1 < 7 && (mask and (1 shl (j + 1))) != 0) j++
            when {
                j - i >= 2 -> parts += "${names[i]}–${names[j]}"
                j > i -> { parts += names[i]; parts += names[j] }
                else -> parts += names[i]
            }
            i = j + 1
        }
        return parts.joinToString(", ")
    }

    // ---- listening and what was heard (CommandSession)

    /** LISTENING: the clock adds its own dots, no icon token. */
    fun listeningOverlay(lang: String) = if (de(lang)) "Ich höre zu" else "Listening"

    /** HEARD: just what was heard, while Spot works on it. */
    fun heardOverlay(heard: String, lang: String) = quote(heard, lang)

    fun notUnderstoodOverlay(heard: String?, lang: String) =
        card(Icon.QUESTION, if (de(lang)) "Nicht verstanden" else "Didn't catch that", quote(heard, lang))

    /** Short words for a failed command; the spoken error says the rest. */
    private fun errorLabel(kind: ErrorKind, lang: String): String {
        val d = de(lang)
        return when (kind) {
            ErrorKind.SPOTIFY_FAILED -> if (d) "Nicht abspielbar" else "Can't play that"
            ErrorKind.STATION_NOT_FOUND -> if (d) "Sender nicht gefunden" else "Station not found"
            ErrorKind.NO_INTERNET -> if (d) "Kein Internet" else "No internet"
            ErrorKind.NO_WEATHER -> if (d) "Keine Wetterdaten" else "No weather data"
            ErrorKind.CLOCK_MISSING -> if (d) "Uhr antwortet nicht" else "Clock not responding"
            ErrorKind.NOT_SUPPORTED -> if (d) "Kann ich noch nicht" else "Can't do that yet"
            ErrorKind.GENERIC -> if (d) "Etwas ging schief" else "Something went wrong"
        }
    }

    /** A failed command, what was heard below. */
    fun errorOverlay(kind: ErrorKind, heard: String?, lang: String) = card(Icon.ERROR, errorLabel(kind, lang), quote(heard, lang))

    fun helpOverlay(lang: String) =
        if (de(lang)) card(Icon.HELP, "Sag zum Beispiel", "„Timer für zehn Minuten“")
        else card(Icon.HELP, "Try saying", "“Timer for ten minutes”")

    /**
     * The card for a command's answer, or null for none. A handler's own [overlay] gets what was
     * [heard] as line 2 when it is a plain confirmation (OK, INFO) without one. Without an
     * overlay, errors, "not understood" and help get a card of their own; other answers
     * (music keys, stop while ringing, ...) show none.
     */
    fun resultOverlay(overlay: String?, kind: OverlayKind, say: Utterance?, heard: String?, lang: String): Pair<String, OverlayKind>? =
        when {
            overlay != null ->
                (if (kind == OverlayKind.OK || kind == OverlayKind.INFO) withHeard(overlay, heard, lang) else overlay) to kind
            say is Utterance.Error -> errorOverlay(say.kind, heard, lang) to OverlayKind.ERROR
            say === Utterance.NotUnderstood -> notUnderstoodOverlay(heard, lang) to OverlayKind.ERROR
            say === Utterance.Help -> helpOverlay(lang) to OverlayKind.INFO
            else -> null
        }

    // ---- timer, alarm, snooze, sleep timer

    /** "Timer · 10:00" (set, or the time left). */
    fun timerOverlay(seconds: Long) = card(Icon.TIMER, "Timer" + SEP + duration(seconds))

    fun timerOffOverlay(lang: String) = card(Icon.TIMER, if (de(lang)) "Timer aus" else "Timer off")

    fun noTimerOverlay(lang: String) = card(Icon.TIMER, if (de(lang)) "Kein Timer" else "No timer")

    /** "Wecker · 06:30", "Wecker · 06:30 morgen", "Wecker · 06:30 Mo–Fr" / "Alarm · 06:30 Mon–Fri". */
    fun alarmOverlay(hour: Int, minute: Int, repeat: Int, dayOffset: Int, lang: String): String {
        val days = repeatLabel(repeat, lang)
        val tail = when {
            days.isNotEmpty() -> " $days"
            dayOffset == 1 -> if (de(lang)) " morgen" else " tomorrow"
            else -> ""
        }
        return card(Icon.ALARM, (if (de(lang)) "Wecker" else "Alarm") + SEP + hhmm(hour, minute) + tail)
    }

    fun alarmOffOverlay(lang: String) = card(Icon.ALARM, if (de(lang)) "Wecker aus" else "Alarm off")

    fun noAlarmOverlay(lang: String) = card(Icon.ALARM, if (de(lang)) "Kein Wecker" else "No alarm")

    fun snoozeOverlay(minutes: Int, lang: String) =
        card(Icon.SNOOZE, if (de(lang)) "Schlummern$SEP$minutes Min." else "Snooze$SEP$minutes min")

    /** "Einschlaf-Timer · 30 Min." (whole minutes, rounded up). */
    fun sleepOverlay(seconds: Long, lang: String): String {
        val min = ((seconds.coerceAtLeast(1) + 59) / 60)
        return card(Icon.SLEEP, if (de(lang)) "Einschlaf-Timer$SEP$min Min." else "Sleep timer$SEP$min min")
    }

    fun sleepOffOverlay(lang: String) = card(Icon.SLEEP, if (de(lang)) "Einschlaf-Timer aus" else "Sleep timer off")

    // ---- time, date, weather

    fun timeOverlay(hour: Int, minute: Int) = card(Icon.TIME, hhmm(hour, minute))

    /** "So, 29.11." / "Sun, Nov 29". */
    fun dateOverlay(d: LocalDate, lang: String): String {
        val wd = d.dayOfWeek.value - 1
        return card(
            Icon.DATE,
            if (de(lang)) "${DAYS_DE[wd]}, ${d.dayOfMonth}.${d.monthValue}."
            else "${DAYS_EN[wd]}, ${MONTHS_EN[d.monthValue - 1]} ${d.dayOfMonth}",
        )
    }

    /** Rain icon for wet conditions, else the weather icon. */
    fun weatherIcon(c: WeatherCondition): Icon = if (c in RAINY) Icon.RAIN else Icon.WEATHER

    /**
     * Short word for the card ("Regen", "Wolkig"), null when unknown. Same words as the clock's
     * weather complication (KLAR, HEITER, WOLKIG, BEDECKT, NEBEL …), so face and card agree;
     * "Klar" / "Clear" instead of "Sonnig" also fits code 0 at night.
     */
    fun conditionLabel(c: WeatherCondition, lang: String): String? {
        val d = de(lang)
        return when (c) {
            WeatherCondition.CLEAR -> if (d) "Klar" else "Clear"
            WeatherCondition.MAINLY_CLEAR -> if (d) "Heiter" else "Mainly clear"
            WeatherCondition.PARTLY_CLOUDY -> if (d) "Wolkig" else "Partly cloudy"
            WeatherCondition.CLOUDY -> if (d) "Bedeckt" else "Overcast"
            WeatherCondition.FOG -> if (d) "Nebel" else "Fog"
            WeatherCondition.DRIZZLE -> if (d) "Nieselregen" else "Drizzle"
            WeatherCondition.RAIN -> if (d) "Regen" else "Rain"
            WeatherCondition.HEAVY_RAIN -> if (d) "Starker Regen" else "Heavy rain"
            WeatherCondition.FREEZING_RAIN -> if (d) "Eisregen" else "Freezing rain"
            WeatherCondition.RAIN_SHOWERS -> if (d) "Schauer" else "Showers"
            WeatherCondition.SNOW -> if (d) "Schnee" else "Snow"
            WeatherCondition.SNOW_SHOWERS -> if (d) "Schneeschauer" else "Snow showers"
            WeatherCondition.THUNDERSTORM -> if (d) "Gewitter" else "Thunderstorm"
            WeatherCondition.UNKNOWN -> null
        }
    }

    /**
     * ":rain: 12° · Regen" over "↑14° ↓4°" (today, with the current temperature), or
     * ":weather: Wolkig" over "↑9° ↓-2°". [lang] defaults to the command language.
     */
    fun weatherOverlay(c: WeatherCondition, tempNow: Int?, max: Int, min: Int, lang: String = ClockEnv.lang()): String {
        val first = listOfNotNull(tempNow?.let { "$it°" }, conditionLabel(c, lang)).joinToString(SEP)
        return card(weatherIcon(c), first.ifEmpty { if (de(lang)) "Wetter" else "Weather" }, "↑$max° ↓$min°")
    }

    // ---- music and volume (MediaActions)

    /** While Spotify starts: ":music: Kings of Leon" over "Spotify". */
    fun spotifyOverlay(query: String) = card(Icon.MUSIC, query, "Spotify")

    fun spotifyFailedOverlay(query: String, lang: String) =
        card(Icon.ERROR, errorLabel(ErrorKind.SPOTIFY_FAILED, lang), line(query, MAX_LINE - 10) + SEP + "Spotify")

    fun radioOverlay(station: String) = card(Icon.RADIO, station)

    /** "What is playing": the title, with the artist (and the app, if known) below. */
    fun nowPlayingOverlay(title: String, artist: String?, source: String?): String {
        val below = listOfNotNull(artist?.trim()?.takeIf { it.isNotEmpty() }, source).joinToString(SEP)
        return card(Icon.MUSIC, title, below)
    }

    fun volumeOverlay(level: Int, lang: String) = card(Icon.VOLUME, (if (de(lang)) "Lautstärke " else "Volume ") + level)

    fun muteOverlay(lang: String) = card(Icon.MUTE, if (de(lang)) "Stumm" else "Muted")
}
