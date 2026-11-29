package ai.pocket.heyclaude.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rounding of spoken durations, including the carries into the next range. */
class DurationsTest {

    @Test
    fun rounding() {
        val table = listOf(
            0L to 1L, 1L to 1L, 7L to 7L, 9L to 9L,                  // exact below 10 s
            10L to 10L, 12L to 10L, 13L to 15L, 57L to 55L, 58L to 60L, // 5 s steps
            60L to 60L, 64L to 60L, 65L to 70L, 260L to 260L, 594L to 590L, 595L to 600L, // 10 s steps
            600L to 600L, 629L to 600L, 630L to 660L, 3569L to 3540L, 3570L to 3600L,     // minutes
            3600L to 3600L, 5399L to 5400L, 86_399L to 86_400L, 200_000L to 86_400L,      // h + min, max 24 h
        )
        for ((s, r) in table) assertEquals("round($s)", r, Durations.round(s))
    }

    @Test
    fun ranges() {
        for (s in 1L..Durations.MAX_S) {
            val r = Durations.round(s)
            val (h, m, sec) = Durations.split(r)
            when {
                r < 10 -> assertEquals(s, r)
                r < 60 -> assertEquals(0L, r % 5)
                r < 600 -> assertEquals("$s", 0, sec % 10)
                r < 3600 -> assertEquals(0, sec)
                else -> assertEquals(0, sec)
            }
            assertTrue(h in 0..24 && m in 0..59)
        }
    }
}
