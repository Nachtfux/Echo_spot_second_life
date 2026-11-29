package ai.pocket.heyclaude

import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.Repeat
import ai.pocket.heyclaude.command.SearchKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** The EVT line format the test scripts parse, and the compact Action names in it. */
class EvtTest {

    @Test
    fun compactJson() {
        assertEquals(
            """{"t":"decision","outcome":"RUN_COMMAND","action":"Timer(300s)"}""",
            Evt.json("decision", "outcome" to "RUN_COMMAND", "action" to Action.Timer(300)),
        )
        assertEquals(
            """{"t":"result","ok":true,"ms":12,"say":null}""",
            Evt.json("result", "ok" to true, "ms" to 12L, "say" to null),
        )
        assertEquals(
            "{\"t\":\"heard\",\"text\":\"sag \\\"hallo\\\"\\n\\u0001\"}",
            Evt.json("heard", "text" to "sag \"hallo\"\n\u0001"),
        )
    }

    @Test
    fun actionNames() {
        assertEquals("Alarm(07:30)", Action.Alarm(7, 30).toString())
        assertEquals("Alarm(07:30 r=0x1f)", Action.Alarm(7, 30, Repeat.WEEKDAYS).toString())
        assertEquals("PlaySearch(queen)", Action.PlaySearch("queen").toString())
        assertEquals("PlaySearch(album:thriller)", Action.PlaySearch("thriller", SearchKind.ALBUM).toString())
        assertEquals("Pause", Action.Pause.toString())
        assertEquals("Snooze(0m)", Action.Snooze().toString())
        assertEquals(0x40, Repeat.of(7))
        assertEquals(Repeat.WEEKENDS, Repeat.of(6) or Repeat.of(7))
    }
}
