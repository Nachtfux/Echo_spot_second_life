package ai.pocket.heyclaude.speech

/** Decoded mono 16-bit audio. */
class Pcm(val rate: Int, val samples: ShortArray) {
    val ms: Int get() = if (rate <= 0) 0 else (samples.size * 1000L / rate).toInt()
    val bytes: Int get() = samples.size * 2
}

/**
 * Least-recently-used cache of decoded clips, bounded by bytes. [pinned] keys (the most common
 * clips, decoded at start) are never evicted. Not thread-safe: used on the speech thread only.
 */
class PcmCache(private val maxBytes: Int) {
    private val map = LinkedHashMap<String, Pcm>(64, 0.75f, true)
    private val pinned = HashSet<String>()

    var bytes = 0
        private set

    val size: Int get() = map.size

    operator fun get(key: String): Pcm? = map[key]

    fun contains(key: String) = map.containsKey(key)

    fun put(key: String, pcm: Pcm, pin: Boolean = false) {
        map.remove(key)?.let { bytes -= it.bytes }
        map[key] = pcm
        bytes += pcm.bytes
        if (pin) pinned += key
        trim()
    }

    fun clear() {
        map.clear()
        pinned.clear()
        bytes = 0
    }

    private fun trim() {
        if (bytes <= maxBytes) return
        val it = map.entries.iterator()
        while (bytes > maxBytes && it.hasNext()) {
            val e = it.next()
            if (e.key in pinned) continue
            bytes -= e.value.bytes
            it.remove()
        }
    }
}
