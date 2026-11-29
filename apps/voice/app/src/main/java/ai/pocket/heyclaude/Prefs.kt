package ai.pocket.heyclaude

import ai.pocket.heyclaude.command.CommandParser
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.util.Locale

object Prefs {
    private const val KEY_THRESHOLD = "threshold"
    private const val KEY_ASSISTANT = "assistant"
    private const val KEY_COMMAND_LANG = "command_lang"
    private const val KEY_RESUME_TIMEOUT = "resume_timeout_s"
    private const val KEY_AUTO_TAP = "auto_tap"
    private const val KEY_SERVICE_ENABLED = "service_enabled"

    // Per-assistant overrides: "<id>_package", "<id>_voice_button_pattern", "<id>_new_chat_pattern"
    // (e.g. "claude_package"). The older un-prefixed regex keys still apply to Claude.
    private const val SUFFIX_PACKAGE = "_package"
    private const val SUFFIX_VOICE_BUTTON_PATTERN = "_voice_button_pattern"
    private const val SUFFIX_NEW_CHAT_PATTERN = "_new_chat_pattern"
    private const val LEGACY_VOICE_BUTTON_PATTERN = "voice_button_pattern"
    private const val LEGACY_NEW_CHAT_PATTERN = "new_chat_pattern"

    const val DEFAULT_THRESHOLD = 0.5f
    const val DEFAULT_RESUME_TIMEOUT_S = 600

    /** The app's preferences; other packages keep their own prefs objects on top of it. */
    internal fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    fun threshold(ctx: Context): Float = sp(ctx).getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD)

    fun setThreshold(ctx: Context, value: Float) {
        sp(ctx).edit().putFloat(KEY_THRESHOLD, value.coerceIn(0.05f, 0.99f)).apply()
    }

    /** The assistant app that the wake word opens (default Claude). */
    fun assistant(ctx: Context): Assistant =
        Assistant.fromId(sp(ctx).getString(KEY_ASSISTANT, null)) ?: Assistant.DEFAULT

    fun setAssistant(ctx: Context, assistant: Assistant) {
        sp(ctx).edit().putString(KEY_ASSISTANT, assistant.id).apply()
    }

    /** Language of the offline voice commands: "de" or "en" (default: system locale). */
    fun commandLang(ctx: Context): String =
        sp(ctx).getString(KEY_COMMAND_LANG, null)?.takeIf { it in CommandParser.LANGS }
            ?: defaultCommandLang()

    fun setCommandLang(ctx: Context, lang: String) {
        require(lang in CommandParser.LANGS) { "unsupported command language '$lang'" }
        sp(ctx).edit().putString(KEY_COMMAND_LANG, lang).apply()
    }

    fun defaultCommandLang(): String = if (Locale.getDefault().language == "de") "de" else "en"

    /** Package of [assistant]; can be overridden with the pref "<id>_package". */
    fun assistantPackage(ctx: Context, assistant: Assistant = assistant(ctx)): String =
        sp(ctx).getString(assistant.id + SUFFIX_PACKAGE, null)?.trim()?.takeIf { it.isNotEmpty() }
            ?: assistant.packageName

    fun voiceButtonPattern(ctx: Context, assistant: Assistant = assistant(ctx)): Regex =
        regexOrDefault(override(ctx, assistant, SUFFIX_VOICE_BUTTON_PATTERN, LEGACY_VOICE_BUTTON_PATTERN), assistant.voiceButton)

    fun newChatPattern(ctx: Context, assistant: Assistant = assistant(ctx)): Regex =
        regexOrDefault(override(ctx, assistant, SUFFIX_NEW_CHAT_PATTERN, LEGACY_NEW_CHAT_PATTERN), assistant.newChatButton)

    /** Safety net: listening resumes after this many seconds if no RESUME broadcast arrives. */
    fun resumeTimeoutSec(ctx: Context): Int =
        sp(ctx).getInt(KEY_RESUME_TIMEOUT, DEFAULT_RESUME_TIMEOUT_S).coerceAtLeast(10)

    fun autoTap(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_AUTO_TAP, true)

    /** Threshold for the stop word ("Danke Claude"); separate from the wake word's. */
    fun stopThreshold(ctx: Context): Float = sp(ctx).getFloat("stop_threshold", 0.5f)

    fun setStopThreshold(ctx: Context, value: Float) {
        sp(ctx).edit().putFloat("stop_threshold", value.coerceIn(0.05f, 0.99f)).apply()
    }

    /**
     * Consecutive 80 ms frames the wake score must stay above the threshold. More frames = far fewer
     * false wakes from TV/voices in the room (measured on 10.7 h of real-world audio, see
     * training/evaluate.py) at a small cost in recall.
     */
    const val DEFAULT_TRIGGER_FRAMES = 4

    fun triggerFrames(ctx: Context): Int = sp(ctx).getInt("trigger_frames", DEFAULT_TRIGGER_FRAMES)

    fun setTriggerFrames(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("trigger_frames", value.coerceIn(1, 10)).apply()
    }

    /** Start every wake-word session in a new chat instead of continuing the last one. */
    fun newChatEachSession(ctx: Context): Boolean = sp(ctx).getBoolean("new_chat_each_session", true)

    fun setNewChatEachSession(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean("new_chat_each_session", value).apply()
    }

    /**
     * Full duplex: EchoGuard does not mute the assistant's mic while it speaks, so you can talk
     * over it. Only useful with working echo cancellation (otherwise the assistant hears itself).
     */
    fun fullDuplex(ctx: Context): Boolean = sp(ctx).getBoolean("full_duplex", false)

    fun setFullDuplex(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean("full_duplex", value).apply()
    }

    /** What the wake word does during a conversation: "interrupt" (listen to me / continue) or "end". */
    fun wakeInSession(ctx: Context): String =
        sp(ctx).getString("wake_in_session", WAKE_INTERRUPT)?.takeIf { it == WAKE_END } ?: WAKE_INTERRUPT

    fun setWakeInSession(ctx: Context, value: String) {
        sp(ctx).edit().putString("wake_in_session", if (value == WAKE_END) WAKE_END else WAKE_INTERRUPT).apply()
    }

    /** Seconds nobody talks to the assistant before EchoGuard parks the session (mutes its mic). */
    fun idleSec(ctx: Context): Int = sp(ctx).getInt("idle_sec", 10).coerceIn(3, 120)

    fun setIdleSec(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("idle_sec", value.coerceIn(3, 120)).apply()
    }

    /** Seconds a parked session stays open for "Hey Claude"; 0 = end instead of parking. */
    fun parkSec(ctx: Context): Int = sp(ctx).getInt("park_sec", 60).coerceIn(0, 600)

    fun setParkSec(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("park_sec", value.coerceIn(0, 600)).apply()
    }

    /** Short tones for "listening", "parked" and "ended". */
    fun earcons(ctx: Context): Boolean = sp(ctx).getBoolean("earcons", true)

    fun setEarcons(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean("earcons", value).apply()
    }

    const val WAKE_INTERRUPT = "interrupt"
    const val WAKE_END = "end"

    // Wake modes: what listens outside conversations (pref "wake_mode", see [wakeMode]).
    /** Pre-trained "Alexa" (alexa_v0.1.onnx): offline voice commands only, never the assistant. */
    const val WAKE_ALEXA = "alexa"
    /** Pre-trained "Hey Jarvis" (hey_jarvis_v0.1.onnx): like [WAKE_ALEXA], for homes with other Echo devices. */
    const val WAKE_JARVIS = "hey_jarvis"
    /** The assistant's own wake word ("Hey Claude"): voice commands and the assistant (old behaviour). */
    const val WAKE_ASSISTANT = "assistant"
    /** No wake word: the mic stays closed until the middle button or TRIGGER_NOW. */
    const val WAKE_OFF = "off"
    val WAKE_MODES = listOf(WAKE_ALEXA, WAKE_JARVIS, WAKE_ASSISTANT, WAKE_OFF)

    /**
     * Wake mode outside conversations, one of [WAKE_MODES]. With "alexa" / "hey_jarvis" / "off" the
     * assistant starts and ends only via the middle button ([CenterButton]); during a conversation
     * every mode behaves the same (stop word, "Hey Claude" to continue / interrupt).
     * Default "assistant": without the installer's key layout there is no middle button, so the
     * wake word must still reach the assistant. Unknown values (and the old "wake_word" boolean)
     * are ignored.
     */
    fun wakeMode(ctx: Context): String =
        sp(ctx).getString("wake_mode", null)?.takeIf { it in WAKE_MODES } ?: WAKE_ASSISTANT

    fun setWakeMode(ctx: Context, mode: String) {
        require(mode in WAKE_MODES) { "unknown wake mode '$mode'" }
        sp(ctx).edit().putString("wake_mode", mode).apply()
    }

    /** True for the modes whose word only starts voice commands ("alexa", "hey_jarvis"). */
    fun isCommandWord(mode: String?): Boolean = mode == WAKE_ALEXA || mode == WAKE_JARVIS

    /** Model of a command-word mode (e.g. alexa_v0.1.onnx, attached as an extra model), else null. */
    fun commandWordModel(mode: String?): String? = if (isCommandWord(mode)) "${mode}_v0.1.onnx" else null

    /**
     * Threshold / consecutive frames of the command word; [threshold] and [triggerFrames] stay the
     * assistant wake word's (also used during conversations). Measured on 10.7 h of real-world
     * audio, 0.5/3 frames: Alexa 0.56, Hey Jarvis 0.19 false alarms per hour.
     */
    fun commandWordThreshold(ctx: Context): Float =
        sp(ctx).getFloat("command_word_threshold", 0.5f).coerceIn(0.05f, 0.99f)

    fun setCommandWordThreshold(ctx: Context, value: Float) {
        sp(ctx).edit().putFloat("command_word_threshold", value.coerceIn(0.05f, 0.99f)).apply()
    }

    fun commandWordFrames(ctx: Context): Int = sp(ctx).getInt("command_word_frames", 3).coerceIn(1, 10)

    fun setCommandWordFrames(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("command_word_frames", value.coerceIn(1, 10)).apply()
    }

    // ---- Sensitivity presets: the app's "Niedrig / Normal / Hoch" (same values as scripts/lib.sh) ----

    /** Threshold of the command words ("Alexa", "Hey Jarvis") in every [Sensitivity] preset. */
    const val PRESET_COMMAND_WORD_THRESHOLD = 0.5f
    /** Threshold of the assistant wake word ("Hey Claude") in every [Sensitivity] preset. */
    const val PRESET_ASSISTANT_THRESHOLD = 0.6f

    /**
     * Sensitivity of the wake words. The thresholds stay fixed; a preset sets how many consecutive
     * 80 ms frames must stay above them (fewer = reacts more easily, but more false wakes; measured
     * on 10.7 h of real-world audio, see scripts/lib.sh). Every preset sets both words, like the
     * installer's CFG_SENSITIVITY.
     */
    enum class Sensitivity(val id: String, val commandWordFrames: Int, val assistantFrames: Int) {
        LOW("low", 4, 5),
        NORMAL("normal", 3, 4),
        HIGH("high", 2, 3);

        /** Consecutive frames of the active word: the command word's in [isCommandWord] modes, else the assistant's. */
        fun frames(commandWord: Boolean): Int = if (commandWord) commandWordFrames else assistantFrames

        companion object {
            fun fromId(id: String?): Sensitivity? = entries.firstOrNull { it.id == id }

            /**
             * The preset whose frames for the active word are [frames], or null for own values (e.g.
             * set with SET_THRESHOLD --ei frames 1). Only the frames decide: they matter far more
             * than the threshold, and the app's default assistant threshold (0.5) is not the preset's.
             */
            fun match(commandWord: Boolean, frames: Int): Sensitivity? =
                entries.firstOrNull { it.frames(commandWord) == frames }
        }
    }

    /** The preset of the word that listens now (wake mode "off": the assistant's, used in conversations). */
    fun sensitivity(ctx: Context): Sensitivity? {
        val commandWord = isCommandWord(wakeMode(ctx))
        return Sensitivity.match(commandWord, if (commandWord) commandWordFrames(ctx) else triggerFrames(ctx))
    }

    /** Writes the thresholds and frames of [s] for both words; a running service uses them from the next frame. */
    fun setSensitivity(ctx: Context, s: Sensitivity) {
        sp(ctx).edit()
            .putFloat(KEY_THRESHOLD, PRESET_ASSISTANT_THRESHOLD)
            .putInt("trigger_frames", s.assistantFrames)
            .putFloat("command_word_threshold", PRESET_COMMAND_WORD_THRESHOLD)
            .putInt("command_word_frames", s.commandWordFrames)
            .apply()
    }

    // Spoken confirmations and Spotify automation: the speech code (speech/) and the media code
    // (media/) read these keys; the settings screen and SET_THRESHOLD write them.
    const val KEY_SPEECH_ON = "speech_on"
    const val KEY_SPEECH_MODE = "speech_mode"
    const val KEY_SPOTIFY_A11Y = "spotify_a11y"
    /** Speech output modes (pref [KEY_SPEECH_MODE]); default [SPEECH_ASSISTANT] (follows the music volume). */
    const val SPEECH_A11Y = "a11y"
    const val SPEECH_ALARM = "alarm"
    const val SPEECH_ASSISTANT = "assistant"
    val SPEECH_MODES = listOf(SPEECH_A11Y, SPEECH_ALARM, SPEECH_ASSISTANT)

    /** Short spoken confirmations ("Timer für fünf Minuten") instead of tones only. */
    fun speechOn(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_SPEECH_ON, true)

    fun setSpeechOn(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_SPEECH_ON, value).apply()
    }

    /** How speech is played: one of [SPEECH_MODES]. */
    fun speechMode(ctx: Context): String =
        sp(ctx).getString(KEY_SPEECH_MODE, null)?.takeIf { it in SPEECH_MODES } ?: SPEECH_ASSISTANT

    fun setSpeechMode(ctx: Context, mode: String) {
        require(mode in SPEECH_MODES) { "unknown speech mode '$mode'" }
        sp(ctx).edit().putString(KEY_SPEECH_MODE, mode).apply()
    }

    /** The accessibility service may tap Spotify's UI to start playback. */
    fun spotifyA11y(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_SPOTIFY_A11Y, true)

    fun setSpotifyA11y(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_SPOTIFY_A11Y, value).apply()
    }

    /** Skip the neural networks while the room is quiet (see SilenceGate). */
    fun silenceGate(ctx: Context): Boolean = sp(ctx).getBoolean("silence_gate", true)

    /** Saying the wake word during a conversation ends it. */
    fun stopByWakeWord(ctx: Context): Boolean = sp(ctx).getBoolean("stop_by_wake_word", true)

    /** Mute the mic while the assistant speaks (see [EchoGuard]). */
    fun echoGuard(ctx: Context): Boolean = sp(ctx).getBoolean("echo_guard", true)

    /** Whether the user wants the listener running (honoured by BootReceiver). */
    fun serviceEnabled(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_SERVICE_ENABLED, true)

    fun setServiceEnabled(ctx: Context, enabled: Boolean) {
        sp(ctx).edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply()
    }

    private fun override(ctx: Context, assistant: Assistant, suffix: String, legacyKey: String): String? {
        val prefs = sp(ctx)
        return prefs.getString(assistant.id + suffix, null)
            ?: if (assistant == Assistant.CLAUDE) prefs.getString(legacyKey, null) else null
    }

    private fun regexOrDefault(stored: String?, default: Regex): Regex {
        if (!stored.isNullOrBlank()) {
            try {
                return Regex(stored)
            } catch (e: Exception) {
                Log.w(Constants.TAG, "Invalid regex in prefs '$stored', using default", e)
            }
        }
        return default
    }
}
