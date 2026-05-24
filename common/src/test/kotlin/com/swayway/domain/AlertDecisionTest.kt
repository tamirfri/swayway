package com.swayway.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AlertDecisionTest {
    private val configuredAt = 1_700_000_000_000L
    private val readyConfig =
        AppConfig(
            telegramChatId = "12345",
            alertThresholdMinutes = 30,
            alertCooldownMinutes = 30,
        )

    @Test
    fun missingChatIdIsNotConfigured() {
        assertEquals(
            AlertDecision.NotConfigured,
            readyConfig.copy(telegramChatId = null).alertDecision(durationSeconds = 600, nowEpochMillis = configuredAt),
        )
    }

    @Test
    fun missingDurationIsNotConfigured() {
        assertEquals(
            AlertDecision.NotConfigured,
            readyConfig.alertDecision(durationSeconds = null, nowEpochMillis = configuredAt),
        )
    }

    @Test
    fun durationAboveThresholdDoesNotAlert() {
        // 31 minutes > 30 threshold
        assertEquals(
            AlertDecision.AboveThreshold,
            readyConfig.alertDecision(durationSeconds = 31 * 60, nowEpochMillis = configuredAt),
        )
    }

    @Test
    fun durationAtOrBelowThresholdSendsAlert() {
        val decision = readyConfig.alertDecision(durationSeconds = 25 * 60, nowEpochMillis = configuredAt)
        assertEquals(AlertDecision.Send(durationMinutes = 25, chatId = "12345"), decision)
    }

    @Test
    fun cooldownSuppressesRepeats() {
        // Last alert was 10 minutes ago, cooldown is 30 → suppress.
        val cfg = readyConfig.copy(lastAlertAtEpochMillis = configuredAt - (10 * 60_000L))
        val decision = cfg.alertDecision(durationSeconds = 25 * 60, nowEpochMillis = configuredAt)
        assertIs<AlertDecision.Suppressed>(decision)
        assertEquals(10 * 60_000L, decision.sinceLastAlertMillis)
    }

    @Test
    fun cooldownExpiredSendsAgain() {
        // Last alert was 31 minutes ago, cooldown is 30 → send.
        val cfg = readyConfig.copy(lastAlertAtEpochMillis = configuredAt - (31 * 60_000L))
        val decision = cfg.alertDecision(durationSeconds = 25 * 60, nowEpochMillis = configuredAt)
        assertIs<AlertDecision.Send>(decision)
        assertEquals(25, decision.durationMinutes)
    }

    @Test
    fun cooldownBoundaryIsExclusive() {
        // Exactly 30 minutes ago: not suppressed (cooldown elapsed).
        val cfg = readyConfig.copy(lastAlertAtEpochMillis = configuredAt - (30 * 60_000L))
        val decision = cfg.alertDecision(durationSeconds = 25 * 60, nowEpochMillis = configuredAt)
        assertTrue(decision is AlertDecision.Send, "expected Send at exact cooldown boundary, got $decision")
    }
}
