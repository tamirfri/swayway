package com.swayway

import android.content.Context
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

data class CrashReport(
    val capturedAt: String,
    val text: String,
)

object CrashReporter {
    private const val PREFS_NAME = "crash_report"
    private const val KEY_CAPTURED_AT = "captured_at"
    private const val KEY_TEXT = "text"

    @Volatile
    private var installed = false

    // recreate() after a crash dismiss runs onCreate again. Without an
    // idempotency guard each call would chain another wrapper around the
    // existing handler, growing the chain unboundedly across the process
    // lifetime and re-saving the same report multiple times on the next crash.
    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            save(appContext, throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun get(context: Context): CrashReport? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val capturedAt = prefs.getString(KEY_CAPTURED_AT, null) ?: return null
        val text = prefs.getString(KEY_TEXT, null) ?: return null
        return CrashReport(capturedAt = capturedAt, text = text)
    }

    fun clear(context: Context) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun save(
        context: Context,
        throwable: Throwable,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CAPTURED_AT, Instant.now().toString())
            .putString(KEY_TEXT, throwable.toCrashReportText())
            .commit()
    }
}

internal fun Throwable.toCrashReportText(): String {
    val writer = StringWriter()
    printStackTrace(PrintWriter(writer))
    return writer.toString().redactCrashReport().take(MAX_CRASH_REPORT_CHARS)
}

internal fun String.redactCrashReport(): String =
    replace(Regex("""bot\d+:[A-Za-z0-9_-]+"""), "bot<redacted>")
        .replace(Regex("""\b\d{6,}:[A-Za-z0-9_-]{20,}\b"""), "<telegram-token-redacted>")
        .replace(Regex("""AIza[0-9A-Za-z_-]{20,}"""), "<google-api-key-redacted>")

private const val MAX_CRASH_REPORT_CHARS = 12_000
