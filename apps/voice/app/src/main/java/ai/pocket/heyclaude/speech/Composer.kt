package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat
import java.util.Locale

/** One piece of a spoken answer: a prompt clip ([key] in assets/prompts/<lang>/) or silence. */
sealed class Part {
    data class Clip(val key: String) : Part() {
        override fun toString() = key
    }

    data class Pause(val ms: Int) : Part() {
        override fun toString() = "~$ms"
    }
}

/**
 * Turns an [Utterance] into prompt keys of one language. Variable parts are separate clips that
 * end the sentence ("Es ist" + "neunzehn Uhr" + "dreißig."), so a few hundred clips cover every
 * value. A whole-sentence clip ("w.*") is used instead when the prompt set has it.
 * Key grammar and texts: tools/voice-prompts/README.md and phrases.py (same keys).
 */
abstract class Composer(val lang: String) {

    /** Keys for [u]; [has] tells which optional whole-sentence keys exist. */
    fun compose(u: Utterance, has: (String) -> Boolean = { false }): List<Part> {
        wholeKey(u)?.let { if (has(it)) return listOf(Part.Clip(it)) }
        return segments(u)
    }

    /** The time at the end of a sentence ("neunzehn Uhr" + "dreißig."). */
    protected abstract fun timeTail(hour: Int, minute: Int): List<Part>

    /** Day and month after the weekday lead-in. */
    protected abstract fun dateTail(month: Int, day: Int): List<Part>

    /** Optional whole-sentence key of [u], or null when there is none for its kind. */
    fun wholeKey(u: Utterance): String? = when (u) {
        is Utterance.TimeNow -> "w.time." + hhmm(u.hour, u.minute)
        is Utterance.TimerSet -> "w.timer_set." + Durations.round(u.seconds)
        is Utterance.TimerRemaining -> "w.timer_left." + Durations.round(u.seconds)
        is Utterance.SleepSet -> "w.sleep_set." + Durations.round(u.seconds)
        is Utterance.Snoozed -> "w.snoozed." + snoozeMinutes(u.minutes)
        is Utterance.AlarmSet -> "w.alarm_set." + whenKey(u.repeat, u.dayOffset) + "." + hhmm(u.hour, u.minute)
        is Utterance.AlarmNext -> "w.alarm_next." + whenKey(u.repeat, u.dayOffset) + "." + hhmm(u.hour, u.minute)
        is Utterance.VolumeIs -> "w.volume." + u.level.coerceIn(0, 10)
        else -> null
    }

    private fun segments(u: Utterance): List<Part> = when (u) {
        is Utterance.TimeNow -> clip("p.time") + timeTail(u.hour, u.minute)
        is Utterance.DateIs -> clip("p.date.${dateOffset(u.dayOffset)}.${weekday(u.isoWeekday)}") + dateTail(u.month, u.day)
        is Utterance.TimerSet -> clip("p.timer_set") + duration(u.seconds)
        is Utterance.TimerRemaining -> clip("p.timer_left") + duration(u.seconds)
        Utterance.TimerCancelled -> clip("s.timer_cancelled")
        Utterance.NoTimer -> clip("s.no_timer")
        is Utterance.AlarmSet -> alarm("alarm_set", u.hour, u.minute, u.repeat, u.dayOffset)
        is Utterance.AlarmNext -> alarm("alarm_next", u.hour, u.minute, u.repeat, u.dayOffset)
        Utterance.AlarmCancelled -> clip("s.alarm_cancelled")
        Utterance.NoAlarm -> clip("s.no_alarm")
        is Utterance.Snoozed -> clip("p.snoozed") + duration(snoozeMinutes(u.minutes) * 60L, dative = true)
        is Utterance.SleepSet -> clip("p.sleep_set") + duration(u.seconds, dative = true)
        Utterance.SleepCancelled -> clip("s.sleep_cancelled")
        is Utterance.Weather -> weather(u)
        is Utterance.VolumeIs -> clip("p.volume") + clip("e.num.${u.level.coerceIn(0, 10)}")
        Utterance.Okay -> clip("s.ok")
        Utterance.Help -> clip("s.help")
        Utterance.NotUnderstood -> clip("s.not_understood")
        is Utterance.Error -> clip("s.err." + u.kind.name.lowercase())
    }

    /** Key suffix of "one" after a preposition that needs another case (German "in einer Minute"). */
    protected open val dativeOne: String = ""

    /** A rounded duration at the end of a sentence, see [Durations]. [dative]: after "in". */
    protected fun duration(seconds: Long, dative: Boolean = false): List<Part> {
        val r = Durations.round(seconds)
        val (h, m, s) = Durations.split(r)
        fun k(base: String, n: Int) = Part.Clip("$base.$n" + if (dative && n == 1) dativeOne else "")
        return when {
            r < 60 -> listOf(k("e.dur_s", s))
            r < 600 -> if (s == 0) listOf(k("e.dur_m", m)) else listOf(k("v.dur_m", m), k("e.and_s", s))
            r < 3600 -> listOf(k("e.dur_m", m))
            m == 0 -> listOf(k("e.dur_h", h))
            else -> listOf(k("v.dur_h", h), k("e.and_m", m))
        }
    }

    private fun alarm(kind: String, hour: Int, minute: Int, repeat: Int, dayOffset: Int): List<Part> {
        val w = alarmWhen(repeat, dayOffset)
        if (w != null) return clip("p.$kind.$w") + timeTail(hour, minute)
        val days = (1..7).filter { repeat and Repeat.of(it) != 0 }
        val parts = clip("p.$kind.days").toMutableList()
        days.forEachIndexed { i, d ->
            val last = i == days.size - 1
            if (last) {
                parts += Part.Clip("v.days_and.${weekday(d)}")
            } else {
                parts += Part.Clip("v.days.${weekday(d)}")
                if (i < days.size - 2) parts += Part.Pause(LIST_MS)
            }
        }
        return parts + clip("v.at") + timeTail(hour, minute)
    }

    private fun weather(u: Utterance.Weather): List<Part> {
        val parts = mutableListOf<Part>()
        if (u.dayOffset == 0 && u.tempNow != null) {
            parts += Part.Clip("p.wx_now")
            parts += Part.Clip(temp(u.tempNow))
            parts += Part.Pause(SENTENCE_MS)
        }
        parts += Part.Clip("p.wx.${weatherOffset(u.dayOffset)}.${u.condition.name.lowercase()}")
        parts += Part.Clip(temp(u.tempMax))
        if (u.rainLikely && u.condition !in WET) {
            parts += Part.Pause(SENTENCE_MS)
            parts += Part.Clip("s.rain_likely")
        }
        return parts
    }

    protected fun clip(key: String): List<Part> = listOf(Part.Clip(key))

    companion object {
        /** Between the items of a list of days. */
        const val LIST_MS = 80
        /** Between two sentences. */
        const val SENTENCE_MS = 300

        const val MIN_TEMP = -30
        const val MAX_TEMP = 45

        val WEEKDAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

        /** Conditions that already say it rains or snows (no extra "rain is likely"). */
        val WET = setOf(
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN,
            WeatherCondition.FREEZING_RAIN, WeatherCondition.RAIN_SHOWERS, WeatherCondition.SNOW,
            WeatherCondition.SNOW_SHOWERS, WeatherCondition.THUNDERSTORM,
        )

        fun forLang(lang: String): Composer = if (lang == "en") EnglishComposer else GermanComposer

        /** ISO weekday 1..7 -> mon..sun. */
        fun weekday(iso: Int): String = WEEKDAYS[(iso.coerceIn(1, 7)) - 1]

        fun dateOffset(off: Int): String = when (off) {
            -1 -> "yesterday"
            0 -> "today"
            1 -> "tomorrow"
            2 -> "day_after"
            else -> "other"
        }

        fun weatherOffset(off: Int): String = when (off) {
            0 -> "today"
            1 -> "tomorrow"
            2 -> "day_after"
            else -> "other"
        }

        /** Lead-in name of an alarm's days, or null for a list of days ("days"). */
        fun alarmWhen(repeat: Int, dayOffset: Int): String? {
            val r = repeat and Repeat.DAILY
            return when {
                r == Repeat.ONCE -> if (dayOffset <= 0) "today" else "tomorrow"
                r == Repeat.DAILY -> "daily"
                r == Repeat.WEEKDAYS -> "weekdays"
                r == Repeat.WEEKENDS -> "weekends"
                Integer.bitCount(r) == 1 -> weekday(Integer.numberOfTrailingZeros(r) + 1)
                else -> null
            }
        }

        /** Like [alarmWhen], with "r<hex mask>" for a list of days. */
        fun whenKey(repeat: Int, dayOffset: Int): String =
            alarmWhen(repeat, dayOffset) ?: ("r" + Integer.toHexString(repeat and Repeat.DAILY))

        /** e.temp.<n>, "m" for minus, clamped to [MIN_TEMP]..[MAX_TEMP]. */
        fun temp(c: Int): String {
            val t = c.coerceIn(MIN_TEMP, MAX_TEMP)
            return "e.temp." + if (t < 0) "m${-t}" else "$t"
        }

        /** 0 = the default snooze time; at most a day. */
        fun snoozeMinutes(m: Int): Int = if (m <= 0) DEFAULT_SNOOZE_MIN else m.coerceAtMost(1440)

        private const val DEFAULT_SNOOZE_MIN = 9

        fun hhmm(hour: Int, minute: Int): String =
            String.format(Locale.ROOT, "%02d%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }
}

/**
 * German: "Es ist" + "neunzehn Uhr" + "dreißig." (minutes share the bare numbers "e.num.*" with
 * the volume), "Heute ist Sonntag," + "der neunundzwanzigste" + "November."
 */
object GermanComposer : Composer("de") {
    override val dativeOne = "_dat"

    override fun timeTail(hour: Int, minute: Int): List<Part> {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        return if (m == 0) clip("e.hour.$h") else clip("v.hour.$h") + clip("e.num.$m")
    }

    override fun dateTail(month: Int, day: Int): List<Part> =
        clip("v.ord.${day.coerceIn(1, 31)}") + clip("e.month.${month.coerceIn(1, 12)}")
}

/** English: "It's" + "seven" + "thirty p.m.", "Today is Sunday," + "November" + "twenty-ninth." */
object EnglishComposer : Composer("en") {
    override fun timeTail(hour: Int, minute: Int): List<Part> {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        if (m == 0) return clip("e.hour.$h")
        val h12 = if (h % 12 == 0) 12 else h % 12
        return clip("v.h12.$h12") + clip((if (h < 12) "e.min_am." else "e.min_pm.") + m)
    }

    override fun dateTail(month: Int, day: Int): List<Part> =
        clip("v.month.${month.coerceIn(1, 12)}") + clip("e.ord.${day.coerceIn(1, 31)}")
}
