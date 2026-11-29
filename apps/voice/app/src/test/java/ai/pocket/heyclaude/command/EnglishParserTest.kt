package ai.pocket.heyclaude.command

import ai.pocket.heyclaude.command.Action.Alarm
import ai.pocket.heyclaude.command.Action.AlarmCancel
import ai.pocket.heyclaude.command.Action.AlarmQuery
import ai.pocket.heyclaude.command.Action.DateQuery
import ai.pocket.heyclaude.command.Action.Help
import ai.pocket.heyclaude.command.Action.Mute
import ai.pocket.heyclaude.command.Action.Nevermind
import ai.pocket.heyclaude.command.Action.Next
import ai.pocket.heyclaude.command.Action.Pause
import ai.pocket.heyclaude.command.Action.Play
import ai.pocket.heyclaude.command.Action.PlaySearch
import ai.pocket.heyclaude.command.Action.Previous
import ai.pocket.heyclaude.command.Action.Radio
import ai.pocket.heyclaude.command.Action.RadioNext
import ai.pocket.heyclaude.command.Action.RadioResume
import ai.pocket.heyclaude.command.Action.RadioStop
import ai.pocket.heyclaude.command.Action.SleepTimer
import ai.pocket.heyclaude.command.Action.SleepTimerCancel
import ai.pocket.heyclaude.command.Action.Snooze
import ai.pocket.heyclaude.command.Action.TimeQuery
import ai.pocket.heyclaude.command.Action.Timer
import ai.pocket.heyclaude.command.Action.TimerCancel
import ai.pocket.heyclaude.command.Action.TimerQuery
import ai.pocket.heyclaude.command.Action.Unmute
import ai.pocket.heyclaude.command.Action.Volume
import ai.pocket.heyclaude.command.Action.VolumeSet
import ai.pocket.heyclaude.command.Action.WeatherQuery
import ai.pocket.heyclaude.command.Action.WhatsPlaying
import org.junit.Assert.assertEquals
import org.junit.Test

/** English command table: the documented grammar plus the variants Vosk writes. */
class EnglishParserTest {

    @Test
    fun music() = assertTable(
        listOf(
            "play queen" to PlaySearch("queen"),
            "play queen on spotify" to PlaySearch("queen"),
            "Hey Claude, play Queen on Spotify." to PlaySearch("queen"),
            "chatgpt play the beatles" to PlaySearch("the beatles"),
            "can you play songs by adele" to PlaySearch("adele", SearchKind.ARTIST),
            "play some jazz" to PlaySearch("jazz"),
            "play the album thriller" to PlaySearch("thriller", SearchKind.ALBUM),
            "pause" to Pause,
            "stop" to Pause,
            "stop the music" to Pause,
            "resume" to Play,
            "continue" to Play,
            "play" to Play,
            "play some music" to Play,
            "next" to Next,
            "skip" to Next,
            "next song please" to Next,
            "skip this song" to Next,
            "play the next song" to Next,
            "previous" to Previous,
            "go back" to Previous,
            "previous song" to Previous,
            "louder" to Volume(2),
            "volume up" to Volume(2),
            "turn it up" to Volume(2),
            "much louder" to Volume(4),
            "quieter" to Volume(-2),
            "volume down" to Volume(-2),
            "turn it down" to Volume(-2),
            "much quieter" to Volume(-4),
        ),
        EnglishParser::parse,
    )

    /** A sentence that starts with a play verb is always a search, never a control word. */
    @Test
    fun playSentences() = assertTable(
        listOf(
            "play hey jude" to PlaySearch("hey jude"),
            "play stop and stare" to PlaySearch("stop and stare"),
            "play back in black" to PlaySearch("back in black"),
            "play skip to my lou" to PlaySearch("skip to my lou"),
            "play hey jude by the beatles" to PlaySearch("hey jude the beatles"),
            "alexa play queen" to PlaySearch("queen"),
            "hey jarvis play queen" to PlaySearch("queen"),
            "play music by queen" to PlaySearch("queen", SearchKind.ARTIST),
            "play something by queen" to PlaySearch("queen", SearchKind.ARTIST),
            "play songs from adele" to PlaySearch("adele", SearchKind.ARTIST),
            "play the album abbey road" to PlaySearch("abbey road", SearchKind.ALBUM),
            "play the new album by adele" to PlaySearch("adele", SearchKind.ALBUM),
            "play the playlist chill" to PlaySearch("chill", SearchKind.PLAYLIST),
            "play my workout playlist" to PlaySearch("workout", SearchKind.PLAYLIST),
            "play the song bohemian rhapsody" to PlaySearch("bohemian rhapsody", SearchKind.SONG),
            "play the song yesterday by the beatles" to PlaySearch("yesterday the beatles", SearchKind.SONG),
            "put on some music" to Play,
            "put on queen" to PlaySearch("queen"),
            "put queen on" to PlaySearch("queen"),
            "listen to queen" to PlaySearch("queen"),
            "i want to hear queen" to PlaySearch("queen"),
            "play me some queen" to PlaySearch("queen"),
            "play something" to Play,
            "play music" to Play,
            "play the previous song" to Previous,
            "play that song again" to Previous,
            "play the radio" to RadioResume,
            "play radio" to RadioResume,
            "play the next station" to RadioNext,
            "play radio kexp" to Radio("kexp"),
        ),
        EnglishParser::parse,
    )

    @Test
    fun controls() = assertTable(
        listOf(
            "Stop!" to Pause,
            "be quiet" to Pause,
            "pause the music" to Pause,
            "shut up" to Pause,
            "stop playing" to Pause,
            "unpause" to Play,
            "keep playing" to Play,
            "start the music" to Play,
            "spotify" to Play,
            "skip this one" to Next,
            "next track" to Next,
            "last song" to Previous,
            "start over" to Previous,
            "back" to Previous,
            "repeat this song" to Previous,
            "continue the music" to Play,
            "turn off" to Pause,
            "stop everything" to Pause,
            "play something relaxing" to PlaySearch("relaxing"),
        ),
        EnglishParser::parse,
    )

    @Test
    fun radio() = assertTable(
        listOf(
            "play radio bbc one" to Radio("bbc one"),
            "radio swr three" to Radio("swr three"),
            "turn on radio antenne bayern" to Radio("antenne bayern"),
            "turn on the radio station kexp" to Radio("kexp"),
            "radio off" to RadioStop,
            "turn off the radio" to RadioStop,
            "stop the radio" to RadioStop,
            "radio on" to RadioResume,
            "turn on the radio" to RadioResume,
            "turn the radio on" to RadioResume,
            "switch on the radio" to RadioResume,
            "radio" to RadioResume,
            "turn the radio off" to RadioStop,
            "switch the radio off" to RadioStop,
            "radio stop" to RadioStop,
            "next station" to RadioNext,
            "change the station" to RadioNext,
            "another station" to RadioNext,
            "skip this station" to RadioNext,
            "radio louder" to Volume(2),
            "turn the radio down" to Volume(-2),
            "radio one" to Radio("radio one"),
            "tune in to kexp" to Radio("kexp"),
            "station bbc radio four" to Radio("bbc radio four"),
            "radio off and music on" to RadioStop,
        ),
        EnglishParser::parse,
    )

    @Test
    fun volume() = assertTable(
        listOf(
            "volume 5" to VolumeSet(5),
            "volume five" to VolumeSet(5),
            "set the volume to 3" to VolumeSet(3),
            "set volume to seven" to VolumeSet(7),
            "turn the volume to 4" to VolumeSet(4),
            "volume to max" to VolumeSet(10),
            "max volume" to VolumeSet(10),
            "volume zero" to VolumeSet(0),
            "volume 50 percent" to VolumeSet(5),
            "volume eighty" to VolumeSet(8),
            "a lot louder" to Volume(4),
            "turn the volume up" to Volume(2),
            "lower the volume" to Volume(-2),
            "mute" to Mute,
            "sound off" to Mute,
            "unmute" to Unmute,
            "un mute" to Unmute,
            "sound on" to Unmute,
            "turn the sound back on" to Unmute,
        ),
        EnglishParser::parse,
    )

    @Test
    fun timer() = assertTable(
        listOf(
            "set a timer for 5 minutes" to Timer(300),
            "set a timer for five minutes" to Timer(300),
            "timer 10 minutes" to Timer(600),
            "timer ten minutes" to Timer(600),
            "timer for one and a half hours" to Timer(5400),
            "set a timer for an hour and a half" to Timer(5400),
            "set a timer for half an hour" to Timer(1800),
            "half an hour" to Timer(1800),
            "timer twenty five minutes" to Timer(1500),
            "ten minutes" to Timer(600),
            "timer for 90 seconds" to Timer(90),
            "wake me up in twenty minutes" to Timer(1200),
            "cancel the timer" to TimerCancel,
            "stop the timer" to TimerCancel,
            "timer off" to TimerCancel,
            "set a timer for one hundred seconds" to Timer(100),
            "set a timer for a hundred and twenty seconds" to Timer(120),
            "timer for half a minute" to Timer(30),
            "timer a quarter of an hour" to Timer(900),
            "set a timer for three quarters of an hour" to Timer(2700),
            "set a ten minute timer" to Timer(600),
            "remind me in ten minutes" to Timer(600),
            "in five minutes" to Timer(300),
            "turn off the timer" to TimerCancel,
            "delete the timer" to TimerCancel,
            "timer cancel" to TimerCancel,
            "how much time is left" to TimerQuery,
            "how much time is left on the timer" to TimerQuery,
            "how long is left" to TimerQuery,
            "how much longer" to TimerQuery,
            "time left" to TimerQuery,
            "how long until the timer goes off" to TimerQuery,
            "how long is left on the timer" to TimerQuery,
            "set the timer to ten" to Timer(600),
            "timer ten" to Timer(600),
        ),
        EnglishParser::parse,
    )

    @Test
    fun alarm() = assertTable(
        listOf(
            "wake me up at 7" to Alarm(7, 0),
            "wake me up at seven" to Alarm(7, 0),
            "set an alarm for 6:30" to Alarm(6, 30),
            "alarm at seven thirty" to Alarm(7, 30),
            "set an alarm for half past seven" to Alarm(7, 30),
            "wake me at quarter to eight" to Alarm(7, 45),
            "alarm at 6 am" to Alarm(6, 0),
            "alarm at 6 pm" to Alarm(18, 0),
            "set an alarm for six thirty p m" to Alarm(18, 30),
            "wake me up at 6 a.m." to Alarm(6, 0),
            "set an alarm for 7pm" to Alarm(19, 0),
            "wake me up at seven in the morning" to Alarm(7, 0),
            "cancel the alarm" to AlarmCancel,
            "turn off the alarm" to AlarmCancel,
            "alarm off" to AlarmCancel,
            "stop the alarm" to AlarmCancel,
            "delete my alarm" to AlarmCancel,
            "don't wake me up tomorrow" to AlarmCancel,
            "set an alarm for 7:30 pm" to Alarm(19, 30),
            "set an alarm for seven in the evening" to Alarm(19, 0),
            "wake me up at eleven at night" to Alarm(23, 0),
            "set an alarm for noon" to Alarm(12, 0),
            "set an alarm for midnight" to Alarm(0, 0),
            "wake me up at twenty past six" to Alarm(6, 20),
            "set an alarm for half seven" to Alarm(7, 30),
            "wake me up every day at seven" to Alarm(7, 0, Repeat.DAILY),
            "set a daily alarm for six thirty" to Alarm(6, 30, Repeat.DAILY),
            "wake me up every weekday at six" to Alarm(6, 0, Repeat.WEEKDAYS),
            "set an alarm for seven on weekdays" to Alarm(7, 0, Repeat.WEEKDAYS),
            "set an alarm monday to friday at seven" to Alarm(7, 0, Repeat.WEEKDAYS),
            "wake me up at nine on weekends" to Alarm(9, 0, Repeat.WEEKENDS),
            "wake me up every monday at eight" to Alarm(8, 0, Repeat.of(1)),
            "set an alarm for eight on mondays and fridays" to Alarm(8, 0, Repeat.of(1) or Repeat.of(5)),
            "when is my alarm" to AlarmQuery,
            "what time is my alarm" to AlarmQuery,
            "is my alarm set" to AlarmQuery,
            "when will you wake me up" to AlarmQuery,
            "snooze" to Snooze(0),
            "snooze for ten minutes" to Snooze(10),
            "snooze five minutes" to Snooze(5),
            "five more minutes" to Snooze(5),
            "a few more minutes" to Snooze(0),
            "let me sleep" to Snooze(0),
            "wake me up at seven every day except weekends" to Alarm(7, 0, Repeat.WEEKDAYS),
        ),
        EnglishParser::parse,
    )

    @Test
    fun info() = assertTable(
        listOf(
            "what time is it" to TimeQuery,
            "What's the time?" to TimeQuery,
            "what is the time" to TimeQuery,
            "tell me the time" to TimeQuery,
            "do you know what time it is" to TimeQuery,
            "time" to TimeQuery,
            "what's the date" to DateQuery(0),
            "what is the date today" to DateQuery(0),
            "what's today's date" to DateQuery(0),
            "what day is it" to DateQuery(0),
            "what day is today" to DateQuery(0),
            "what day is it tomorrow" to DateQuery(1),
            "what's the date tomorrow" to DateQuery(1),
            "what day is the day after tomorrow" to DateQuery(2),
            "what's the weather like" to WeatherQuery(0),
            "what's the weather" to WeatherQuery(0),
            "whats the weather" to WeatherQuery(0),
            "how's the weather" to WeatherQuery(0),
            "weather" to WeatherQuery(0),
            "what's the weather tomorrow" to WeatherQuery(1),
            "will it rain tomorrow" to WeatherQuery(1),
            "is it raining" to WeatherQuery(0),
            "do i need an umbrella" to WeatherQuery(0),
            "how warm will it be today" to WeatherQuery(0),
            "how cold is it outside" to WeatherQuery(0),
            "what's the temperature" to WeatherQuery(0),
            "what's the forecast for tomorrow" to WeatherQuery(1),
        ),
        EnglishParser::parse,
    )

    @Test
    fun sleepTimer() = assertTable(
        listOf(
            "sleep timer 30 minutes" to SleepTimer(1800),
            "sleep timer thirty minutes" to SleepTimer(1800),
            "set a sleep timer for an hour" to SleepTimer(3600),
            "stop the music in 20 minutes" to SleepTimer(1200),
            "turn off the music in an hour" to SleepTimer(3600),
            "turn off the radio in half an hour" to SleepTimer(1800),
            "stop playing in ten minutes" to SleepTimer(600),
            "cancel the sleep timer" to SleepTimerCancel,
            "sleep timer off" to SleepTimerCancel,
            "turn off the sleep timer" to SleepTimerCancel,
            "sleep timer twenty" to SleepTimer(1200),
        ),
        EnglishParser::parse,
    )

    @Test
    fun meta() = assertTable(
        listOf(
            "what's playing" to WhatsPlaying,
            "what is playing" to WhatsPlaying,
            "what song is this" to WhatsPlaying,
            "what's this song" to WhatsPlaying,
            "who sings this" to WhatsPlaying,
            "who is singing" to WhatsPlaying,
            "what am i listening to" to WhatsPlaying,
            "what station is this" to WhatsPlaying,
            "what's on the radio" to WhatsPlaying,
            "what can you do" to Help,
            "help" to Help,
            "what can i say" to Help,
            "nevermind" to Nevermind,
            "never mind" to Nevermind,
            "cancel" to Nevermind,
            "forget it" to Nevermind,
            "nothing" to Nevermind,
            "no thanks" to Nevermind,
            "thank you" to Nevermind,
        ),
        EnglishParser::parse,
    )

    @Test
    fun noCommand() = assertTable(
        listOf<Pair<String, Action?>>(
            "" to null,
            "please" to null,
            "hey claude" to null,
            "ok chat g p t" to null,
            "timer" to null,
            "alarm" to null,
            "tell me a joke" to null,
            "i didn't understand that" to null,
            "where are my keys" to null,
            "how are you" to null,
            "turn on the lights" to null,
            "that movie was great" to null,
            "can you hear me" to null,
            "sleep timer" to null,
            "volume" to null,
            "seven o'clock" to null,
            "a second" to null,
            "turn off the lights in ten minutes" to null,
            "good night" to null,
        ),
        EnglishParser::parse,
    )

    @Test
    fun normalize() {
        assertEquals("set an alarm for 6:30 am", EnglishParser.normalize("Hey Claude, set an alarm for 6.30 a.m.!"))
        assertEquals("timer twenty-five minutes", EnglishParser.normalize("OK ChatGPT timer twenty five minutes please"))
        assertEquals("play hey jude", EnglishParser.normalize("alexa play hey jude please"))
        assertEquals("set a timer for 120 seconds", EnglishParser.normalize("set a timer for a hundred and twenty seconds"))
    }

    @Test
    fun parserForLanguage() {
        assertEquals(GermanParser, CommandParser.forLang("de"))
        assertEquals(EnglishParser, CommandParser.forLang("en"))
        assertEquals(listOf("de", "en"), CommandParser.LANGS)
    }
}
