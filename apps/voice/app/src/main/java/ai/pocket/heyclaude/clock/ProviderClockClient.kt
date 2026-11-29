package ai.pocket.heyclaude.clock

import ai.pocket.heyclaude.Constants
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import java.util.concurrent.Executors

/**
 * [ClockClient] over the Spot Clock's API (ContentProvider `ai.pocket.spotclock.api`, call()
 * methods, see apps/clock ClockApi.java). Without that provider (clock missing or v1.0) every
 * call goes to [fallback], the v1.0 broadcasts; a missing provider is looked up again after
 * [RECHECK_MS]. [state] is cached for [CACHE_MS] and dropped by every change and clock event.
 * Calls block for an IPC round trip (overlay runs on its own thread).
 */
internal class ProviderClockClient(
    private val app: Context,
    private val fallback: ClockClient = BroadcastClockClient(app),
) : ClockClient, WeatherRefresher {

    companion object {
        const val AUTHORITY = "ai.pocket.spotclock.api"
        private const val CACHE_MS = 500L
        private const val RECHECK_MS = 30_000L

        /** ClockApi state Bundle (as a key lookup) -> [ClockState]; JVM-tested. */
        internal fun parseState(get: (String) -> Any?): ClockState {
            fun long(k: String) = (get(k) as? Number)?.toLong() ?: 0L
            fun int(k: String, def: Int) = (get(k) as? Number)?.toInt() ?: def
            fun str(k: String) = get(k) as? String
            val weather = if (get("weather_at") is Number) {
                val days = (0 until int("days", 0).coerceIn(0, 2)).map { i ->
                    WeatherDay(
                        tempMax = int("day${i}_max", 0),
                        tempMin = int("day${i}_min", 0),
                        wmo = int("day${i}_wmo", -1),
                        rainProbMax = int("day${i}_rain", -1).takeIf { it >= 0 },
                    )
                }
                WeatherInfo(long("weather_at"), (get("temp_now") as? Number)?.toInt(), (get("wmo_now") as? Number)?.toInt(), days)
            } else {
                null
            }
            val nowPlaying = str("np_pkg")?.takeIf { it.isNotEmpty() }?.let {
                NowPlayingInfo(it, int("np_state", 0), str("np_title"), str("np_artist"), str("np_album"), long("np_at"))
            }
            return ClockState(
                timerEndMs = long("timer_end"),
                timerTotalS = long("timer_total_s"),
                alarmAtMs = long("alarm_at"),
                alarmHour = int("alarm_hour", -1),
                alarmMinute = int("alarm_minute", 0),
                alarmRepeat = int("alarm_repeat", 0),
                snoozeAtMs = long("snooze_at"),
                ringing = str("ringing")?.takeIf { it.isNotEmpty() },
                weather = weather,
                nowPlaying = nowPlaying,
                snoozeKind = str("snooze_kind")?.takeIf { it.isNotEmpty() && long("snooze_at") > 0 },
            )
        }
    }

    private val uri: Uri = Uri.parse("content://$AUTHORITY")
    private val overlays = Executors.newSingleThreadExecutor { r -> Thread(r, "clock-overlay").apply { isDaemon = true } }

    @Volatile private var cached: ClockState? = null
    @Volatile private var cachedAt = 0L
    /** When the provider was found missing (0 = present or not checked yet). */
    @Volatile private var missingAt = 0L

    /** The provider answers (or has not been tried yet). */
    val hasApi: Boolean get() = missingAt == 0L || System.currentTimeMillis() - missingAt >= RECHECK_MS

    /** Drops the cached state (after a change or a clock event). */
    fun invalidate() {
        cached = null
    }

    override fun state(): ClockState? {
        val c = cached
        if (c != null && System.currentTimeMillis() - cachedAt < CACHE_MS) return c
        val b = call("state") ?: return null
        return remember(b)
    }

    override fun setTimer(seconds: Long) =
        change("timer_set", Bundle().apply { putLong("seconds", seconds) }) { fallback.setTimer(seconds) }

    override fun cancelTimer() = change("timer_cancel") { fallback.cancelTimer() }

    override fun setAlarm(hour: Int, minute: Int, repeat: Int) = change(
        "alarm_set",
        Bundle().apply {
            putInt("hour", hour)
            putInt("minute", minute)
            putInt("repeat", repeat)
        },
    ) { fallback.setAlarm(hour, minute, repeat) }

    override fun cancelAlarm() = change("alarm_cancel") { fallback.cancelAlarm() }

    override fun stopRinging() = change("stop_ringing") { fallback.stopRinging() }

    override fun snooze(minutes: Int) =
        change("snooze", Bundle().apply { putInt("minutes", minutes) }) { fallback.snooze(minutes) }

    override fun overlay(text: String, kind: OverlayKind, ms: Int) {
        if (!hasApi) return
        val extras = Bundle().apply {
            putString("text", text)
            putString("kind", kind.name)
            putInt("ms", ms)
        }
        overlays.execute { call("overlay", extras) }
    }

    override fun media(op: MediaOp, query: String?, focus: String?, uri: String?, pkg: String?): Boolean {
        val extras = Bundle().apply {
            putString("op", op.name)
            query?.let { putString("query", it) }
            focus?.let { putString("focus", it) }
            uri?.let { putString("uri", it) }
            pkg?.let { putString("pkg", it) }
        }
        val b = call("media", extras) ?: return fallback.media(op, query, focus, uri, pkg)
        return b.getBoolean("ok", false)
    }

    /**
     * Makes the clock fetch the weather now if its data is older than [maxAgeMs]. Blocks up to
     * ~10 s: not on the main thread. True when data of that age is there afterwards.
     */
    override fun refreshWeather(maxAgeMs: Long): Boolean {
        val b = call("weather_refresh", Bundle().apply { putLong("max_age_ms", maxAgeMs) }) ?: return false
        remember(b)
        return b.getBoolean("ok", false)
    }

    /** A changing call: the result also carries the new state. [viaFallback] when there is no API. */
    private inline fun change(method: String, extras: Bundle? = null, viaFallback: () -> Boolean): Boolean {
        invalidate()
        val b = call(method, extras) ?: return viaFallback()
        remember(b)
        return b.getBoolean("ok", false)
    }

    @Suppress("DEPRECATION")   // Bundle.get(String): the values are plain numbers and strings
    private fun remember(b: Bundle): ClockState {
        val s = parseState { b.get(it) }
        cached = s
        cachedAt = System.currentTimeMillis()
        ClockEvents.syncRinging(s.ringing)
        return s
    }

    /** null = no API (provider missing, no permission) or the call failed. */
    private fun call(method: String, extras: Bundle? = null): Bundle? {
        if (!hasApi) return null
        return try {
            val b = app.contentResolver.call(uri, method, null, extras)
            if (missingAt != 0L) Log.i(Constants.TAG, "Spot Clock API is back")
            missingAt = 0L
            b
        } catch (e: IllegalArgumentException) {
            // Unknown authority: the clock is missing or v1.0.
            if (missingAt == 0L) Log.i(Constants.TAG, "Spot Clock API missing, using the broadcasts")
            missingAt = System.currentTimeMillis()
            null
        } catch (e: SecurityException) {
            // Different signing key: ai.pocket.permission.SPOT is not granted.
            if (missingAt == 0L) Log.w(Constants.TAG, "Spot Clock API refused: ${e.message}")
            missingAt = System.currentTimeMillis()
            null
        } catch (e: Exception) {
            Log.w(Constants.TAG, "clock $method failed: $e")
            null
        }
    }
}
