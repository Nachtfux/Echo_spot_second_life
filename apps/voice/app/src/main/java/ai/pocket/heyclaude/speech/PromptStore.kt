package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import android.content.res.AssetFileDescriptor
import android.content.res.AssetManager
import android.util.Log
import java.io.IOException

/** The prompt clips of one language: assets/prompts/<lang>/<key>.opus (stored uncompressed). */
internal class PromptStore(private val assets: AssetManager, val lang: String) {
    val index: PromptIndex = load()

    fun has(key: String): Boolean = index.has(key)

    /** File descriptor of [key]'s clip, or null when it is missing. */
    fun open(key: String): AssetFileDescriptor? = try {
        assets.openFd("$DIR/$lang/$key.opus")
    } catch (e: IOException) {
        null
    }

    private fun load(): PromptIndex = try {
        assets.open("$DIR/$lang/index.tsv").bufferedReader().use { PromptIndex.parse(it.readText()) }
    } catch (e: IOException) {
        Log.w(Constants.TAG, "Speech: no prompts for '$lang'")
        PromptIndex.EMPTY
    }

    companion object {
        const val DIR = "prompts"
    }
}
