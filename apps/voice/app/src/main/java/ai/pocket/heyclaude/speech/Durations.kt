package ai.pocket.heyclaude.speech

/**
 * How durations are spoken: rounded so an answer stays short.
 * - under 10 s: exact seconds
 * - under 1 min: seconds rounded to 5 s
 * - 1 to 10 min: minutes and seconds rounded to 10 s
 * - 10 to 59 min: minutes
 * - 1 h and more: hours and minutes (at most 24 h)
 * Rounding can carry into the next range (58 s -> one minute, 9:56 -> ten minutes).
 */
object Durations {
    const val MAX_S = 86_400L

    /** [seconds] rounded as spoken, 1 s .. [MAX_S]. */
    fun round(seconds: Long): Long {
        val s = seconds.coerceIn(1L, MAX_S)
        return when {
            s < 10 -> s
            s < 60 -> roundTo(s, 5)
            s < 600 -> roundTo(s, 10)
            else -> minOf(roundTo(s, 60), MAX_S)
        }
    }

    /** Hours, minutes and seconds of an already [round]ed value. */
    fun split(rounded: Long): Triple<Int, Int, Int> =
        Triple((rounded / 3600).toInt(), ((rounded % 3600) / 60).toInt(), (rounded % 60).toInt())

    private fun roundTo(s: Long, q: Long): Long = (s + q / 2) / q * q
}
