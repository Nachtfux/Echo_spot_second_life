package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.command.Repeat
import java.io.File

/** The committed prompt indexes and every utterance the composers must cover. */
object PromptAssets {
    val LANGS = listOf("de", "en")

    fun indexFile(lang: String): File {
        val rel = "src/main/assets/prompts/$lang/index.tsv"
        return listOf(File(rel), File("app/$rel"), File("apps/voice/app/$rel")).firstOrNull { it.isFile }
            ?: throw AssertionError("missing $rel (render it with tools/voice-prompts/render.py)")
    }

    private val cache = HashMap<String, PromptIndex>()

    fun index(lang: String): PromptIndex = cache.getOrPut(lang) { PromptIndex.parse(indexFile(lang).readText()) }

    /** Text of [parts] as the index spells it, clips joined by spaces. */
    fun text(lang: String, parts: List<Part>): String = parts.filterIsInstance<Part.Clip>()
        .joinToString(" ") { index(lang)[it.key]?.text ?: "<${it.key}>" }

    /** [u] in [lang] with the committed prompt set, as text. */
    fun say(lang: String, u: Utterance): String = text(lang, Composer.forLang(lang).compose(u, index(lang)::has))

    /** All utterances over their full value ranges (alarms: every time with every repeat mask). */
    fun all(): Sequence<Utterance> = sequence {
        for (h in 0..23) for (m in 0..59) yield(Utterance.TimeNow(h, m))
        val days = intArrayOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        for (off in listOf(-1, 0, 1, 2, 5)) for (mo in 1..12) for (d in 1..days[mo - 1]) for (wd in 1..7) {
            yield(Utterance.DateIs(off, mo, d, wd))
        }
        for (s in 1L..Durations.MAX_S) {
            yield(Utterance.TimerSet(s))
            yield(Utterance.TimerRemaining(s))
            yield(Utterance.SleepSet(s))
        }
        for (h in 0..23) for (m in 0..59) {
            for (off in 0..1) {
                yield(Utterance.AlarmSet(h, m, Repeat.ONCE, off))
                yield(Utterance.AlarmNext(h, m, Repeat.ONCE, off))
            }
            for (r in 1..Repeat.DAILY) {
                yield(Utterance.AlarmSet(h, m, r, 0))
                yield(Utterance.AlarmNext(h, m, r, 0))
            }
        }
        for (min in 0..1440) yield(Utterance.Snoozed(min))
        for (off in 0..3) for (c in WeatherCondition.entries) for (rain in listOf(false, true)) {
            for (t in Composer.MIN_TEMP..Composer.MAX_TEMP) {
                yield(Utterance.Weather(off, t, t, t - 5, c, rain))
                yield(Utterance.Weather(off, null, t, t - 5, c, rain))
            }
        }
        for (v in 0..10) yield(Utterance.VolumeIs(v))
        for (k in ErrorKind.entries) yield(Utterance.Error(k))
        yieldAll(
            listOf(
                Utterance.TimerCancelled, Utterance.NoTimer, Utterance.AlarmCancelled, Utterance.NoAlarm,
                Utterance.SleepCancelled, Utterance.Okay, Utterance.Help, Utterance.NotUnderstood,
            ),
        )
    }
}
