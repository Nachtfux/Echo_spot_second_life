package ai.pocket.heyclaude.launch

import ai.pocket.heyclaude.CenterButton
import ai.pocket.heyclaude.Constants
import ai.pocket.heyclaude.Prefs
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat

/**
 * Accessibility service, only acting on the active assistant app ([Prefs.assistant]):
 *  1. After a wake-word launch, find and click the voice-mode button in the Claude or ChatGPT
 *     app (there is no official deep link for voice mode).
 *  2. Notice when the assistant app leaves the foreground and send [Constants.ACTION_RESUME]
 *     so WakeWordService starts listening again.
 *  3. Press the mic-mute / end buttons for [ai.pocket.heyclaude.EchoGuard].
 * All labels come from the [ai.pocket.heyclaude.Assistant] profile.
 *
 * Debug: `adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude`
 * dumps the current window tree to logcat (tag HeyClaude).
 */
class VoiceModeA11yService : AccessibilityService() {

    companion object {
        const val ACTION_DUMP_NODES = "ai.pocket.heyclaude.DUMP_NODES"

        private const val TAG = Constants.TAG
        private const val RETRY_MS = 400L
        private const val MAX_TRIES = 8
        private const val EXTRA_TRIES_AFTER_NEW_CHAT = 4
        private const val LEAVE_DEBOUNCE_MS = 1_500L
        private const val MAX_DEPTH = 40
        private const val MAX_NODES = 1_500
        private const val MAX_TEXT_MATCH_LEN = 40
        private const val MAX_CANDIDATES_LOGGED = 60

        @Volatile
        private var instance: VoiceModeA11yService? = null

        val isConnected: Boolean get() = instance != null

        /** Called by [AssistantLauncher] right after startActivity (any thread). */
        fun onLaunchRequested() {
            val svc = instance ?: return
            svc.handler.post { svc.onLaunch() }
        }

        enum class MicResult { DONE, ALREADY, NOT_VISIBLE, NO_SERVICE, FAILED }

        /** EchoGuard: mute/unmute the mic inside the assistant's voice mode. Main thread. */
        fun setAssistantMic(muted: Boolean): MicResult =
            instance?.assistantMic(muted) ?: MicResult.NO_SERVICE

        /** true = voice-mode screen showing, false = assistant in front without it, null = assistant not in front. */
        fun voiceUiVisible(): Boolean? = instance?.voiceUi()

        fun goHome() {
            instance?.performGlobalAction(GLOBAL_ACTION_HOME)
        }

        /** Voice mode ended normally (end button pressed): forget the cached notification action. */
        fun forgetEndAction() {
            instance?.let { it.handler.post { it.endAction = null } }
        }

        /** Visible texts of the assistant's window (transcript lines etc.), or null if it is not in front. */
        fun assistantTexts(): List<String>? {
            val svc = instance ?: return null
            val root = svc.assistantRoot() ?: return null
            return svc.collect(root).mapNotNull { n ->
                n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 300 }
            }
        }

        /**
         * True when the voice mode shows only the unmute button, i.e. the assistant cannot hear
         * anyone (muted by the user or by the assistant itself); null if it is not in front.
         */
        fun assistantMicMuted(): Boolean? {
            val svc = instance ?: return null
            val root = svc.assistantRoot() ?: return null
            val (mute, unmute) = svc.micButtons(root)
            return mute == null && unmute != null
        }

        /** Presses the end button ("Beenden") in the assistant's voice mode. Main thread. */
        fun endVoiceMode(): Boolean {
            val svc = instance ?: return false
            val root = svc.assistantRoot() ?: return false
            val assistant = Prefs.assistant(svc)
            val end = svc.collect(root).firstOrNull { n ->
                n.contentDescription?.toString()?.let { assistant.isEndButtonLabel(it) } == true
            } ?: return false
            return svc.click(end)
        }

        // --- Spotify play tap (strategy S3 of media.SpotifyPlayer), self-contained ---

        private const val SPOTIFY_PKG = "com.spotify.music"
        private const val SPOTIFY_TAP_RETRY_MS = 500L
        /** No track row visible this long after a page opened: scroll once. */
        private const val SPOTIFY_SCROLL_AFTER_MS = 3_000L
        /** Labels in the row of the big green play button (artist, album and playlist pages). */
        private val SPOTIFY_HEADER_ROW = Regex(
            "^(folgen|gefolgt|follow|following|herunterladen|heruntergeladen|download|downloaded)$",
            RegexOption.IGNORE_CASE,
        )
        /** The green play button's centre, as a share of the screen width from the right edge. */
        private const val HEADER_PLAY_FROM_RIGHT = 0.065f
        /** After the header tap: wait this long, then go on looking (first track, scrolling). */
        private const val SPOTIFY_HEADER_CHECK_MS = 2_500L
        /** No result fits the words heard this long after the search opened: take the top hit. */
        private const val SPOTIFY_ANY_RESULT_MS = 3_500L
        /** Play controls below this share of the screen height belong to the mini player. */
        private const val SPOTIFY_MINI_PLAYER_TOP = 0.82f
        // "wiedergeben" (album), "Playlist wiedergeben", "Play", "Abspielen", "Shuffle play" …
        private val SPOTIFY_PLAY = Regex("(^|\\s)(play|abspielen|wiedergeben|wiedergabe|shuffle play|zufallswiedergabe)(\\s|$)", RegexOption.IGNORE_CASE)
        private val SPOTIFY_NOT_PLAY = Regex("pause|now.?playing|mini|läuft|hörmodus|kontextmenü", RegexOption.IGNORE_CASE)
        private val SPOTIFY_CHIPS = setOf(
            "kunstler", "kuenstler", "artists", "songs", "titel", "alben", "albums", "playlists", "podcasts",
            "profile", "profiles", "genres", "folgen", "episodes", "horbucher", "audiobooks",
        )

        /** Spotify's window is in front; null without the service. */
        fun spotifyInFront(): Boolean? {
            val svc = instance ?: return null
            return try {
                svc.rootInActiveWindow?.packageName?.toString() == SPOTIFY_PKG
            } catch (_: Exception) {
                false
            }
        }

        /** The running Spotify tap; only one at a time (main thread). */
        private var spotifyTapper: SpotifyTapper? = null
        /** Bumped by every start and cancel: a tapper whose number is old taps nothing. */
        private var spotifyTapGeneration = 0

        /**
         * In Spotify's search for [query]: taps a play control, or first opens the result whose
         * title fits [query] and then starts its first track. An empty [query] means Spotify shows
         * an artist/album page already: start its first track. Main thread; [done] runs once
         * (false on timeout), never after a cancel. Spotify 9.x exposes no label on the big green
         * play button, so the first track row ("title_text") is the reliable target.
         * A new call replaces a running tap. Returns the cancel handle of this tap.
         */
        fun tapSpotifyPlay(query: String, timeoutMs: Long, done: (Boolean) -> Unit): () -> Unit {
            val svc = instance ?: run {
                done(false)
                return {}
            }
            cancelSpotifyTap()
            val t = svc.SpotifyTapper(query, timeoutMs, ++spotifyTapGeneration, done)
            spotifyTapper = t
            t.start()
            return { t.cancel() }
        }

        /** Stops the running Spotify tap (if any) without calling its done. Main thread. */
        fun cancelSpotifyTap() {
            spotifyTapGeneration++
            spotifyTapper?.cancel()
            spotifyTapper = null
        }

        private fun spotifyKey(s: CharSequence?): String =
            java.text.Normalizer.normalize(s?.toString().orEmpty().lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("[^a-z0-9]"), "")
    }

    private fun assistantRoot(): AccessibilityNodeInfo? {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return null
        return if (root.packageName?.toString() == Prefs.assistantPackage(this)) root else null
    }

    /** (mute button, unmute button) of the assistant's voice mode, whichever is showing. */
    private fun micButtons(root: AccessibilityNodeInfo): Pair<AccessibilityNodeInfo?, AccessibilityNodeInfo?> {
        val assistant = Prefs.assistant(this)
        var mute: AccessibilityNodeInfo? = null
        var unmute: AccessibilityNodeInfo? = null
        for (n in collect(root)) {
            val d = n.contentDescription?.toString() ?: continue
            if (mute == null && assistant.isMicMuteLabel(d)) mute = n
            else if (unmute == null && assistant.isMicUnmuteLabel(d)) unmute = n
        }
        return mute to unmute
    }

    private fun assistantMic(muted: Boolean): MicResult {
        val root = assistantRoot() ?: return MicResult.NOT_VISIBLE
        val (mute, unmute) = micButtons(root)
        val target = if (muted) mute else unmute
        val other = if (muted) unmute else mute
        if (target == null) return if (other != null) MicResult.ALREADY else MicResult.NOT_VISIBLE
        return if (click(target)) MicResult.DONE else MicResult.FAILED
    }

    private fun voiceUi(): Boolean? {
        val root = assistantRoot() ?: return null
        val (mute, unmute) = micButtons(root)
        return mute != null || unmute != null
    }

    private val handler = Handler(Looper.getMainLooper())

    // --- auto-tap state (main thread only) ---
    private var tries = 0
    private var maxTries = MAX_TRIES
    private var newChatClicked = false
    private var lastAttemptAt = 0L
    private var tapLoopRunning = false

    // --- foreground tracking (main thread only) ---
    private var foregroundPkg: String? = null
    private var leaveCheckPosted = false
    private var imePackages: Set<String> = emptySet()

    private var receiverRegistered = false

    /** DUMP_NODES, from adb only (registered with android.permission.DUMP). */
    private val dumpReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_DUMP_NODES) dumpAllWindows()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Screen went dark while a session was running: the conversation is over.
                    if (LaunchState.sessionActive && LaunchState.assistantSeen) {
                        sendResume("screen off")
                        // The assistant is still the top app: put the clock (home) in front for the next wake-up.
                        bringHomeToFront()
                    }
                }
            }
        }
    }

    private val tapRunnable = Runnable { tapTick() }

    private val leaveCheck = Runnable {
        leaveCheckPosted = false
        checkLeft()
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /** Only the middle button is consumed (see [CenterButton]); every other key passes. */
    override fun onKeyEvent(event: KeyEvent): Boolean =
        CenterButton.onKey(this, event) || super.onKeyEvent(event)

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        refreshImePackages()
        try {
            // SCREEN_OFF is a protected broadcast: only the system sends it.
            ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_EXPORTED)
            receiverRegistered = true
            // Exported so that `adb shell am broadcast` (shell uid, holds DUMP) can reach it; apps cannot.
            ContextCompat.registerReceiver(
                this, dumpReceiver, IntentFilter(ACTION_DUMP_NODES), Constants.PERMISSION_DUMP, null,
                ContextCompat.RECEIVER_EXPORTED,
            )
        } catch (e: Exception) {
            Log.w(TAG, "A11y: registerReceiver failed", e)
        }
        Log.i(TAG, "A11y: service connected")
        if (LaunchState.tapPending()) startTapSequence()
    }

    override fun onInterrupt() {
        Log.i(TAG, "A11y: interrupted")
        stopTapLoop()
    }

    override fun onDestroy() {
        instance = null
        stopTapLoop()
        cancelSpotifyTap()
        handler.removeCallbacks(leaveCheck)
        if (receiverRegistered) {
            for (r in listOf(receiver, dumpReceiver)) {
                try {
                    unregisterReceiver(r)
                } catch (_: Exception) {
                }
            }
            receiverRegistered = false
        }
        Log.i(TAG, "A11y: service destroyed")
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        val target = Prefs.assistantPackage(this)

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (!isIgnoredPackage(pkg)) onForeground(pkg, target)
                if (pkg == target && LaunchState.tapPending()) startTapSequence()
            }
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                if (pkg == target) rememberEndAction(event)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg == target && LaunchState.tapPending() && tapLoopRunning) {
                    // Content changed: try sooner than the next scheduled tick (throttled).
                    if (SystemClock.elapsedRealtime() - lastAttemptAt >= RETRY_MS / 2) {
                        handler.removeCallbacks(tapRunnable)
                        handler.post(tapRunnable)
                    }
                }
            }
        }
    }

    private fun onForeground(pkg: String, target: String) {
        if (pkg == foregroundPkg) return
        foregroundPkg = pkg
        if (!LaunchState.sessionActive) return
        if (pkg == target) {
            if (!LaunchState.assistantSeen) Log.i(TAG, "A11y: $target is in foreground")
            LaunchState.assistantSeen = true
            handler.removeCallbacks(leaveCheck)
            leaveCheckPosted = false
        } else if (LaunchState.assistantSeen && !leaveCheckPosted) {
            Log.i(TAG, "A11y: foreground changed to $pkg, checking in ${LEAVE_DEBOUNCE_MS}ms")
            leaveCheckPosted = true
            handler.postDelayed(leaveCheck, LEAVE_DEBOUNCE_MS)
        }
    }

    private fun checkLeft() {
        if (!LaunchState.sessionActive || !LaunchState.assistantSeen) return
        val target = Prefs.assistantPackage(this)
        val activePkg = try {
            rootInActiveWindow?.packageName?.toString()
        } catch (_: Exception) {
            null
        }
        val current = activePkg?.takeUnless { isIgnoredPackage(it) } ?: foregroundPkg
        if (current == target) {
            Log.i(TAG, "A11y: $target is back in foreground, no resume")
            foregroundPkg = target
            return
        }
        sendResume("$target left foreground (now $current)")
    }

    /**
     * The assistant's voice mode keeps running in the background (like a phone call) when you
     * leave the app. Its ongoing notification has an end action ("Beenden"); we keep that
     * PendingIntent and fire it when the conversation should be over.
     */
    private var endAction: android.app.PendingIntent? = null

    private fun rememberEndAction(event: AccessibilityEvent) {
        val n = event.parcelableData as? android.app.Notification ?: return
        val assistant = Prefs.assistant(this)
        val a = n.actions?.firstOrNull { assistant.isEndNotificationAction(it.title?.toString().orEmpty()) } ?: return
        endAction = a.actionIntent
        Log.i(TAG, "A11y: remembered ${assistant.displayName} notification action '${a.title}'")
    }

    private fun endVoiceSession(reason: String) {
        val a = endAction ?: return
        endAction = null
        try {
            a.send()
            Log.i(TAG, "A11y: ended voice mode via the assistant's notification ($reason)")
        } catch (e: Exception) {
            Log.w(TAG, "A11y: notification action failed", e)
        }
    }

    private fun bringHomeToFront() {
        try {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            Log.i(TAG, "A11y: home (clock) brought to front")
        } catch (e: Exception) {
            Log.w(TAG, "A11y: cannot start home", e)
        }
    }

    private fun sendResume(reason: String) {
        // Leaving the assistant ends the conversation, so it does not keep talking in the background.
        endVoiceSession(reason)
        Log.i(TAG, "A11y: sending RESUME ($reason)")
        LaunchState.endSession()
        stopTapLoop()
        handler.removeCallbacks(leaveCheck)
        leaveCheckPosted = false
        try {
            sendBroadcast(Intent(Constants.ACTION_RESUME).setPackage(packageName))
        } catch (e: Exception) {
            Log.w(TAG, "A11y: RESUME broadcast failed", e)
        }
    }

    private fun isIgnoredPackage(pkg: String): Boolean =
        pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg.endsWith(".permissioncontroller") ||
            pkg.endsWith(".packageinstaller") ||
            pkg in imePackages

    private fun refreshImePackages() {
        imePackages = try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.inputMethodList.map { it.packageName }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    // ------------------------------------------------------------------
    // Auto-tap
    // ------------------------------------------------------------------

    /** A new wake-word launch happened: reset per-session state. */
    private fun onLaunch() {
        stopTapLoop()
        handler.removeCallbacks(leaveCheck)
        leaveCheckPosted = false
        foregroundPkg = null
        refreshImePackages()
        // The assistant may already be in front, in which case no window-state event follows.
        val active = try {
            rootInActiveWindow?.packageName?.toString()
        } catch (_: Exception) {
            null
        }
        if (active != null && !isIgnoredPackage(active)) onForeground(active, Prefs.assistantPackage(this))
        startTapSequence()
    }

    private fun startTapSequence() {
        if (!LaunchState.tapPending()) return
        if (tapLoopRunning) return
        tapLoopRunning = true
        tries = 0
        maxTries = MAX_TRIES
        newChatClicked = LaunchState.newChatOpened
        lastAttemptAt = 0L
        Log.i(TAG, "A11y: auto-tap sequence started")
        handler.removeCallbacks(tapRunnable)
        handler.postDelayed(tapRunnable, RETRY_MS)
    }

    private fun stopTapLoop() {
        tapLoopRunning = false
        handler.removeCallbacks(tapRunnable)
    }

    private fun tapTick() {
        if (!tapLoopRunning) return
        if (!LaunchState.tapPending()) {
            Log.i(TAG, "A11y: auto-tap window expired after $tries tries")
            LaunchState.clearTap()
            stopTapLoop()
            return
        }
        lastAttemptAt = SystemClock.elapsedRealtime()
        val assistant = Prefs.assistant(this)
        val target = Prefs.assistantPackage(this, assistant)
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        }
        if (root == null || root.packageName?.toString() != target) {
            // Assistant not (yet) in front: keep waiting without burning a try.
            Log.d(TAG, "A11y: waiting for $target window (active=${root?.packageName})")
            scheduleNext()
            return
        }

        tries++
        // The assistant may come back with an earlier voice session still open (seen with Claude
        // after its process survived in the background), possibly with the mic muted. Then there is
        // no voice button to tap: take over the open session and make sure the user can talk.
        val (muteBtn, unmuteBtn) = micButtons(root)
        if (muteBtn != null || unmuteBtn != null) {
            Log.i(TAG, "A11y: voice mode already open")
            if (muteBtn == null && unmuteBtn != null) {
                Log.i(TAG, "A11y: mic was muted -> unmute ${if (click(unmuteBtn)) "ok" else "failed"}")
            }
            LaunchState.clearTap()
            stopTapLoop()
            return
        }
        val voicePattern = Prefs.voiceButtonPattern(this, assistant)
        val nodes = collect(root)
        // Fresh context per wake-word session (default): otherwise every session continues the
        // last chat and the assistant keeps referring to earlier turns. If no new-chat button is
        // visible (e.g. the app already shows an empty chat), go straight to the voice button.
        if (Prefs.newChatEachSession(this) && !newChatClicked) {
            val newChat = bestMatch(nodes, Prefs.newChatPattern(this, assistant))
            if (newChat != null) {
                newChatClicked = true
                Log.i(TAG, "A11y: new chat for this session ${describe(newChat)} -> ${if (click(newChat)) "ok" else "failed"}")
                maxTries = tries + EXTRA_TRIES_AFTER_NEW_CHAT
                scheduleNext()
                return
            }
        }
        val voice = bestMatch(nodes, voicePattern, exclude = assistant.voiceButtonExclude)
        if (voice != null) {
            Log.i(TAG, "A11y: try $tries/$maxTries: voice button match ${describe(voice)}")
            if (click(voice)) {
                Log.i(TAG, "A11y: voice-mode button tapped")
                LaunchState.clearTap()
                stopTapLoop()
                return
            }
            Log.w(TAG, "A11y: click on voice button failed")
        } else {
            Log.i(TAG, "A11y: try $tries/$maxTries: no node matches $voicePattern")
            if (!newChatClicked) {
                val newChat = bestMatch(nodes, Prefs.newChatPattern(this, assistant))
                if (newChat != null) {
                    Log.i(TAG, "A11y: clicking new-chat ${describe(newChat)}")
                    if (click(newChat)) {
                        newChatClicked = true
                        maxTries = tries + EXTRA_TRIES_AFTER_NEW_CHAT
                    }
                }
            }
            if (tries >= maxTries || tries == 1) logCandidates(nodes)
        }

        if (tries >= maxTries) {
            Log.w(TAG, "A11y: giving up auto-tap after $tries tries; set ${assistant.id}_voice_button_pattern to a label above")
            LaunchState.clearTap()
            stopTapLoop()
            return
        }
        scheduleNext()
    }

    private fun scheduleNext() {
        handler.removeCallbacks(tapRunnable)
        handler.postDelayed(tapRunnable, RETRY_MS)
    }

    /** BFS over the tree, bounded by depth and node count. */
    private fun collect(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.addLast(root to 0)
        while (queue.isNotEmpty() && out.size < MAX_NODES) {
            val (node, depth) = queue.removeFirst()
            out.add(node)
            if (depth >= MAX_DEPTH) continue
            for (i in 0 until node.childCount) {
                val child = try {
                    node.getChild(i)
                } catch (_: Exception) {
                    null
                } ?: continue
                queue.addLast(child to depth + 1)
            }
        }
        return out
    }

    /**
     * Picks the best node matching [pattern]: contentDescription beats viewId beats short text,
     * and visible/clickable nodes win. Long texts are ignored (they are chat messages).
     */
    private fun bestMatch(
        nodes: List<AccessibilityNodeInfo>,
        pattern: Regex,
        exclude: Regex? = null,
    ): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestScore = 0
        for (n in nodes) {
            var score = 0
            val desc = n.contentDescription?.toString()
            val id = n.viewIdResourceName
            val text = n.text?.toString()
            if (exclude != null && listOfNotNull(desc, text).any { exclude.containsMatchIn(it) }) continue
            if (desc != null && desc.length <= 80 && pattern.containsMatchIn(desc)) score = 30
            else if (id != null && pattern.containsMatchIn(id.substringAfter('/'))) score = 20
            else if (text != null && text.length <= MAX_TEXT_MATCH_LEN && pattern.containsMatchIn(text)) score = 10
            if (score == 0) continue
            if (n.isVisibleToUser) score += 5 else score -= 15
            if (n.isClickable) score += 3
            if (n.isEditable) score -= 20
            if (score > bestScore) {
                bestScore = score
                best = n
            }
        }
        return best
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        var hops = 0
        while (n != null && hops < 6) {
            if (n.isClickable && n.isEnabled) {
                if (n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                break
            }
            n = n.parent
            hops++
        }
        return tapAt(node)
    }

    private fun tapXY(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        Log.i(TAG, "A11y: gesture tap at ${x.toInt()},${y.toInt()}")
        return try {
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "A11y: dispatchGesture failed", e)
            false
        }
    }

    private fun tapAt(node: AccessibilityNodeInfo): Boolean {
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.isEmpty) return false
        val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        Log.i(TAG, "A11y: gesture tap at ${r.centerX()},${r.centerY()}")
        return try {
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "A11y: dispatchGesture failed", e)
            false
        }
    }

    // ------------------------------------------------------------------
    // Logging / debugging
    // ------------------------------------------------------------------

    private fun describe(n: AccessibilityNodeInfo): String {
        val r = Rect()
        n.getBoundsInScreen(r)
        val cls = n.className?.toString()?.substringAfterLast('.') ?: "?"
        val sb = StringBuilder(cls)
        n.viewIdResourceName?.let { sb.append(" id=").append(it.substringAfter('/')) }
        n.contentDescription?.let { sb.append(" desc=\"").append(clip(it)).append('"') }
        n.text?.let { sb.append(" text=\"").append(clip(it)).append('"') }
        if (n.isClickable) sb.append(" [click]")
        if (!n.isVisibleToUser) sb.append(" [hidden]")
        sb.append(' ').append(r.toShortString())
        return sb.toString()
    }

    private fun clip(cs: CharSequence): String {
        val s = cs.toString().replace('\n', ' ')
        return if (s.length > 40) s.substring(0, 40) + "…" else s
    }

    /** Compact dump of nodes that could plausibly be the button we are looking for. */
    private fun logCandidates(nodes: List<AccessibilityNodeInfo>) {
        val cands = nodes.filter {
            it.isClickable || !it.contentDescription.isNullOrEmpty() || it.viewIdResourceName != null
        }
        Log.i(TAG, "A11y: ${cands.size} candidate nodes (of ${nodes.size}):")
        cands.take(MAX_CANDIDATES_LOGGED).forEachIndexed { i, n -> Log.i(TAG, "  cand[$i] ${describe(n)}") }
        if (cands.size > MAX_CANDIDATES_LOGGED) Log.i(TAG, "  … ${cands.size - MAX_CANDIDATES_LOGGED} more")
    }

    private fun dumpAllWindows() {
        val roots = try {
            windows.mapNotNull { w -> w.root?.let { "window '${w.title}' type=${w.type}" to it } }
        } catch (_: Exception) {
            emptyList()
        }.ifEmpty {
            listOfNotNull(rootInActiveWindow?.let { "active window" to it })
        }
        Log.i(TAG, "A11y: DUMP_NODES — ${roots.size} window(s), foreground=$foregroundPkg")
        for ((label, root) in roots) {
            Log.i(TAG, "=== $label pkg=${root.packageName} ===")
            var count = 0
            fun walk(n: AccessibilityNodeInfo, depth: Int) {
                if (count >= MAX_NODES) return
                count++
                Log.i(TAG, "  ".repeat(depth.coerceAtMost(20)) + describe(n))
                if (depth >= MAX_DEPTH) return
                for (i in 0 until n.childCount) {
                    val c = try {
                        n.getChild(i)
                    } catch (_: Exception) {
                        null
                    } ?: continue
                    walk(c, depth + 1)
                }
            }
            walk(root, 0)
        }
        Log.i(TAG, "A11y: DUMP_NODES done")
    }

    // ------------------------------------------------------------------
    // Spotify play tap (see companion: tapSpotifyPlay)
    // ------------------------------------------------------------------

    /** One tap per [run] at most; [generation] is its number from [tapSpotifyPlay]. */
    private inner class SpotifyTapper(
        query: String,
        timeoutMs: Long,
        private val generation: Int,
        private val done: (Boolean) -> Unit,
    ) : Runnable {
        private val want = spotifyKey(query)
        private val startedAt = SystemClock.elapsedRealtime()
        private val until = startedAt + timeoutMs
        private var openedResult = false
        private var pageSince = if (query.isEmpty()) SystemClock.elapsedRealtime() else 0L
        private var scrolled = false
        private var headerTapped = false
        private var finished = false

        fun start() {
            handler.post(this)
        }

        /** Stops without calling [done] (the chain was cancelled or moved on). */
        fun cancel() {
            if (finished) return
            finished = true
            handler.removeCallbacks(this)
            if (spotifyTapper === this) spotifyTapper = null
        }

        override fun run() {
            if (finished) return
            // Checked before every tap: a cancelled or replaced tapper must never touch Spotify again.
            if (generation != spotifyTapGeneration) return cancel()
            if (SystemClock.elapsedRealtime() > until) return finish(false)
            // The header tap worked: do not tap a track on top of it.
            if (headerTapped && (getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager).isMusicActive) {
                Log.i(TAG, "A11y: Spotify plays after the header tap")
                return finish(true)
            }
            val root = try {
                rootInActiveWindow
            } catch (_: Exception) {
                null
            }
            if (root != null && root.packageName?.toString() == SPOTIFY_PKG) {
                val screen = Rect()
                root.getBoundsInScreen(screen)
                val nodes = collect(root)
                val play = playButton(nodes, screen)
                val onPage = want.isEmpty() || openedResult
                val track = if (play == null && onPage) firstTrack(nodes, screen) else null
                val anchor = if (play == null && onPage && !headerTapped) headerAnchor(nodes, screen) else null
                if (play == null && anchor != null) {
                    // The big green play button has no accessibility label in Spotify 9.x; it sits at
                    // the right edge of the row with "Folgen" / "Herunterladen".
                    val r = Rect().also { anchor.getBoundsInScreen(it) }
                    headerTapped = tapXY(screen.right - screen.width() * HEADER_PLAY_FROM_RIGHT, r.exactCenterY())
                    Log.i(TAG, "A11y: Spotify header play next to '${anchor.text ?: anchor.contentDescription}' -> ${if (headerTapped) "tapped" else "failed"}")
                    if (headerTapped) {
                        handler.postDelayed(this, SPOTIFY_HEADER_CHECK_MS)
                        return
                    }
                }
                if (play != null) {
                    val ok = click(play)
                    Log.i(TAG, "A11y: Spotify play ${describe(play)} -> ${if (ok) "ok" else "failed"}")
                    if (ok) return finish(true)
                } else if (track != null) {
                    val ok = click(track)
                    Log.i(TAG, "A11y: Spotify first track ${describe(track)} -> ${if (ok) "ok" else "failed"}")
                    if (ok) return finish(true)
                } else if ((want.isEmpty() || openedResult) && !scrolled && pageSince > 0 &&
                    SystemClock.elapsedRealtime() - pageSince >= SPOTIFY_SCROLL_AFTER_MS
                ) {
                    // Artist and album pages start with a large header; the tracks come below it.
                    scrolled = true
                    // The vertical content list, not the horizontal tab pager next to it.
                    val list = nodes.filter { n ->
                        n.isScrollable && Rect().also { n.getBoundsInScreen(it) }.left > screen.left + screen.width() / 5 &&
                            !n.viewIdResourceName.orEmpty().contains("pager") && n.className?.toString()?.contains("Horizontal") != true
                    }.maxByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.height() }
                    val ok = list?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true || swipeUp(screen)
                    Log.i(TAG, "A11y: Spotify page scrolled to the tracks -> ${if (ok) "ok" else "failed"}")
                } else if (!openedResult && want.isNotEmpty()) {
                    // Spotify's top hit is usually right even when its title differs from the words heard.
                    val any = SystemClock.elapsedRealtime() - startedAt >= SPOTIFY_ANY_RESULT_MS
                    (result(nodes, screen) ?: if (any) firstResult(nodes, screen) else null)?.let {
                        openedResult = click(it)
                        if (openedResult) pageSince = SystemClock.elapsedRealtime()
                        Log.i(TAG, "A11y: Spotify result ${describe(it)} -> ${if (openedResult) "opened" else "failed"}")
                    }
                }
            }
            handler.postDelayed(this, SPOTIFY_TAP_RETRY_MS)
        }

        private fun finish(ok: Boolean) {
            finished = true
            handler.removeCallbacks(this)
            if (spotifyTapper === this) spotifyTapper = null
            done(ok)
        }

        /** Topmost visible play control above the mini player. */
        private fun playButton(nodes: List<AccessibilityNodeInfo>, screen: Rect): AccessibilityNodeInfo? {
            val limit = screen.top + screen.height() * SPOTIFY_MINI_PLAYER_TOP
            return nodes.filter { n ->
                val d = n.contentDescription?.toString() ?: return@filter false
                val id = n.viewIdResourceName.orEmpty()
                n.isVisibleToUser && d.length <= 40 && SPOTIFY_PLAY.containsMatchIn(d) &&
                    !SPOTIFY_NOT_PLAY.containsMatchIn(d) && !SPOTIFY_NOT_PLAY.containsMatchIn(id) &&
                    Rect().also { n.getBoundsInScreen(it) }.let { it.top < limit && !it.isEmpty }
            }.minByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.top }
        }

        /** "Folgen" / "Herunterladen" in the page header: the green play button is in the same row. */
        private fun headerAnchor(nodes: List<AccessibilityNodeInfo>, screen: Rect): AccessibilityNodeInfo? =
            nodes.filter { n ->
                val label = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
                n.isVisibleToUser && SPOTIFY_HEADER_ROW.matches(label) &&
                    Rect().also { n.getBoundsInScreen(it) }.let {
                        !it.isEmpty && it.left > screen.left + screen.width() / 5 && it.centerY() < screen.top + screen.height() * 0.75f
                    }
            }.minByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.top }

        /** First track row of an artist/album/playlist page, outside the left sidebar (mini player). */
        private fun firstTrack(nodes: List<AccessibilityNodeInfo>, screen: Rect): AccessibilityNodeInfo? =
            nodes.filter { n ->
                n.isVisibleToUser && n.viewIdResourceName.orEmpty().endsWith("/title_text") &&
                    !n.text.isNullOrBlank() &&
                    Rect().also { n.getBoundsInScreen(it) }.let {
                        !it.isEmpty && it.left > screen.left + screen.width() / 5 && it.top < screen.bottom - 8
                    }
            }.minByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.top }

        /**
         * Topmost search result whose text fits the query (not the search field, not a filter chip,
         * not the mini player / sidebar on the left of the Spot's tablet layout).
         */
        private fun result(nodes: List<AccessibilityNodeInfo>, screen: Rect): AccessibilityNodeInfo? {
            if (want.isEmpty()) return null
            return nodes.filter { n ->
                val t = spotifyKey(n.text)
                val id = n.viewIdResourceName.orEmpty()
                n.isVisibleToUser && !n.isEditable && t.length >= 2 && t !in SPOTIFY_CHIPS &&
                    !id.contains("track_info_view") &&
                    Rect().also { n.getBoundsInScreen(it) }.let { !it.isEmpty && it.left > screen.left + screen.width() / 5 } &&
                    (t == want || (t.length >= 4 && (t.startsWith(want) || want.startsWith(t))) ||
                        (want.length >= 5 && t.contains(want)))
            }.minWithOrNull(
                // The exact name first ("Queen" the artist before "Queen: Greatest Hits"), then the topmost.
                compareBy<AccessibilityNodeInfo> { if (spotifyKey(it.text) == want) 0 else 1 }
                    .thenBy { n -> Rect().also { n.getBoundsInScreen(it) }.top },
            )
        }

        /** The topmost search result row ("title"), whatever its text. */
        private fun firstResult(nodes: List<AccessibilityNodeInfo>, screen: Rect): AccessibilityNodeInfo? =
            nodes.filter { n ->
                n.isVisibleToUser && n.viewIdResourceName.orEmpty().endsWith("/title") && !n.text.isNullOrBlank() &&
                    spotifyKey(n.text) !in SPOTIFY_CHIPS &&
                    Rect().also { n.getBoundsInScreen(it) }.let { !it.isEmpty && it.left > screen.left + screen.width() / 5 }
            }.minByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.top }

        /** Swipes the page content (right of the sidebar) up by about half a screen. */
        private fun swipeUp(screen: Rect): Boolean {
            val x = screen.left + screen.width() * 0.62f
            val path = Path().apply {
                moveTo(x, screen.top + screen.height() * 0.78f)
                lineTo(x, screen.top + screen.height() * 0.30f)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 280))
                .build()
            return try {
                dispatchGesture(gesture, null, null)
            } catch (e: Exception) {
                Log.w(TAG, "A11y: swipe failed", e)
                false
            }
        }
    }
}
