package ai.pocket.heyclaude

import ai.pocket.heyclaude.clock.Clock
import ai.pocket.heyclaude.clock.ClockEvents
import ai.pocket.heyclaude.command.CommandExecutor
import ai.pocket.heyclaude.command.CommandParser
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.media.MediaKeys
import ai.pocket.heyclaude.speech.ErrorKind
import ai.pocket.heyclaude.speech.Speech
import ai.pocket.heyclaude.speech.Utterance
import ai.pocket.heyclaude.speech.WeatherCondition
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * adb hooks of the running [WakeWordService]. Registered with [Constants.PERMISSION_DUMP]: `adb
 * shell` holds it, apps do not (the app's own settings go through [WakeWordService.applySetting]).
 * Test hooks (scripts/test-voice.sh): HEARD and FEED_WAV run the whole command path with the
 * command-word rules (never the assistant), DUMP_STATE logs one EVT "state" line, SAY speaks
 * prompt keys or an utterance, COMMAND runs the executor only.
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
        /** `--es text "timer fünf minuten"`: as if Vosk heard it right after the command word. */
        const val ACTION_HEARD = "ai.pocket.heyclaude.HEARD"
        /** `--es file <name.wav in getExternalFilesDir("test")> --ez wake false|true` (16 kHz mono 16-bit). */
        const val ACTION_FEED_WAV = "ai.pocket.heyclaude.FEED_WAV"
        /** One EVT "state" line: mode, language, last heard / outcome, speaking, music, volume, clock. */
        const val ACTION_DUMP_STATE = "ai.pocket.heyclaude.DUMP_STATE"
        /** `--es keys "a,b"` (prompt keys) or `--es utter TimerSet:300` (see [UtterSpec]). */
        const val ACTION_SAY = "ai.pocket.heyclaude.SAY"

        fun filter() = IntentFilter().apply {
            addAction(Constants.ACTION_RESUME)
            addAction(ACTION_MIC_MUTE)
            addAction(ACTION_LEVEL_LOG)
            addAction(ACTION_COMMAND)
            addAction(ACTION_SET_THRESHOLD)
            addAction(ACTION_SET_ASSISTANT)
            addAction(ACTION_SET_LANG)
            addAction(ACTION_HEARD)
            addAction(ACTION_FEED_WAV)
            addAction(ACTION_DUMP_STATE)
            addAction(ACTION_SAY)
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
                speechSettings(context, intent)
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
            // Test hook: adb shell am broadcast -a ai.pocket.heyclaude.HEARD -p ai.pocket.heyclaude --es text "timer fünf minuten"
            ACTION_HEARD -> svc.session.runHeard(intent.getStringExtra("text").orEmpty(), Prefs.wakeMode(context))
            // Test hook: ... FEED_WAV -p ai.pocket.heyclaude --es file de-timer.wav --ez wake true
            ACTION_FEED_WAV -> feedWav(context, intent)
            ACTION_DUMP_STATE -> dumpState(context)
            // A SAY registered by the speech code wins; else prompt keys / utterances go to Speech.feedback.
            ACTION_SAY -> Hooks.debugActions[ACTION_SAY]?.invoke(context, intent) ?: say(intent)
            else -> Hooks.debugActions[intent.action]?.invoke(context, intent)
        }
    }

    /** SET_THRESHOLD extras for the speech and Spotify settings (also on the app's settings screen). */
    private fun speechSettings(context: Context, intent: Intent) {
        val touched = intent.hasExtra("speech") || intent.hasExtra("speech_mode") || intent.hasExtra("spotify_a11y")
        if (intent.hasExtra("speech")) Prefs.setSpeechOn(context, intent.getBooleanExtra("speech", true))
        intent.getStringExtra("speech_mode")?.trim()?.lowercase()?.let { mode ->
            if (mode in Prefs.SPEECH_MODES) {
                Prefs.setSpeechMode(context, mode)
            } else {
                Log.w(Constants.TAG, "SET_THRESHOLD: unknown speech_mode '$mode' (${Prefs.SPEECH_MODES.joinToString("|")})")
            }
        }
        if (intent.hasExtra("spotify_a11y")) Prefs.setSpotifyA11y(context, intent.getBooleanExtra("spotify_a11y", true))
        if (touched) {
            Log.i(
                Constants.TAG,
                "Speech: on=${Prefs.speechOn(context)} mode=${Prefs.speechMode(context)} spotifyA11y=${Prefs.spotifyA11y(context)}",
            )
        }
    }

    /** Reads the WAV off the main thread. Only test files are read; mic audio is never stored. */
    private fun feedWav(context: Context, intent: Intent) {
        val name = intent.getStringExtra("file").orEmpty().trim()
        val wake = intent.getBooleanExtra("wake", false)
        if (!Wav.isSafeName(name)) {
            Evt.log("feed", "file" to name, "wake" to wake, "error" to "bad file name (plain name.wav)")
            return
        }
        val dir = context.getExternalFilesDir("test")
        if (dir == null) {
            Evt.log("feed", "file" to name, "wake" to wake, "error" to "no external files dir")
            return
        }
        val mode = Prefs.wakeMode(context)
        Thread({
            val samples = try {
                val f = File(dir, name)
                require(f.isFile) { "missing: ${f.path}" }
                require(f.length() <= Wav.MAX_BYTES) { "longer than ${Wav.MAX_SECONDS} s" }
                Wav.parse(f.readBytes())
            } catch (e: Exception) {
                Evt.log("feed", "file" to name, "wake" to wake, "error" to (e.message ?: e.javaClass.simpleName))
                return@Thread
            }
            if (wake) {
                // Lead-in so the wake word model settles; tail so Vosk ends the command.
                svc.feedWake(WavSource(samples, realtime = true, lead = 1000, tail = 1500), name)
            } else {
                svc.session.runFeed(samples, name, mode)
            }
        }, "heyclaude-wav").start()
    }

    private fun dumpState(context: Context) {
        val audio = MediaKeys.audio(context)
        val clock = try {
            Clock.client.state()
        } catch (e: Exception) {
            Log.w(Constants.TAG, "clock state failed", e)
            null
        }
        // timerEndMs: wall clock, or elapsedRealtime should the clock count that way.
        val timerS = clock?.timerEndMs?.takeIf { it > 0 }?.let { end ->
            val base = if (end > 1_000_000_000_000L) System.currentTimeMillis() else SystemClock.elapsedRealtime()
            ((end - base + 500) / 1000).coerceAtLeast(0)
        }
        val alarm = clock?.takeIf { it.alarmAtMs > 0 }?.let { "%02d:%02d r=0x%02x".format(it.alarmHour, it.alarmMinute, it.alarmRepeat) }
        val np = clock?.nowPlaying ?: ClockEvents.lastNowPlaying
        val s = svc.session
        Evt.log(
            "state",
            "svc" to WakeWordService.state.name,
            "mode" to Prefs.wakeMode(context),
            "lang" to Prefs.commandLang(context),
            "vosk" to VoiceCommands.ready,
            "heard" to s.lastHeard,
            "outcome" to s.lastOutcome?.name,
            "action" to s.lastAction,
            "result" to s.lastResult,
            "speaking" to Speech.feedback.isSpeaking,
            "music" to audio.isMusicActive,
            "held" to s.holdsMusic,
            "volume" to audio.getStreamVolume(AudioManager.STREAM_MUSIC),
            "vol_max" to audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            "speech_on" to Prefs.speechOn(context),
            "speech_mode" to Prefs.speechMode(context),
            "clock" to (clock != null),
            "ringing" to (clock?.ringing ?: ClockEvents.ringing)?.takeIf { it.isNotEmpty() },
            "timer_s" to timerS,
            "timer_total_s" to clock?.timerTotalS?.takeIf { timerS != null },
            "alarm" to alarm,
            "np_pkg" to np?.pkg,
            "np_state" to np?.state,
            "triggers" to WakeWordService.triggerCount,
            "false_alarms" to CommandSession.falseAlarms,
        )
    }

    private fun say(intent: Intent) {
        val keys = intent.getStringExtra("keys")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val spec = intent.getStringExtra("utter")?.trim().orEmpty()
        when {
            keys.isNotEmpty() -> {
                val joined = keys.joinToString(",")
                Evt.log("speak", "sid" to "say", "keys" to joined)
                Speech.feedback.speakKeys(keys) { Evt.log("speak_done", "sid" to "say", "keys" to joined) }
            }
            spec.isNotEmpty() -> {
                val u = UtterSpec.parse(spec)
                if (u == null) {
                    Evt.log("error", "where" to "say", "utter" to spec, "error" to "unknown utterance")
                    return
                }
                Evt.log("speak", "sid" to "say", "utter" to spec, "say" to u.toString())
                Speech.feedback.speak(u) { Evt.log("speak_done", "sid" to "say", "utter" to spec, "say" to u.toString()) }
            }
            else -> Evt.log("error", "where" to "say", "error" to "need --es keys or --es utter")
        }
    }
}

/**
 * `SAY --es utter <spec>`: the [Utterance] name, arguments after ':' - `Okay`, `TimeNow:7:30`,
 * `DateIs:0:11:29:7`, `TimerSet:300`, `AlarmSet:7:30:0x1f:1`, `Weather:0:12:15:8:RAIN:1`
 * (temperature now "-" = unknown), `Error:NO_INTERNET`. null for anything else.
 */
internal object UtterSpec {
    fun parse(spec: String): Utterance? {
        val p = spec.trim().split(':').map { it.trim() }
        fun int(i: Int): Int? = p.getOrNull(i)?.let { v ->
            try {
                Integer.decode(v)
            } catch (_: NumberFormatException) {
                null
            }
        }
        fun long(i: Int): Long? = p.getOrNull(i)?.toLongOrNull()
        return when (p[0]) {
            "TimeNow" -> Utterance.TimeNow(int(1) ?: return null, int(2) ?: 0)
            "DateIs" -> Utterance.DateIs(int(1) ?: 0, int(2) ?: return null, int(3) ?: return null, int(4) ?: return null)
            "TimerSet" -> Utterance.TimerSet(long(1) ?: return null)
            "TimerRemaining" -> Utterance.TimerRemaining(long(1) ?: return null)
            "TimerCancelled" -> Utterance.TimerCancelled
            "NoTimer" -> Utterance.NoTimer
            "AlarmSet" -> Utterance.AlarmSet(int(1) ?: return null, int(2) ?: 0, int(3) ?: 0, int(4) ?: 0)
            "AlarmNext" -> Utterance.AlarmNext(int(1) ?: return null, int(2) ?: 0, int(3) ?: 0, int(4) ?: 0)
            "AlarmCancelled" -> Utterance.AlarmCancelled
            "NoAlarm" -> Utterance.NoAlarm
            "Snoozed" -> Utterance.Snoozed(int(1) ?: CommandExecutor.DEFAULT_SNOOZE_MIN)
            "SleepSet" -> Utterance.SleepSet(long(1) ?: return null)
            "SleepCancelled" -> Utterance.SleepCancelled
            "Weather" -> Utterance.Weather(
                int(1) ?: 0, int(2), int(3) ?: return null, int(4) ?: return null,
                WeatherCondition.entries.firstOrNull { it.name == p.getOrNull(5) } ?: return null,
                int(6) == 1,
            )
            "VolumeIs" -> Utterance.VolumeIs(int(1) ?: return null)
            "Okay" -> Utterance.Okay
            "Help" -> Utterance.Help
            "NotUnderstood" -> Utterance.NotUnderstood
            "Error" -> Utterance.Error(ErrorKind.entries.firstOrNull { it.name == p.getOrNull(1) } ?: return null)
            else -> null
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
