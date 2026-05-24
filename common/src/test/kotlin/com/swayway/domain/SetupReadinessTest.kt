package com.swayway.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupReadinessTest {
    @Test
    fun missingSetupRequirementsDescribeNextSteps() {
        val readyConfig = AppConfig(
            homeLocation = Location(32.0, 34.0, "Home"),
            workLocation = Location(32.1, 34.1, "Work"),
            telegramChatId = "123456789",
        )
        val readySecrets = Secrets(
            googleRoutesApiKey = "routes-key",
            telegramBotToken = "telegram-token",
        )

        val testCases = listOf(
            TestCase(
                name = "nothing configured",
                config = AppConfig(),
                secrets = Secrets(),
                expected = listOf(
                    SetupRequirement.GoogleRoutesKey,
                    SetupRequirement.TelegramBotToken,
                    SetupRequirement.TelegramChatId,
                    SetupRequirement.HomeAndWork,
                ),
            ),
            TestCase(
                name = "missing Google key only",
                config = readyConfig,
                secrets = readySecrets.copy(googleRoutesApiKey = null),
                expected = listOf(SetupRequirement.GoogleRoutesKey),
            ),
            TestCase(
                name = "missing Telegram token only",
                config = readyConfig,
                secrets = readySecrets.copy(telegramBotToken = " "),
                expected = listOf(SetupRequirement.TelegramBotToken),
            ),
            TestCase(
                name = "missing chat id only",
                config = readyConfig.copy(telegramChatId = null),
                secrets = readySecrets,
                expected = listOf(SetupRequirement.TelegramChatId),
            ),
            TestCase(
                name = "missing valid places only",
                config = readyConfig.copy(workLocation = Location(32.1, 34.1, "")),
                secrets = readySecrets,
                expected = listOf(SetupRequirement.HomeAndWork),
            ),
            TestCase(
                name = "complete setup",
                config = readyConfig,
                secrets = readySecrets,
                expected = emptyList(),
            ),
        )

        testCases.forEach { testCase ->
            assertEquals(
                testCase.name,
                testCase.expected,
                testCase.config.missingSetupRequirements(testCase.secrets),
            )
        }
    }

    private data class TestCase(
        val name: String,
        val config: AppConfig,
        val secrets: Secrets,
        val expected: List<SetupRequirement>,
    )
}
