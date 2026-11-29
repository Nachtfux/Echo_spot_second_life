package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.command.Action
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandResult
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Utterance

/** Time, date and weather questions. Interim: answered with Error(NOT_SUPPORTED). */
object InfoActions {
    fun registerAll(ex: CommandExecutor) {
        for (type in listOf(Action.TimeQuery::class, Action.DateQuery::class, Action.WeatherQuery::class)) {
            ex.register(type) { _, _, _, done ->
                done(CommandResult(say = Utterance.Error(ErrorKind.NOT_SUPPORTED), ok = false))
            }
        }
    }
}
