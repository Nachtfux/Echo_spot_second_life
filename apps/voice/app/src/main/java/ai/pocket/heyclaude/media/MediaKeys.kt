package ai.pocket.heyclaude.media

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

/** Media key presses to whatever app holds the media session (Spotify, our radio). */
object MediaKeys {
    fun send(audio: AudioManager, code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    fun send(ctx: Context, code: Int) = send(audio(ctx), code)

    fun audio(ctx: Context): AudioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
}
