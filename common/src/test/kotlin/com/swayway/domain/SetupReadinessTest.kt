package com.swayway.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SetupReadinessTest {
    private val readyConfig =
        AppConfig(
            homeLocation = Location(32.0, 34.0, "Home"),
            workLocation = Location(32.1, 34.1, "Work"),
            telegramChatId = "123456789",
        )
    private val readySecrets =
        Secrets(
            googleRoutesApiKey = "routes-key",
            telegramBotToken = "telegram-token",
        )

    @Test
    fun nothingConfiguredListsEveryRequirement() {
        assertEquals(
            listOf(
                SetupRequirement.GoogleRoutesKey,
                SetupRequirement.TelegramBotToken,
                SetupRequirement.TelegramChatId,
                SetupRequirement.HomeAndWork,
            ),
            AppConfig().missingSetupRequirements(Secrets()),
        )
    }

    @Test
    fun missingGoogleKeyOnly() {
        assertEquals(
            listOf(SetupRequirement.GoogleRoutesKey),
            readyConfig.missingSetupRequirements(readySecrets.copy(googleRoutesApiKey = null)),
        )
    }

    @Test
    fun missingTelegramTokenOnlyTreatsBlankAsMissing() {
        assertEquals(
            listOf(SetupRequirement.TelegramBotToken),
            readyConfig.missingSetupRequirements(readySecrets.copy(telegramBotToken = " ")),
        )
    }

    @Test
    fun missingChatIdOnly() {
        assertEquals(
            listOf(SetupRequirement.TelegramChatId),
            readyConfig.copy(telegramChatId = null).missingSetupRequirements(readySecrets),
        )
    }

    @Test
    fun missingValidPlacesOnly() {
        assertEquals(
            listOf(SetupRequirement.HomeAndWork),
            readyConfig
                .copy(workLocation = Location(32.1, 34.1, ""))
                .missingSetupRequirements(readySecrets),
        )
    }

    @Test
    fun completeSetupHasNoMissingRequirements() {
        assertEquals(emptyList(), readyConfig.missingSetupRequirements(readySecrets))
    }

    @Test
    fun nullIslandCoordinatesAreRejectedAsHalfFilled() {
        assertEquals(
            listOf(SetupRequirement.HomeAndWork),
            readyConfig
                .copy(workLocation = Location(0.0, 0.0, "Work"))
                .missingSetupRequirements(readySecrets),
        )
    }

    @Test
    fun duplicateHomeAndWorkCoordinatesAreRejected() {
        assertEquals(
            listOf(SetupRequirement.HomeAndWork),
            readyConfig
                .copy(workLocation = Location(32.0, 34.0, "Work"))
                .missingSetupRequirements(readySecrets),
        )
    }
}
