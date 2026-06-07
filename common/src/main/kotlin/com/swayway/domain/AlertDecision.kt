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
 * — the chat record is always complete, the phone only buzzes when the
 * route first crosses today's dynamic go-out target.
 *
 * - [Skip] — nothing to send (no chat configured, or no duration to log).
 * - [Log] — a message to dispatch to Telegram.
 *   - [Log.loud] drives `disable_notification` (loud=true → notification=on).
 */
sealed interface AlertDecision {
    data object Skip : AlertDecision

    data class Log(
        val chatId: String,
        val text: String,
        val loud: Boolean,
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
 * @param forecast the tick's forecast-derived target, or null when the
 *   forecast scan produced nothing usable. Passing the whole decision keeps
 *   its "best / go-out / tolerance" fields together — they're present or
 *   absent as a unit, never independently.
 * @param now wall-clock timestamp the worker is sampling at, in the user's
 *   local zone — used for the message timestamp and to find today's window
 *   start (the boundary for "first loud message of this window").
 */
fun AppConfig.alertDecision(
    direction: Direction,
    durationSeconds: Int?,
    forecast: RouteForecastDecision?,
    now: ZonedDateTime,
    workerState: WorkerState = WorkerState(),
): AlertDecision {
    val chatId = telegramChatId
    if (chatId.isNullOrBlank() || durationSeconds == null) return AlertDecision.Skip

    val dynamicTargetSeconds = forecast?.dynamicTarget?.ceilWholeSeconds()
    val belowTarget = dynamicTargetSeconds != null && durationSeconds <= dynamicTargetSeconds
    val firstLoudOfWindow =
        belowTarget && !alreadyLoudInTodaysWindow(direction = direction, now = now, workerState = workerState)

    return AlertDecision.Log(
        chatId = chatId,
        text =
            formatLogLine(
                direction = direction,
                durationSeconds = durationSeconds,
                forecast = forecast,
                belowTarget = belowTarget,
                now = now,
            ),
        loud = firstLoudOfWindow,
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
    val arrow = direction.compactRouteEmojiLabel()
    val cause = error.message?.takeIf { it.isNotBlank() } ?: error::class.simpleName.orEmpty()
    return AlertDecision.Log(
        chatId = chatId,
        text = "$arrow ❌ $cause  ${formatHHmm(now)}",
        loud = false,
    )
}

private fun formatLogLine(
    direction: Direction,
    durationSeconds: Int,
    forecast: RouteForecastDecision?,
    belowTarget: Boolean,
    now: ZonedDateTime,
): String {
    val arrow = direction.compactRouteEmojiLabel()
    val status = if (belowTarget) "✅" else "⚠️"
    if (forecast == null) {
        return "$arrow ${durationSeconds.formatSampleDuration()} (forecast unavailable) $status ${formatHHmm(now)}"
    }
    return "$arrow ${durationSeconds.formatSampleDuration()} " +
        "(best ${forecast.estimatedMinimumDuration.ceilWholeSeconds().formatSampleDuration()}, " +
        "go-out ${forecast.dynamicTarget.ceilWholeSeconds().formatSampleDuration()}, " +
        "+${forecast.tolerance.ceilWholeSeconds().formatSampleDuration()}) $status ${formatHHmm(now)}"
}

// Locale.ROOT keeps Western digits even on Arabic/Persian/Hindi devices, so
// downstream tools that grep/regex log lines for HH:MM keep working.
private fun formatHHmm(now: ZonedDateTime): String = String.format(Locale.ROOT, "%02d:%02d", now.hour, now.minute)

/**
 * True iff [lastLoudAtEpochMillis] is on or after today's active window's
 * start instant. Used to fire only one *loud* message per direction per
 * window-day; subsequent samples below the dynamic go-out target downgrade
 * to silent logs.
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
    val window = windowFor(direction) ?: return true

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
