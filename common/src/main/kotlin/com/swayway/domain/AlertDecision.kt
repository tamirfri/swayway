package com.swayway.domain

/**
 * Outcome of evaluating whether the worker should fire a Telegram alert for the
 * just-sampled commute duration. Modeled as a sealed type so call sites can
 * distinguish "no alert wanted" (e.g. above threshold, no chat configured)
 * from "wanted but suppressed" (within cooldown) without re-deriving from
 * fields. Keeping the decision pure lets it live in :common with simple JVM
 * tests rather than instrumented worker tests.
 */
sealed interface AlertDecision {
    data object NotConfigured : AlertDecision

    data object AboveThreshold : AlertDecision

    data class Suppressed(
        val sinceLastAlertMillis: Long,
    ) : AlertDecision

    data class Send(
        val durationMinutes: Int,
        val chatId: String,
    ) : AlertDecision
}

fun AppConfig.alertDecision(
    durationSeconds: Int?,
    nowEpochMillis: Long,
): AlertDecision {
    val chatId = telegramChatId
    if (chatId.isNullOrBlank() || durationSeconds == null) return AlertDecision.NotConfigured
    val thresholdSeconds = alertThresholdMinutes * 60
    if (durationSeconds > thresholdSeconds) return AlertDecision.AboveThreshold

    val cooldownMillis = alertCooldownMinutes.toLong() * 60_000L
    val sinceLast = lastAlertAtEpochMillis?.let { nowEpochMillis - it }
    if (sinceLast != null && sinceLast < cooldownMillis) {
        return AlertDecision.Suppressed(sinceLastAlertMillis = sinceLast)
    }

    return AlertDecision.Send(durationMinutes = durationSeconds / 60, chatId = chatId)
}
