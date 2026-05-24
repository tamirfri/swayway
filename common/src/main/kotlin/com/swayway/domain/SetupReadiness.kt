package com.swayway.domain

enum class SetupRequirement(val label: String) {
    GoogleRoutesKey("Add Google Routes key"),
    TelegramBotToken("Add Telegram bot token"),
    TelegramChatId("Add Telegram chat ID"),
    HomeAndWork("Set home and work places"),
}

fun AppConfig.missingSetupRequirements(secrets: Secrets): List<SetupRequirement> {
    return buildList {
        if (secrets.googleRoutesApiKey.isNullOrBlank()) {
            add(SetupRequirement.GoogleRoutesKey)
        }
        if (secrets.telegramBotToken.isNullOrBlank()) {
            add(SetupRequirement.TelegramBotToken)
        }
        if (telegramChatId.isNullOrBlank()) {
            add(SetupRequirement.TelegramChatId)
        }
        if (!homeLocation.isReadyPlace() || !workLocation.isReadyPlace()) {
            add(SetupRequirement.HomeAndWork)
        }
    }
}

fun Location?.isReadyPlace(): Boolean {
    return this != null &&
        latitude in -90.0..90.0 &&
        longitude in -180.0..180.0 &&
        name.isNotBlank()
}
