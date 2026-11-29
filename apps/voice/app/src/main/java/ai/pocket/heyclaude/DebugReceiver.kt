package ai.pocket.heyclaude

import ai.pocket.heyclaude.clock.ClockEvents
import ai.pocket.heyclaude.command.CommandParser
import ai.pocket.heyclaude.command.VoiceCommands
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log

/**
 * adb hooks of the running [WakeWordService]. Registered with [Constants.PERMISSION_DUMP]: `adb
 * shell` holds it, apps do not (the app's own settings go through [WakeWordService.applySetting]).
 */
internal class DebugReceiver(private val svc: WakeWordService) : BroadcastReceiver() {

    companion object {
        /** `--ez on true|false` */
        const val ACTION_MIC_MUTE = "ai.pocket.heyclaude.MIC_MUTE"
        /** `--ez on true|false` */
        const val ACTION_LEVEL_LOG = "ai.pocket.heyclaude.LEVEL_LOG"
        /** `--es text "spiel queen"` */
        const val ACTION_COMMAND = "ai.pocket.heyclaude.COMMAND"
        const val ACTION_SET_THRESHOLD = "ai.pocket.heyclaude.SET_THRESHOLD"
        /** `--es assistant claude|chatgpt` */
        const val ACTION_SET_ASSISTANT = "ai.pocket.heyclaude.SET_ASSISTANT"
        /** `--es lang de|en` */
        const val ACTION_SET_LANG = "ai.pocket.heyclaude.SET_LANG"

        fun filter() = IntentFilter().apply {
            addAction(Constants.ACTION_RESUME)
            addAction(ACTION_MIC_MUTE)
            addAction(ACTION_LEVEL_LOG)
            addAction(ACTION_COMMAND)
            addAction(ACTION_SET_THRESHOLD)
            addAction(ACTION_SET_ASSISTANT)
            addAction(ACTION_SET_LANG)
            Hooks.debugActions.keys.forEach { addAction(it) }
        }

        /**
         * Persists a [ACTION_SET_ASSISTANT] / [ACTION_SET_LANG] intent to [Prefs]. Returns false
         * (and logs why) for unknown values. Also used by [SettingsReceiver] while the service is
         * not running.
         */
        fun saveSetting(ctx: Context, intent: Intent): Boolean {
            when (intent.action) {
                ACTION_SET_ASSISTANT -> {
                    val raw = intent.getStringExtra("assistant")
                    val assistant = Assistant.fromId(raw)
                    if (assistant == null) {
                        Log.w(Constants.TAG, "SET_ASSISTANT: unknown assistant '$raw' (${Assistant.entries.joinToString("|") { it.id }})")
                        return false
                    }
                    Prefs.setAssistant(ctx, assistant)
                    Log.i(Constants.TAG, "Assistant -> ${assistant.id} (${Prefs.assistantPackage(ctx, assistant)})")
                    return true
                }
                ACTION_SET_LANG -> {
                    val lang = intent.getStringExtra("lang")?.trim()?.lowercase()
                    if (lang == null || lang !in CommandParser.LANGS) {
                        Log.w(Constants.TAG, "SET_LANG: unsupported language '$lang' (${CommandParser.LANGS.joinToString("|")})")
                        return false
                    }
                    Prefs.setCommandLang(ctx, lang)
                    Log.i(Constants.TAG, "Command language -> $lang (${VoiceCommands.modelDir(lang)})")
                    return true
                }
            }
            return false
        }
    }

    override fun onReceive(context: Context, intent: Intent) = handle(context, intent)

    /** Main thread. */
    fun handle(context: Context, intent: Intent) {
        when (intent.action) {
            Constants.ACTION_RESUME -> svc.requestResume("broadcast")
            // Test hook: adb shell am broadcast -a ai.pocket.heyclaude.MIC_MUTE --ez on true
            ACTION_MIC_MUTE -> EchoGuard.forceMute(intent.getBooleanExtra("on", false))
            ACTION_LEVEL_LOG -> WakeWordService.levelLog = intent.getBooleanExtra("on", false)
            // Setup hook: adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD --ef wake 0.7 --ef stop 0.5
            // Wake mode: ... SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode alexa --ef cmd_wake 0.5 --ei cmd_frames 3
            ACTION_SET_THRESHOLD -> {
                if (intent.hasExtra("wake")) Prefs.setThreshold(context, intent.getFloatExtra("wake", 0.5f))
                if (intent.hasExtra("stop")) Prefs.setStopThreshold(context, intent.getFloatExtra("stop", 0.5f))
                if (intent.hasExtra("frames")) Prefs.setTriggerFrames(context, intent.getIntExtra("frames", Prefs.DEFAULT_TRIGGER_FRAMES))
                if (intent.hasExtra("new_chat")) Prefs.setNewChatEachSession(context, intent.getBooleanExtra("new_chat", true))
                if (intent.hasExtra("duplex")) Prefs.setFullDuplex(context, intent.getBooleanExtra("duplex", false))
                intent.getStringExtra("wake_in_session")?.let { Prefs.setWakeInSession(context, it) }
                if (intent.hasExtra("idle_sec")) Prefs.setIdleSec(context, intent.getIntExtra("idle_sec", 10))
                if (intent.hasExtra("park_sec")) Prefs.setParkSec(context, intent.getIntExtra("park_sec", 60))
                if (intent.hasExtra("earcons")) Prefs.setEarcons(context, intent.getBooleanExtra("earcons", true))
                intent.getStringExtra("wake_mode")?.trim()?.lowercase()?.let { mode ->
                    if (mode in Prefs.WAKE_MODES) {
                        Prefs.setWakeMode(context, mode)   // the worker switches within ~2 s
                    } else {
                        Log.w(Constants.TAG, "SET_THRESHOLD: unknown wake_mode '$mode' (${Prefs.WAKE_MODES.joinToString("|")})")
                    }
                }
                if (intent.hasExtra("cmd_wake")) Prefs.setCommandWordThreshold(context, intent.getFloatExtra("cmd_wake", 0.5f))
                if (intent.hasExtra("cmd_frames")) Prefs.setCommandWordFrames(context, intent.getIntExtra("cmd_frames", 3))
                Log.i(
                    Constants.TAG,
                    "Thresholds: wake=${Prefs.threshold(context)} stop=${Prefs.stopThreshold(context)} " +
                        "frames=${Prefs.triggerFrames(context)} newChat=${Prefs.newChatEachSession(context)} " +
                        "duplex=${Prefs.fullDuplex(context)} wakeInSession=${Prefs.wakeInSession(context)} " +
                        "idle=${Prefs.idleSec(context)}s park=${Prefs.parkSec(context)}s earcons=${Prefs.earcons(context)} " +
                        "wakeMode=${Prefs.wakeMode(context)} " +
                        "cmdWake=${Prefs.commandWordThreshold(context)}/${Prefs.commandWordFrames(context)}",
                )
            }
            // Test hook: adb shell am broadcast -a ai.pocket.heyclaude.COMMAND --es text "spiel queen"
            ACTION_COMMAND -> svc.session.runTest(intent.getStringExtra("text").orEmpty())
            // Setup hook: adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt
            ACTION_SET_ASSISTANT -> if (saveSetting(context, intent)) svc.reloadModels()
            // Setup hook: adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en
            ACTION_SET_LANG -> if (saveSetting(context, intent)) {
                VoiceCommands.setLanguage(context, Prefs.commandLang(context))
            }
            else -> Hooks.debugActions[intent.action]?.invoke(context, intent)
        }
    }
}

/**
 * Broadcasts from Spot Voice itself and from the Spot Clock, registered with
 * [Constants.PERMISSION_SPOT] (signature): RESUME, QUERY_STATE, CLOCK_EVENT.
 */
internal class PeerReceiver(private val svc: WakeWordService) : BroadcastReceiver() {

    companion object {
        fun filter() = IntentFilter().apply {
            addAction(Constants.ACTION_RESUME)
            addAction(Constants.ACTION_QUERY_STATE)
            addAction(Constants.ACTION_CLOCK_EVENT)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Constants.ACTION_RESUME -> svc.requestResume("broadcast")
            Constants.ACTION_QUERY_STATE -> svc.sendClockState()
            Constants.ACTION_CLOCK_EVENT -> ClockEvents.onBroadcast(intent)
        }
    }
}
