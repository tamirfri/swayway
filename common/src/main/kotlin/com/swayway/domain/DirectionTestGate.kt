package com.swayway.domain

/**
 * Pure pre-flight gate for [runDirectionTest]'s I/O-free checks. Extracted
 * so the seven outcome branches that don't need Routes API or Telegram can
 * be JVM-tested via a TDT matrix without spinning up fakes.
 *
 * Returns:
 *   - non-null [DirectionTestResult] -> the gate failed; caller surfaces it
 *     directly (MonitoringPaused / MissingLocation / LocationUnavailable /
 *     OutsideRadius / MissingSecrets)
 *   - null -> all gates passed; caller proceeds with the Routes API call
 *
 * Inputs are intentionally narrow: a snapshot of the user's config + a
 * resolved current location + the device's secrets. Live I/O happens in the
 * caller before this is invoked, so this function is total and synchronous.
 */
fun directionTestGate(
    cfg: AppConfig,
    direction: Direction,
    currentLocation: Coordinates?,
    googleRoutesKey: String?,
    telegramBotToken: String?,
): DirectionTestResult? {
    if (!cfg.isMonitoringEnabled) return DirectionTestResult.MonitoringPaused

    val origin =
        when (direction) {
            Direction.HomeToWork -> cfg.homeLocation
            Direction.WorkToHome -> cfg.workLocation
        }
    val destination =
        when (direction) {
            Direction.HomeToWork -> cfg.workLocation
            Direction.WorkToHome -> cfg.homeLocation
        }
    if (origin == null || destination == null) return DirectionTestResult.MissingLocation

    if (currentLocation == null) return DirectionTestResult.LocationUnavailable

    val withinRadius =
        isWithinRadius(
            currentLat = currentLocation.latitude,
            currentLon = currentLocation.longitude,
            originLat = origin.latitude,
            originLon = origin.longitude,
            radiusMeters = cfg.activationRadiusMeters,
        )
    if (!withinRadius) {
        val distance =
            haversineDistanceMeters(
                lat1 = currentLocation.latitude,
                lon1 = currentLocation.longitude,
                lat2 = origin.latitude,
                lon2 = origin.longitude,
            ).toInt()
        return DirectionTestResult.OutsideRadius(
            distanceMeters = distance,
            radiusMeters = cfg.activationRadiusMeters.toInt(),
            originName = origin.name.ifBlank { "origin" },
        )
    }

    if (googleRoutesKey.isNullOrBlank() ||
        telegramBotToken.isNullOrBlank() ||
        cfg.telegramChatId.isNullOrBlank()
    ) {
        return DirectionTestResult.MissingSecrets
    }

    return null
}
