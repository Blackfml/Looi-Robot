package com.looi.app.util

import android.util.Log

object LooiLog {
    private const val PREFIX = "LOOI."
    private const val MAX_CHARS = 300
    private val QUERY_SECRET = Regex("""(?i)([?&](?:api[_-]?key|key|token)=)[^&\s#]+""")
    private val AUTH_HEADER = Regex("""(?i)\b(authorization)\s*[=:]\s*(?:bearer\s+)?[^\s,;&]+""")
    private val BEARER = Regex("""(?i)\b(bearer)\s+[A-Za-z0-9._~+/=-]+""")
    private val KEY_VALUE = Regex("""(?i)\b(api[_-]?key|access[_-]?token|refresh[_-]?token|token|key)\b\s*[=:]\s*(?:"[^"]*"|'[^']*'|[^\s,;&]+)""")

    fun d(tag: String, message: String) {
        Log.d(PREFIX + tag, safe(message))
    }

    fun i(tag: String, message: String) {
        Log.i(PREFIX + tag, safe(message))
    }

    fun w(tag: String, message: String) {
        Log.w(PREFIX + tag, safe(message))
    }

    fun e(tag: String, message: String, error: Throwable? = null) {
        if (error == null) {
            Log.e(PREFIX + tag, safe(message))
        } else {
            Log.e(PREFIX + tag, safe("$message (${error.javaClass.simpleName}: ${error.message.orEmpty()})"))
        }
    }

    internal fun redact(message: String): String = message
        .replace(QUERY_SECRET, "\$1***")
        .replace(AUTH_HEADER, "\$1=***")
        .replace(BEARER, "\$1 ***")
        .replace(KEY_VALUE, "\$1=***")

    private fun safe(message: String): String = redact(message).take(MAX_CHARS)
}
