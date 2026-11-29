package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat
import org.junit.Assert.assertEquals
import org.junit.Test

/** English answers: 12-hour times, "November twenty-ninth", same rounding as German. */
class EnglishComposerTest {
    private fun keys(u: Utterance) = EnglishComposer.compose(u).joinToString(" ")
    private fun say(u: Utterance) = PromptAssets.say("en", u)

    @Test
    fun keyTable() {
        val table = listOf(
            Utterance.TimeNow(19, 30) to "p.time v.h12.7 e.min_pm.30",
            Utterance.TimeNow(0, 5) to "p.time v.h12.12 e.min_am.5",
            Utterance.TimeNow(12, 0) to "p.time e.hour.12",
            Utterance.TimeNow(11, 59) to "p.time v.h12.11 e.min_am.59",
            Utterance.TimerRemaining(259) to "p.timer_left v.dur_m.4 e.and_s.20",
            Utterance.SleepSet(3600) to "p.sleep_set e.dur_h.1",
            Utterance.Snoozed(1) to "p.snoozed e.dur_m.1",
            Utterance.AlarmSet(6, 30, Repeat.ONCE, 1) to "p.alarm_set.tomorrow v.h12.6 e.min_am.30",
            Utterance.DateIs(0, 11, 29, 7) to "p.date.today.sun v.month.11 e.ord.29",
            Utterance.Weather(1, null, 9, 3, WeatherCondition.PARTLY_CLOUDY, true) to
                "p.wx.tomorrow.partly_cloudy e.temp.9 ~300 s.rain_likely",
            Utterance.VolumeIs(11) to "p.volume e.num.10",
        )
        for ((u, k) in table) assertEquals("$u", k, keys(u))
    }

    @Test
    fun spokenText() {
        val table = listOf(
            Utterance.TimerSet(600) to "Okay, timer for ten minutes.",
            Utterance.TimerRemaining(262) to "Your timer goes off in four minutes and twenty seconds.",
            Utterance.AlarmSet(6, 30, Repeat.ONCE, 1) to "I'll wake you tomorrow at six thirty a.m.",
            Utterance.AlarmSet(0, 0, Repeat.DAILY, 0) to "I'll wake you every day at midnight.",
            Utterance.TimeNow(19, 30) to "It's seven thirty p.m.",
            Utterance.TimeNow(7, 5) to "It's seven oh five a.m.",
            Utterance.DateIs(0, 11, 29, 7) to "Today is Sunday, November twenty-ninth.",
            Utterance.Weather(1, null, 9, 3, WeatherCondition.UNKNOWN, true) to "Tomorrow's high is nine degrees. Rain is likely.",
            Utterance.Weather(0, 1, 4, -2, WeatherCondition.CLEAR, false) to
                "Right now it's one degree. Today, sunny with a high of four degrees.",
            Utterance.Error(ErrorKind.SPOTIFY_FAILED) to "I couldn't play that on Spotify.",
            Utterance.NotUnderstood to "Sorry, I didn't catch that.",
            Utterance.AlarmNext(6, 0, Repeat.of(1) or Repeat.of(4), 0) to "Your alarm goes off on Mondays and Thursdays at six a.m.",
        )
        for ((u, text) in table) assertEquals("$u", text, say(u))
    }
}
