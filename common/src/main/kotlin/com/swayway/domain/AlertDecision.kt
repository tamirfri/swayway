package com.swayway.domain

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Outcome of evaluating what to do with a single sampled commute duration.
 *
 * The Telegram chat is treated as a *log stream*, not an alert system: every
 * configured check produces a [Log] message; loudness reflects user attention
 * worthiness. The previous cooldown-based suppression (skip messages we've
 * already sent recently) was replaced with always-send + loud-once-per-window
 * — the chat record is always complete, the phone only buzzes for first
 * threshold-crossings.
 *
 * - [Skip] — nothing to send (no chat configured, or no duration to log).
 * - [Log] — a message to dispatch to Telegram.
 *   - [Log.loud] drives `disable_notification` (loud=true → notification=on).
 *   - [Log.pinAfterSend] is `true` only on the *first* loud message per
 *     watch-window day, so the pinned message always reflects the latest
 *     threshold-crossing without thrashing on every silent log.
 */
sealed interface AlertDecision {
    data object Skip : AlertDecision

    data class Log(
        val chatId: String,
        val text: String,
        val loud: Boolean,
        val pinAfterSend: Boolean,
    ) : AlertDecision
}

/**
 * Build the [AlertDecision] for a just-sampled duration.
 *
 * @param direction the active watch-window direction at sample time. Used in
 *   the message body for at-a-glance scanning.
 * @param durationSeconds parsed Routes API duration; null if the API call
 *   failed or returned nothing parseable. We still need the [now] in case the
 *   caller wants to log the failure separately via [errorLog].
 * @param now wall-clock timestamp the worker is sampling at, in the user's
 *   local zone — used for the message timestamp and to find today's window
 *   start (the boundary for "first loud message of this window").
 */
fun AppConfig.alertDecision(
    direction: Direction,
    durationSeconds: Int?,
    now: ZonedDateTime,
    workerState: WorkerState = WorkerState(),
): AlertDecision {
    val chatId = telegramChatId
    if (chatId.isNullOrBlank() || durationSeconds == null) return AlertDecision.Skip

    val thresholdSeconds = alertThresholdMinutes * 60
    val belowThreshold = durationSeconds <= thresholdSeconds
    val durationMinutes = durationSeconds / 60

    val firstLoudOfWindow =
        belowThreshold && !alreadyLoudInTodaysWindow(direction = direction, now = now, workerState = workerState)

    return AlertDecision.Log(
        chatId = chatId,
        text =
            formatLogLine(
                direction = direction,
                durationMinutes = durationMinutes,
                thresholdMinutes = alertThresholdMinutes,
                belowThreshold = belowThreshold,
                now = now,
            ),
        loud = firstLoudOfWindow,
        pinAfterSend = firstLoudOfWindow,
    )
}

/**
 * Build a silent error log for a failed route check. The Telegram chat is the
 * canonical observability artifact — silent failures in the worker would
 * leave the user with no way to notice except scrolling logcat.
 */
fun AppConfig.errorLog(
    direction: Direction,
    error: Throwable,
    now: ZonedDateTime,
): AlertDecision {
    val chatId = telegramChatId ?: return AlertDecision.Skip
    val arrow =
        when (direction) {
            Direction.HomeToWork -> "🏠→🏢"
            Direction.WorkToHome -> "🏢→🏠"
        }
    val cause = error.message?.takeIf { it.isNotBlank() } ?: error::class.simpleName.orEmpty()
    return AlertDecision.Log(
        chatId = chatId,
        text = "$arrow ❌ $cause  ${formatHHmm(now)}",
        loud = false,
        pinAfterSend = false,
    )
}

private fun formatLogLine(
    direction: Direction,
    durationMinutes: Int,
    thresholdMinutes: Int,
    belowThreshold: Boolean,
    now: ZonedDateTime,
): String {
    val arrow =
        when (direction) {
            Direction.HomeToWork -> "🏠→🏢"
            Direction.WorkToHome -> "🏢→🏠"
        }
    val status = if (belowThreshold) "✅" else "⚠️"
    return "$arrow $durationMinutes min (threshold $thresholdMinutes) $status ${formatHHmm(now)}"
}

// Locale.ROOT pins Western digits even on Arabic/Persian/Hindi devices, so
// downstream tools that grep/regex log lines for HH:MM keep working.
private fun formatHHmm(now: ZonedDateTime): String = String.format(Locale.ROOT, "%02d:%02d", now.hour, now.minute)

/**
 * True iff [lastLoudAtEpochMillis] is on or after today's active window's
 * start instant. Used to fire only one *loud* message per direction per
 * window-day; subsequent below-threshold samples downgrade to silent logs.
 *
 * If no window applies right now (off-day or off-hours), we conservatively
 * treat any prior loud message as already-counted — the worker shouldn't be
 * running outside a window anyway, but if it is, the silent path is safer.
 */
private fun AppConfig.alreadyLoudInTodaysWindow(
    direction: Direction,
    now: ZonedDateTime,
    workerState: WorkerState,
): Boolean {
    val lastLoud = workerState.lastLoudAtEpochMillis ?: return false
    val window =
        when (direction) {
            Direction.HomeToWork -> homeToWorkWindow
            Direction.WorkToHome -> workToHomeWindow
        } ?: return true

    val windowStartLocal = LocalTime.of(window.startHour, window.startMinute)
    val windowStartInstant =
        now
            .toLocalDate()
            .atTime(windowStartLocal)
            .atZone(now.zone ?: ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    return lastLoud >= windowStartInstant
}
