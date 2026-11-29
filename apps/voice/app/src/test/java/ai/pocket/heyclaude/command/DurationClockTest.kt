package ai.pocket.heyclaude.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Numbers, durations ("ten minutes"), clock times ("half past seven") and alarm repeats in both languages. */
class DurationClockTest {

    @Test
    fun germanDuration() = assertTable(
        listOf(
            "zehn minuten" to 600L,
            "eine minute" to 60L,
            "eine stunde und fünf minuten" to 3900L,
            "halbe stunde" to 1800L,
            "viertelstunde" to 900L,
            "anderthalb stunden" to 5400L,
            "neunzig sekunden" to 90L,
            "90 sekunden" to 90L,
            "fünfundzwanzig minuten" to 1500L,
            "dreißig stunden" to null,
            "minuten" to null,
            "" to null,
            "zwo minuten" to 120L,
            "eineinhalb minuten" to 90L,
            "zweieinhalb stunden" to 9000L,
            "zwei einhalb stunden" to 9000L,
            "dreiviertelstunde" to 2700L,
            "eine dreiviertelstunde" to 2700L,
            "drei viertel stunde" to 2700L,
            "eine viertel stunde" to 900L,
            "eine halbe stunde" to 1800L,
            "einer halben stunde" to 1800L,
            "halbe minute" to 30L,
            "eine halbe minute" to 30L,
            "hundertzwanzig sekunden" to 120L,
            "hundert zwanzig sekunden" to 120L,
            "ein hundert sekunden" to 100L,
            "dreihundert sekunden" to 300L,
            "eine stunde dreißig" to 5400L,
            "zwei minuten dreißig" to 150L,
            "eine stunde und eine halbe" to 5400L,
            "zwei stunden zehn minuten" to 7800L,
            "vierundzwanzig stunden" to 86400L,
            "fünf und vierzig minuten" to 2700L,
            "1 stunde" to 3600L,
        ),
        GermanParser::parseDuration,
    )

    @Test
    fun germanClock() = assertTable(
        listOf(
            "sieben uhr" to Pair(7, 0),
            "sieben uhr dreißig" to Pair(7, 30),
            "zwanzig uhr fünfzehn" to Pair(20, 15),
            "halb sieben" to Pair(6, 30),
            "halb eins" to Pair(0, 30),
            "viertel nach acht" to Pair(8, 15),
            "viertel vor acht" to Pair(7, 45),
            "wecker um sechs" to Pair(6, 0),
            "wecker für 7" to Pair(7, 0),
            "fünfundzwanzig uhr" to null,
            "wecker" to null,
            "sieben dreißig" to Pair(7, 30),
            "7:30" to Pair(7, 30),
            "19:45" to Pair(19, 45),
            "sieben uhr abends" to Pair(19, 0),
            "halb acht abends" to Pair(19, 30),
            "zwanzig nach sieben" to Pair(7, 20),
            "zehn vor acht" to Pair(7, 50),
            "fünf minuten vor acht" to Pair(7, 55),
            "fünf vor halb acht" to Pair(7, 25),
            "fünf nach halb acht" to Pair(7, 35),
            "zehn vor halb sieben" to Pair(6, 20),
            "nachts um zwei" to Pair(2, 0),
            "um elf uhr nachts" to Pair(23, 0),
            "zwölf uhr nachts" to Pair(0, 0),
            "zwölf uhr mittags" to Pair(12, 0),
            "um eins mittags" to Pair(13, 0),
            "mitternacht" to Pair(0, 0),
            "um mitternacht" to Pair(0, 0),
            "mittags" to Pair(12, 0),
            "um sieben morgens" to Pair(7, 0),
            "um sechs uhr früh" to Pair(6, 0),
            "um zehn uhr vormittags" to Pair(10, 0),
            "um drei uhr nachmittags" to Pair(15, 0),
            "um halb vier nachmittags" to Pair(15, 30),
            "um acht am abend" to Pair(20, 0),
            "heute abend um neun" to Pair(21, 0),
            "morgen früh um sechs" to Pair(6, 0),
            "morgen um sieben" to Pair(7, 0),
            "dreiviertel acht" to Pair(7, 45),
            "viertel acht" to Pair(7, 15),
            "sieben uhr fünf" to Pair(7, 5),
            "um zwo" to Pair(2, 0),
            "um sieben fünfundvierzig" to Pair(7, 45),
            "vierundzwanzig uhr" to Pair(0, 0),
            "null uhr dreißig" to Pair(0, 30),
            "um zwanzig uhr" to Pair(20, 0),
            "zwanzig uhr abends" to Pair(20, 0),
            "auf fünf minuten" to null,
        ),
        GermanParser::parseClock,
    )

    @Test
    fun germanRepeat() = assertTable(
        listOf(
            "um sieben" to Repeat.ONCE,
            "morgen um sieben" to Repeat.ONCE,
            "am montag um sieben" to Repeat.ONCE,
            "jeden tag" to Repeat.DAILY,
            "täglich" to Repeat.DAILY,
            "jeden morgen" to Repeat.DAILY,
            "werktags" to Repeat.WEEKDAYS,
            "an werktagen" to Repeat.WEEKDAYS,
            "jeden werktag" to Repeat.WEEKDAYS,
            "wochentags" to Repeat.WEEKDAYS,
            "unter der woche" to Repeat.WEEKDAYS,
            "montags bis freitags" to Repeat.WEEKDAYS,
            "von montag bis freitag" to Repeat.WEEKDAYS,
            "am wochenende" to Repeat.WEEKENDS,
            "samstags und sonntags" to Repeat.WEEKENDS,
            "jeden montag" to Repeat.of(1),
            "montags" to Repeat.of(1),
            "immer freitags" to Repeat.of(5),
            "jeden sonntag" to Repeat.of(7),
            "jeden sonnabend" to Repeat.of(6),
            "montags und donnerstags" to (Repeat.of(1) or Repeat.of(4)),
            "jeden dienstag und donnerstag" to (Repeat.of(2) or Repeat.of(4)),
            "dienstag bis donnerstag" to (Repeat.of(2) or Repeat.of(3) or Repeat.of(4)),
            "freitags bis montags" to (Repeat.of(5) or Repeat.of(6) or Repeat.of(7) or Repeat.of(1)),
            "jeden tag außer sonntags" to (Repeat.DAILY and Repeat.of(7).inv()),
            "täglich außer am wochenende" to Repeat.WEEKDAYS,
            "außer montags" to (Repeat.DAILY and Repeat.of(1).inv()),
        ),
        GermanParser::parseRepeat,
    )

    @Test
    fun englishDuration() = assertTable(
        listOf(
            "five minutes" to 300L,
            "a minute" to 60L,
            "an hour" to 3600L,
            "an hour and a half" to 5400L,
            "one and a half hours" to 5400L,
            "two and a half minutes" to 150L,
            "half an hour" to 1800L,
            "a quarter of an hour" to 900L,
            "three quarters of an hour" to 2700L,
            "1 hour 30 minutes" to 5400L,
            "an hour and five minutes" to 3900L,
            "ninety seconds" to 90L,
            "twenty-five minutes" to 1500L,
            "5 mins" to 300L,
            "thirty hours" to null,
            "minutes" to null,
            "" to null,
            "one hundred seconds" to 100L,
            "a hundred seconds" to 100L,
            "a hundred and twenty seconds" to 120L,
            "two hundred fifty seconds" to 250L,
            "half a minute" to 30L,
            "twenty five minutes" to 1500L,
            "two hours and a half" to 9000L,
        ),
        EnglishParser::parseDuration,
    )

    @Test
    fun englishClock() = assertTable(
        listOf(
            "7" to Pair(7, 0),
            "at seven" to Pair(7, 0),
            "6:30" to Pair(6, 30),
            "seven thirty" to Pair(7, 30),
            "seven forty-five" to Pair(7, 45),
            "seven oh five" to Pair(7, 5),
            "seven o'clock" to Pair(7, 0),
            "half past seven" to Pair(7, 30),
            "quarter past eight" to Pair(8, 15),
            "quarter to eight" to Pair(7, 45),
            "ten past six" to Pair(6, 10),
            "twenty to seven" to Pair(6, 40),
            "6 am" to Pair(6, 0),
            "6 pm" to Pair(18, 0),
            "12 am" to Pair(0, 0),
            "12 pm" to Pair(12, 0),
            "half past seven pm" to Pair(19, 30),
            "quarter to eight pm" to Pair(19, 45),
            "seven in the evening" to Pair(19, 0),
            "noon" to Pair(12, 0),
            "midnight" to Pair(0, 0),
            "at 18:15" to Pair(18, 15),
            "no time here" to null,
            "seven forty five" to Pair(7, 45),
            "7:30 pm" to Pair(19, 30),
            "eleven at night" to Pair(23, 0),
            "two at night" to Pair(2, 0),
            "tonight at nine" to Pair(21, 0),
            "three in the afternoon" to Pair(15, 0),
            "six in the morning" to Pair(6, 0),
            "tomorrow morning at seven" to Pair(7, 0),
            "a quarter past seven" to Pair(7, 15),
            "half seven" to Pair(7, 30),
            "twelve noon" to Pair(12, 0),
            "five after six" to Pair(6, 5),
            "ten minutes past six" to Pair(6, 10),
            "in ten minutes" to null,
        ),
        EnglishParser::parseClock,
    )

    @Test
    fun englishRepeat() = assertTable(
        listOf(
            "at seven" to Repeat.ONCE,
            "on monday" to Repeat.ONCE,
            "every day" to Repeat.DAILY,
            "everyday" to Repeat.DAILY,
            "daily" to Repeat.DAILY,
            "every weekday" to Repeat.WEEKDAYS,
            "on weekdays" to Repeat.WEEKDAYS,
            "monday to friday" to Repeat.WEEKDAYS,
            "monday through friday" to Repeat.WEEKDAYS,
            "on weekends" to Repeat.WEEKENDS,
            "every weekend" to Repeat.WEEKENDS,
            "every monday" to Repeat.of(1),
            "on mondays" to Repeat.of(1),
            "mondays and wednesdays" to (Repeat.of(1) or Repeat.of(3)),
            "every tuesday and thursday" to (Repeat.of(2) or Repeat.of(4)),
            "on sundays" to Repeat.of(7),
            "every day except sundays" to (Repeat.DAILY and Repeat.of(7).inv()),
            "every day except weekends" to Repeat.WEEKDAYS,
        ),
        EnglishParser::parseRepeat,
    )

    @Test
    fun germanNumbers() {
        assertEquals(25, GermanNumbers.parse("fünfundzwanzig"))
        assertEquals(1, GermanNumbers.parse("eine"))
        assertEquals(100, GermanNumbers.parse("hundert"))
        assertNull(GermanNumbers.parse("stunde"))
        assertEquals("fünfundzwanzig minuten", GermanNumbers.joinCompounds("fünf und zwanzig minuten"))
        assertEquals("swr3", GermanNumbers.digitsAndLetters("s w r drei"))
        assertEquals("bayern 3", GermanNumbers.digitsAndLetters("bayern drei"))
        assertEquals("1 live", GermanNumbers.digitsAndLetters("eins live"))
        assertEquals("1 live", GermanParser.stationQuery("eins life"))
    }

    @Test
    fun germanNumberWords() = assertTable(
        listOf(
            "null" to 0,
            "zwo" to 2,
            "zwölf" to 12,
            "neunzehn" to 19,
            "dreißig" to 30,
            "einundzwanzig" to 21,
            "neunundneunzig" to 99,
            "einhundert" to 100,
            "hunderteins" to 101,
            "hundertzwanzig" to 120,
            "hundertundzwanzig" to 120,
            "zweihundert" to 200,
            "zweihundertfünfzig" to 250,
            "dreihundertsechzig" to 360,
            "neunhundertneunundneunzig" to 999,
            "120" to 120,
            "hundertnull" to null,
            "zehnhundert" to null,
            "minute" to null,
        ),
        GermanNumbers::parse,
    )

    @Test
    fun germanAmounts() = assertTable(
        listOf(
            "halbe" to 0.5,
            "viertel" to 0.25,
            "dreiviertel" to 0.75,
            "anderthalb" to 1.5,
            "eineinhalb" to 1.5,
            "zweieinhalb" to 2.5,
            "zwölfeinhalb" to 12.5,
            "drei" to 3.0,
            "stunde" to null,
        ),
        GermanNumbers::parseAmount,
    )

    @Test
    fun germanJoins() = assertTable(
        listOf(
            "zwei hundert fünfzig" to "zweihundertfünfzig",
            "hundert und zwanzig sekunden" to "hundertzwanzig sekunden",
            "ein hundert" to "einhundert",
            "zwei einhalb minuten" to "zweieinhalb minuten",
            "eine viertel stunde" to "eine viertelstunde",
            "drei viertel stunde" to "dreiviertelstunde",
            "sieben zwanzig" to "sieben zwanzig",
            "hundert minuten" to "hundert minuten",
        ),
        GermanNumbers::joinCompounds,
    )

    @Test
    fun englishNumbers() {
        assertEquals(7, EnglishNumbers.parse("seven"))
        assertEquals(13, EnglishNumbers.parse("13"))
        assertEquals(25, EnglishNumbers.parse("twenty-five"))
        assertEquals(100, EnglishNumbers.parse("hundred"))
        assertNull(EnglishNumbers.parse("a"))
        assertNull(EnglishNumbers.parse("twenty-zero"))
        assertEquals("forty-five minutes", EnglishNumbers.joinCompounds("forty five minutes"))
        assertEquals("bbc radio 1", EnglishNumbers.digitsAndLetters("b b c radio one"))
        assertEquals("kexp", EnglishNumbers.digitsAndLetters("k e x p"))
        assertEquals("bbc radio 1", EnglishParser.stationQuery("BBC radio one"))
        assertEquals("swr3", GermanParser.stationQuery("s w r drei"))
    }

    @Test
    fun englishJoins() = assertTable(
        listOf(
            "one hundred" to "100",
            "a hundred and twenty seconds" to "120 seconds",
            "two hundred fifty" to "250",
            "a hundred and twenty-five" to "125",
            "a hundred seconds" to "100 seconds",
            "seven thirty" to "seven thirty",
            "twenty five" to "twenty-five",
        ),
        EnglishNumbers::joinCompounds,
    )
}
