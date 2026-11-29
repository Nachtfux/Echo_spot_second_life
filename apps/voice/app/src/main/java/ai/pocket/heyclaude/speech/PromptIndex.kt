package ai.pocket.heyclaude.speech

/**
 * assets/prompts/<lang>/index.tsv: one line per clip, `key<TAB>ms<TAB>sha256[<TAB>text]`;
 * lines starting with '#' are comments. Written by tools/voice-prompts/render.py.
 */
class PromptIndex private constructor(private val entries: Map<String, Entry>) {
    data class Entry(val key: String, val ms: Int, val sha256: String, val text: String?)

    val keys: Set<String> get() = entries.keys
    val size: Int get() = entries.size

    fun has(key: String): Boolean = key in entries
    operator fun get(key: String): Entry? = entries[key]

    /** Sum of the clip lengths, without pauses; keys that are missing count 0. */
    fun ms(keys: List<String>): Int = keys.sumOf { entries[it]?.ms ?: 0 }

    companion object {
        val EMPTY = PromptIndex(emptyMap())

        fun parse(tsv: String): PromptIndex {
            val map = LinkedHashMap<String, Entry>()
            for (raw in tsv.lineSequence()) {
                val line = raw.trimEnd('\r')
                if (line.isBlank() || line.startsWith("#")) continue
                val f = line.split('\t')
                if (f.size < 3) continue
                val ms = f[1].toIntOrNull() ?: continue
                map[f[0]] = Entry(f[0], ms, f[2], f.getOrNull(3))
            }
            return PromptIndex(map)
        }
    }
}
