package ai.pocket.heyclaude.launch

import android.os.SystemClock

/**
 * Shared state between [AssistantLauncher] (called from WakeWordService / MainActivity)
 * and [VoiceModeA11yService]. All timestamps use [SystemClock.elapsedRealtime].
 */
internal object LaunchState {
    /** How long after a launch the auto-tap is still attempted. */
    const val PENDING_TAP_WINDOW_MS = 15_000L

    /** Timestamp of the last launch that wants an auto-tap; 0 = none pending. */
    @Volatile
    var pendingTapAt: Long = 0L
        private set

    /** True between a wake-word launch and the RESUME broadcast. */
    @Volatile
    var sessionActive: Boolean = false
        private set

    /** Set once the assistant app has actually been seen in the foreground for this session. */
    @Volatile
    var assistantSeen: Boolean = false

    /** The launch opened a fresh chat by link, so the a11y service need not look for a "new chat" button. */
    @Volatile
    var newChatOpened: Boolean = false
        private set

    @Synchronized
    fun onLaunch(wantTap: Boolean, newChat: Boolean = false) {
        sessionActive = true
        assistantSeen = false
        newChatOpened = newChat
        pendingTapAt = if (wantTap) SystemClock.elapsedRealtime() else 0L
    }

    fun tapPending(): Boolean {
        val t = pendingTapAt
        return t != 0L && SystemClock.elapsedRealtime() - t < PENDING_TAP_WINDOW_MS
    }

    fun clearTap() {
        pendingTapAt = 0L
    }

    @Synchronized
    fun endSession() {
        sessionActive = false
        assistantSeen = false
        pendingTapAt = 0L
    }
}
