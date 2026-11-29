package ai.pocket.heyclaude

import android.util.Log

/**
 * Machine-readable log lines for the test scripts: `EVT {"t":"decision","outcome":"RUN_COMMAND",
 * "action":"Timer(300s)"}`. Types: capture_start, heard, decision, action, result, speak,
 * speak_done, resume, spotify, radio, clock, error, feed.
 */
object Evt {
    fun log(type: String, vararg kv: Pair<String, Any?>) {
        Log.i(Constants.TAG, "EVT " + json(type, *kv))
    }

    /** One-line JSON object: "t" first, then [kv] in order; numbers and booleans unquoted. */
    fun json(type: String, vararg kv: Pair<String, Any?>): String {
        val sb = StringBuilder("{\"t\":")
        quote(sb, type)
        for ((k, v) in kv) {
            sb.append(',')
            quote(sb, k)
            sb.append(':')
            when {
                v == null -> sb.append("null")
                v is Boolean -> sb.append(v)
                v is Int || v is Long || v is Short || v is Byte -> sb.append(v)
                v is Float && v.isFinite() -> sb.append(v)
                v is Double && v.isFinite() -> sb.append(v)
                else -> quote(sb, v.toString())
            }
        }
        return sb.append('}').toString()
    }

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }
}
