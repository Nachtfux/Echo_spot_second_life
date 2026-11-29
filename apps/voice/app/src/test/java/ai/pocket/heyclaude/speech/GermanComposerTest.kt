package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat
import org.junit.Assert.assertEquals
import org.junit.Test

/** German answers: keys (segments only) and the spoken text with the committed prompt set. */
class GermanComposerTest {
    private fun keys(u: Utterance) = GermanComposer.compose(u).joinToString(" ")
    private fun say(u: Utterance) = PromptAssets.say("de", u)

    @Test
    fun keyTable() {
        val table = listOf(
            Utterance.TimeNow(19, 30) to "p.time v.hour.19 e.num.30",
            Utterance.TimeNow(0, 0) to "p.time e.hour.0",
            Utterance.TimeNow(23, 59) to "p.time v.hour.23 e.num.59",
            Utterance.TimerSet(600) to "p.timer_set e.dur_m.10",
            Utterance.TimerSet(5) to "p.timer_set e.dur_s.5",
            Utterance.TimerSet(42) to "p.timer_set e.dur_s.40",
            Utterance.TimerRemaining(259) to "p.timer_left v.dur_m.4 e.and_s.20",
            Utterance.TimerRemaining(240) to "p.timer_left e.dur_m.4",
            Utterance.TimerRemaining(5400) to "p.timer_left v.dur_h.1 e.and_m.30",
            Utterance.TimerSet(86_400) to "p.timer_set e.dur_h.24",
            Utterance.SleepSet(3600) to "p.sleep_set e.dur_h.1_dat",
            Utterance.SleepSet(3660) to "p.sleep_set v.dur_h.1_dat e.and_m.1_dat",
            Utterance.SleepSet(80) to "p.sleep_set v.dur_m.1_dat e.and_s.20",
            Utterance.Snoozed(0) to "p.snoozed e.dur_m.9",
            Utterance.Snoozed(1) to "p.snoozed e.dur_m.1_dat",
            Utterance.AlarmSet(6, 30, Repeat.ONCE, 1) to "p.alarm_set.tomorrow v.hour.6 e.num.30",
            Utterance.AlarmSet(7, 0, Repeat.WEEKDAYS, 0) to "p.alarm_set.weekdays e.hour.7",
            Utterance.AlarmSet(7, 0, Repeat.of(3), 0) to "p.alarm_set.wed e.hour.7",
            Utterance.AlarmNext(8, 15, Repeat.WEEKENDS, 0) to "p.alarm_next.weekends v.hour.8 e.num.15",
            Utterance.AlarmNext(8, 15, Repeat.DAILY, 0) to "p.alarm_next.daily v.hour.8 e.num.15",
            Utterance.AlarmSet(6, 0, Repeat.of(1) or Repeat.of(3) or Repeat.of(5), 0) to
                "p.alarm_set.days v.days.mon ~80 v.days.wed v.days_and.fri v.at e.hour.6",
            Utterance.AlarmSet(6, 0, Repeat.of(2) or Repeat.of(4), 0) to "p.alarm_set.days v.days.tue v.days_and.thu v.at e.hour.6",
            Utterance.DateIs(0, 11, 29, 7) to "p.date.today.sun v.ord.29 e.month.11",
            Utterance.DateIs(1, 1, 1, 1) to "p.date.tomorrow.mon v.ord.1 e.month.1",
            Utterance.DateIs(9, 2, 29, 4) to "p.date.other.thu v.ord.29 e.month.2",
            Utterance.Weather(1, null, 9, 3, WeatherCondition.UNKNOWN, true) to "p.wx.tomorrow.unknown e.temp.9 ~300 s.rain_likely",
            Utterance.Weather(0, -3, 2, -5, WeatherCondition.SNOW, true) to "p.wx_now e.temp.m3 ~300 p.wx.today.snow e.temp.2",
            Utterance.Weather(1, 5, 60, 3, WeatherCondition.CLEAR, false) to "p.wx.tomorrow.clear e.temp.45",
            Utterance.VolumeIs(5) to "p.volume e.num.5",
            Utterance.Error(ErrorKind.SPOTIFY_FAILED) to "s.err.spotify_failed",
            Utterance.NotUnderstood to "s.not_understood",
            Utterance.Okay to "s.ok",
        )
        for ((u, k) in table) assertEquals("$u", k, keys(u))
    }

    @Test
    fun wholeSentenceFirst() {
        assertEquals(listOf(Part.Clip("w.timer_set.600")), GermanComposer.compose(Utterance.TimerSet(598)) { it == "w.timer_set.600" })
        assertEquals("w.snoozed.9", GermanComposer.wholeKey(Utterance.Snoozed(0)))
        assertEquals("w.alarm_set.r15.0630", GermanComposer.wholeKey(Utterance.AlarmSet(6, 30, 0x15, 0)))
        assertEquals("w.time.0705", GermanComposer.wholeKey(Utterance.TimeNow(7, 5)))
    }

    /** The product's example answers, spoken with the committed clips. */
    @Test
    fun spokenText() {
        val table = listOf(
            Utterance.TimerSet(600) to "Okay, Timer für zehn Minuten.",
            Utterance.TimerRemaining(262) to "Noch vier Minuten und zwanzig Sekunden.",
            Utterance.AlarmSet(6, 30, Repeat.ONCE, 1) to "Ich wecke dich morgen um sechs Uhr dreißig.",
            Utterance.TimeNow(19, 30) to "Es ist neunzehn Uhr dreißig.",
            Utterance.TimeNow(1, 1) to "Es ist ein Uhr eins.",
            Utterance.DateIs(0, 11, 29, 7) to "Heute ist Sonntag, der neunundzwanzigste November.",
            Utterance.Weather(1, null, 9, 3, WeatherCondition.UNKNOWN, true) to "Morgen bis zu neun Grad. Regen ist wahrscheinlich.",
            Utterance.Weather(0, 7, 9, 3, WeatherCondition.CLOUDY, false) to "Gerade sind es sieben Grad. Heute bewölkt, bis zu neun Grad.",
            Utterance.Weather(1, null, -1, -6, WeatherCondition.RAIN, true) to "Morgen Regen, bis zu minus ein Grad.",
            Utterance.Error(ErrorKind.SPOTIFY_FAILED) to "Das konnte ich auf Spotify nicht abspielen.",
            Utterance.NotUnderstood to "Das habe ich leider nicht verstanden.",
            Utterance.SleepSet(3660) to "Okay, ich stoppe die Musik in einer Stunde und einer Minute.",
            Utterance.Snoozed(9) to "Okay, ich wecke dich wieder in neun Minuten.",
            Utterance.AlarmNext(7, 0, Repeat.WEEKDAYS, 0) to "Dein Wecker klingelt montags bis freitags um sieben Uhr.",
            Utterance.AlarmSet(6, 45, Repeat.of(1) or Repeat.of(3) or Repeat.of(5), 0) to
                "Ich wecke dich montags mittwochs und freitags um sechs Uhr fünfundvierzig.",
            Utterance.VolumeIs(5) to "Die Lautstärke ist auf fünf.",
        )
        for ((u, text) in table) assertEquals("$u", text, say(u))
    }
}
