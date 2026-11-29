package ai.pocket.heyclaude.ui

import ai.pocket.heyclaude.Assistant
import ai.pocket.heyclaude.Prefs
import ai.pocket.heyclaude.command.VoiceCommands
import ai.pocket.heyclaude.launch.VoiceModeA11yService
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

/** What the screens check: permissions, the accessibility service, installed apps and models. */
object Checks {
    fun hasMic(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun a11yEnabled(ctx: Context): Boolean {
        val me = ComponentName(ctx, VoiceModeA11yService::class.java)
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it.trim()) == me }
    }

    fun overlayAllowed(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    /** Microphone, accessibility service and "display over other apps" are all granted. */
    fun setupComplete(ctx: Context): Boolean = hasMic(ctx) && a11yEnabled(ctx) && overlayAllowed(ctx)

    fun assistantInstalled(ctx: Context, assistant: Assistant = Prefs.assistant(ctx)): Boolean = try {
        ctx.packageManager.getPackageInfo(Prefs.assistantPackage(ctx, assistant), 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** The Vosk model of the command language is in the app's files folder. */
    fun voskPresent(ctx: Context, lang: String = Prefs.commandLang(ctx)): Boolean =
        File(File(ctx.getExternalFilesDir(null), VoiceCommands.modelDir(lang)), "am").isDirectory

    fun versionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (e: PackageManager.NameNotFoundException) {
        "?"
    }
}
