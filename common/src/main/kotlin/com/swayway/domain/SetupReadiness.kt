package com.swayway.domain

enum class SetupRequirement(
    val label: String,
) {
    GoogleRoutesKey("Add Google Routes key"),
    TelegramBotToken("Add Telegram bot token"),
    TelegramChatId("Add Telegram chat ID"),
    HomeAndWork("Set home and work places"),
}

fun AppConfig.missingSetupRequirements(secrets: Secrets): List<SetupRequirement> =
    buildList {
        if (secrets.googleRoutesApiKey.isNullOrBlank()) {
            add(SetupRequirement.GoogleRoutesKey)
        }
        if (secrets.telegramBotToken.isNullOrBlank()) {
            add(SetupRequirement.TelegramBotToken)
        }
        if (telegramChatId.isNullOrBlank()) {
            add(SetupRequirement.TelegramChatId)
        }
        if (!hasReadyDistinctPlaces()) {
            add(SetupRequirement.HomeAndWork)
        }
    }

fun AppConfig.hasReadyDistinctPlaces(): Boolean {
    val home = homeLocation
    val work = workLocation
    return home.isReadyPlace() &&
        work.isReadyPlace() &&
        home != null &&
        work != null &&
        (home.latitude != work.latitude || home.longitude != work.longitude)
}

fun Location?.isReadyPlace(): Boolean =
    this != null &&
        latitude in -90.0..90.0 &&
        longitude in -180.0..180.0 &&
        // Reject the (0,0) sentinel ConfigScreen produces when the user fills
        // a name before entering coordinates. A real commute is never to
        // Null Island, and accepting (0,0) lets half-filled places pass setup.
        !(latitude == 0.0 && longitude == 0.0) &&
        name.isNotBlank()
