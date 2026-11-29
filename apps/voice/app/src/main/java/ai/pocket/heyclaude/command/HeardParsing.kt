package ai.pocket.heyclaude.command

/** A parsed command and the text it was parsed from (the best hypothesis or an alternative). */
data class ParsedHeard(val action: Action, val text: String)

/**
 * Parses what Vosk heard: the best text first, then the other hypotheses in
 * [Heard.alternatives] ("spiel zurück zum glück" vs "spiel zurück zum blick"). Null when none
 * of them is a command.
 */
fun CommandParser.parseHeard(heard: Heard): ParsedHeard? {
    parse(heard.text)?.let { return ParsedHeard(it, heard.text) }
    for (alt in heard.alternatives) {
        if (alt == heard.text) continue
        parse(alt)?.let { return ParsedHeard(it, alt) }
    }
    return null
}
