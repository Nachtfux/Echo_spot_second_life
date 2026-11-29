package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat

/**
 * Text form of an [Utterance] for the SAY debug hook: `Name[:arg...]`, names case-insensitive.
 *   TimeNow:19:30 | DateIs:<dayOffset>:<month>:<day>:<isoWeekday> | TimerSet:<s> | TimerRemaining:<s>
 *   AlarmSet:<h>:<m>[:<repeat>[:<dayOffset>]] | AlarmNext:… (repeat: 0x1f, 31, once, daily, weekdays,
 *   weekends, mon … sun) | Snoozed:<min> | SleepSet:<s> | VolumeIs:<0..10> | Error:<ErrorKind>
 *   Weather:<dayOffset>:<now|null>:<max>:<min>:<WeatherCondition>[:<rainLikely>]
 *   TimerCancelled, NoTimer, AlarmCancelled, NoAlarm, SleepCancelled, Okay, Help, NotUnderstood
 */
object UtteranceSyntax {

    /** The utterance, or null when [text] does not parse. */
    fun parse(text: String): Utterance? = try {
        parseOrThrow(text.trim())
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun parseOrThrow(text: String): Utterance? {
        val a = text.split(':').map { it.trim() }
        fun i(n: Int) = a.getOrNull(n)?.toIntOrNull() ?: throw IllegalArgumentException("arg $n")
        fun l(n: Int) = a.getOrNull(n)?.toLongOrNull() ?: throw IllegalArgumentException("arg $n")
        return when (a[0].lowercase()) {
            "timenow" -> Utterance.TimeNow(i(1), i(2))
            "dateis" -> Utterance.DateIs(i(1), i(2), i(3), i(4))
            "timerset" -> Utterance.TimerSet(l(1))
            "timerremaining" -> Utterance.TimerRemaining(l(1))
            "timercancelled" -> Utterance.TimerCancelled
            "notimer" -> Utterance.NoTimer
            "alarmset" -> Utterance.AlarmSet(i(1), i(2), repeat(a.getOrNull(3)), a.getOrNull(4)?.toIntOrNull() ?: 0)
            "alarmnext" -> Utterance.AlarmNext(i(1), i(2), repeat(a.getOrNull(3)), a.getOrNull(4)?.toIntOrNull() ?: 0)
            "alarmcancelled" -> Utterance.AlarmCancelled
            "noalarm" -> Utterance.NoAlarm
            "snoozed" -> Utterance.Snoozed(a.getOrNull(1)?.toIntOrNull() ?: 0)
            "sleepset" -> Utterance.SleepSet(l(1))
            "sleepcancelled" -> Utterance.SleepCancelled
            "weather" -> Utterance.Weather(
                dayOffset = i(1),
                tempNow = a.getOrNull(2)?.toIntOrNull(),
                tempMax = i(3),
                tempMin = i(4),
                condition = WeatherCondition.valueOf(a.getOrNull(5)?.uppercase() ?: "UNKNOWN"),
                rainLikely = a.getOrNull(6)?.toBoolean() ?: false,
            )
            "volumeis" -> Utterance.VolumeIs(i(1))
            "okay" -> Utterance.Okay
            "help" -> Utterance.Help
            "notunderstood" -> Utterance.NotUnderstood
            "error" -> Utterance.Error(ErrorKind.valueOf(a.getOrNull(1)?.uppercase() ?: "GENERIC"))
            else -> null
        }
    }

    private fun repeat(s: String?): Int {
        val v = s?.lowercase() ?: return Repeat.ONCE
        val day = Composer.WEEKDAYS.indexOf(v)
        return when {
            day >= 0 -> Repeat.of(day + 1)
            v == "once" -> Repeat.ONCE
            v == "daily" -> Repeat.DAILY
            v == "weekdays" -> Repeat.WEEKDAYS
            v == "weekends" -> Repeat.WEEKENDS
            v.startsWith("0x") -> v.substring(2).toIntOrNull(16) ?: throw IllegalArgumentException(v)
            else -> v.toIntOrNull() ?: throw IllegalArgumentException(v)
        } and Repeat.DAILY
    }
}
