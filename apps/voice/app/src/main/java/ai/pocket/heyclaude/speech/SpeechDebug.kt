package ai.pocket.heyclaude.speech

import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Evt
import ai.pocket.heyclaude.Hooks
import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.command.CommandParser
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log

/**
 * adb debug actions of the speech output (DUMP, via [Hooks.debugActions]):
 *   SET_SPEECH --es mode a11y|alarm|assistant --ez on true|false --ef gain 0.8 --ei a11y_vol 10
 *   SAY --es keys "p.time,v.hour.19,e.min.30" | --es utter "TimeNow:19:30" [--es lang de|en]
 * SAY logs EVT speak / speak_done (ms = request to done, first_ms = to the first sound).
 */
internal object SpeechDebug {
    const val ACTION_SET_SPEECH = "ai.pocket.heyclaude.SET_SPEECH"
    const val ACTION_SAY = "ai.pocket.heyclaude.SAY"

    fun register() {
        Hooks.debugActions[ACTION_SET_SPEECH] = { ctx, i -> applySetting(ctx, i) }
        Hooks.debugActions[ACTION_SAY] = { ctx, i -> say(ctx, i) }
    }

    /** Applies a SET_SPEECH intent; also usable while the service is not running (SettingsReceiver). */
    fun applySetting(ctx: Context, i: Intent) {
        i.getStringExtra("mode")?.trim()?.lowercase()?.let { mode ->
            if (mode in SpeechPrefs.MODES) {
                SpeechPrefs.setMode(ctx, mode)
            } else {
                Log.w(Constants.TAG, "SET_SPEECH: unknown mode '$mode' (${SpeechPrefs.MODES.joinToString("|")})")
            }
        }
        if (i.hasExtra("on")) SpeechPrefs.setOn(ctx, i.getBooleanExtra("on", true))
        if (i.hasExtra("gain")) SpeechPrefs.setGain(ctx, i.getFloatExtra("gain", SpeechPrefs.DEFAULT_GAIN))
        if (i.hasExtra("a11y_vol")) SpeechOutput.setA11yVolume(ctx, i.getIntExtra("a11y_vol", 10))
        SpeechOutput.ensureAudible(ctx, SpeechPrefs.mode(ctx))
        Log.i(Constants.TAG, "Speech: ${SpeechPrefs.describe(ctx)} ${SpeechOutput.describe(ctx)}")
    }

    private fun say(ctx: Context, i: Intent) {
        val lang = i.getStringExtra("lang")?.trim()?.lowercase()?.takeIf { it in CommandParser.LANGS }
            ?: Prefs.commandLang(ctx)
        val fb = Speech.feedback
        val t0 = SystemClock.elapsedRealtime()
        val finish = { s: SpeechPlayer.Stats? ->
            Evt.log("speak_done", "src" to "say", "ms" to SystemClock.elapsedRealtime() - t0, "first_ms" to s?.firstMs)
        }
        val keys = i.getStringExtra("keys")
        val utter = i.getStringExtra("utter")
        when {
            keys != null -> {
                val list = keys.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                Evt.log("speak", "src" to "say", "lang" to lang, "keys" to list.joinToString(","))
                if (fb is PromptFeedback) fb.speakKeys(list, lang, finish) else fb.speakKeys(list) { finish(null) }
            }
            utter != null -> {
                val u = UtteranceSyntax.parse(utter)
                if (u == null) {
                    Log.w(Constants.TAG, "SAY: cannot parse utter '$utter'")
                    Evt.log("error", "src" to "say", "msg" to "bad utter", "utter" to utter)
                    return
                }
                val store = (fb as? PromptFeedback)?.store(lang)
                val parts = Composer.forLang(lang).compose(u) { k -> store?.has(k) == true }
                Evt.log("speak", "src" to "say", "lang" to lang, "say" to u.toString(), "keys" to parts.joinToString(","))
                if (fb is PromptFeedback) fb.speak(u, lang, finish) else fb.speak(u) { finish(null) }
            }
            else -> Log.w(Constants.TAG, "SAY: needs --es keys \"a,b\" or --es utter \"TimeNow:19:30\"")
        }
    }
}
