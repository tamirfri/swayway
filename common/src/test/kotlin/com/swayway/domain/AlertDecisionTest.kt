package com.swayway.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AlertDecisionTest {
    private val zone: ZoneId = ZoneId.of("Asia/Jerusalem")
    private val configuredAt: ZonedDateTime =
        LocalDateTime.of(2026, 1, 5, 8, 30).atZone(zone) // Mon 08:30 — inside H→W window

    private val readyConfig =
        AppConfig(
            telegramChatId = "12345",
            // homeToWorkWindow = 08:00..11:00 by default; workToHomeWindow = 16:00..20:00
        )

    @Test
    fun missingChatIdSkips() {
        val decision =
            readyConfig.copy(telegramChatId = null).alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 600,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )
        assertEquals(AlertDecision.Skip, decision)
    }

    @Test
    fun missingDurationSkips() {
        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = null,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )
        assertEquals(AlertDecision.Skip, decision)
    }

    @Test
    fun belowDynamicTargetFirstTimeIsLoud() {
        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 25 * 60,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(decision.loud)
        assertEquals("12345", decision.chatId)
        assertTrue(decision.text.contains("25.0m"))
        assertTrue(decision.text.contains("best 25.0m"))
        assertTrue(decision.text.contains("go-out 30.0m"))
        assertTrue(decision.text.contains("+5.0m"))
        assertTrue(decision.text.contains("✅"))
        assertTrue(decision.text.contains(Direction.HomeToWork.compactRouteEmojiLabel()))
    }

    @Test
    fun logLineRoundsToOneDecimalMinute() {
        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 25 * 60 + 7,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )

        assertIs<AlertDecision.Log>(decision)
        assertTrue(decision.text.contains("25.1m"))
    }

    @Test
    fun belowDynamicTargetRepeatInSameWindowIsSilent() {
        // Loud alert was 5 minutes ago — same window-day → downgrade to silent.
        val priorLoudInstant = configuredAt.minusMinutes(5).toInstant().toEpochMilli()
        val state = WorkerState(lastLoudAtEpochMillis = priorLoudInstant)

        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 25 * 60,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
                workerState = state,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(!decision.loud, "expected silent on repeat below-target; got loud")
    }

    @Test
    fun belowDynamicTargetNextDayIsLoudAgain() {
        // Loud alert was yesterday — today's window-start has rolled past it.
        val yesterday = configuredAt.minusDays(1).toInstant().toEpochMilli()
        val state = WorkerState(lastLoudAtEpochMillis = yesterday)

        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 25 * 60,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
                workerState = state,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(decision.loud)
    }

    @Test
    fun aboveDynamicTargetLogsSilently() {
        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 35 * 60,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(!decision.loud)
        assertTrue(decision.text.contains("⚠️"))
    }

    @Test
    fun unavailableForecastLogsSilently() {
        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = 25 * 60,
                dynamicTargetSeconds = null,
                estimatedMinimumSeconds = null,
                toleranceSeconds = null,
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(!decision.loud)
        assertTrue(decision.text.contains("forecast unavailable"))
    }

    @ParameterizedTest(name = "[{index}] {0}min duration {1}target -> loud={2}")
    @CsvSource(
        // duration | dynamicTarget | loud-eligible
        "29, 30, true",
        "30, 30, true",
        "31, 30, false",
        "1, 30, true",
        "30, 1, false",
    )
    fun dynamicTargetBoundaryIsInclusive(
        durationMinutes: Int,
        targetMinutes: Int,
        expectedLoud: Boolean,
    ) {
        val decision =
            readyConfig.alertDecision(
                direction = Direction.HomeToWork,
                durationSeconds = durationMinutes * 60,
                dynamicTargetSeconds = targetMinutes * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        assertEquals(expectedLoud, decision.loud, "loud should follow dynamic target for first-of-window")
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun directionEmojiInMessage(direction: Direction) {
        val decision =
            readyConfig.alertDecision(
                direction = direction,
                durationSeconds = 25 * 60,
                dynamicTargetSeconds = 30 * 60,
                estimatedMinimumSeconds = 25 * 60,
                toleranceSeconds = 5 * 60,
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        val expectedArrow = direction.compactRouteEmojiLabel()
        assertTrue(
            decision.text.contains(expectedArrow),
            "expected $expectedArrow in '${decision.text}'",
        )
    }

    @Test
    fun errorLogIsSilent() {
        val decision =
            readyConfig.errorLog(
                direction = Direction.HomeToWork,
                error = RuntimeException("Routes API timeout"),
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(!decision.loud)
        assertTrue(decision.text.contains("❌"))
        assertTrue(decision.text.contains("Routes API timeout"))
    }

    @Test
    fun errorLogWithoutChatSkips() {
        val decision =
            readyConfig.copy(telegramChatId = null).errorLog(
                direction = Direction.HomeToWork,
                error = RuntimeException("nope"),
                now = configuredAt,
            )
        assertEquals(AlertDecision.Skip, decision)
    }

    @Test
    fun errorLogFallsBackToClassNameWhenMessageBlank() {
        val decision =
            readyConfig.errorLog(
                direction = Direction.HomeToWork,
                error = IllegalStateException(),
                now = configuredAt,
            )
        assertIs<AlertDecision.Log>(decision)
        assertTrue(decision.text.contains("IllegalStateException"))
    }

    @Test
    fun timestampAlwaysUsesWesternDigitsRegardlessOfDefaultLocale() {
        // Locale.ROOT in formatHHmm means downstream tools that
        // grep/parse log lines for HH:MM keep working even on phones set to
        // Arabic / Persian / Hindi locales. Briefly switch the JVM default
        // locale to Arabic so we'd see Eastern Arabic digits if we'd
        // forgotten the explicit Locale.
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-SA"))
            val decision =
                readyConfig.alertDecision(
                    direction = Direction.HomeToWork,
                    durationSeconds = 25 * 60,
                    dynamicTargetSeconds = 30 * 60,
                    estimatedMinimumSeconds = 25 * 60,
                    toleranceSeconds = 5 * 60,
                    now = configuredAt,
                )
            assertIs<AlertDecision.Log>(decision)
            // 08:30 in Western digits — Eastern Arabic would be ٠٨:٣٠.
            assertTrue(
                decision.text.contains("08:30"),
                "expected Western 08:30 in '${decision.text}'; locale-leaking format would produce ٠٨:٣٠",
            )
        } finally {
            Locale.setDefault(previous)
        }
    }
}
