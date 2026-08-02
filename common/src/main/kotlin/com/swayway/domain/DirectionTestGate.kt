package com.swayway.domain

/** Returns the first direction-test pre-flight failure, or null when I/O may proceed. */
fun directionTestGate(
    cfg: AppConfig,
    direction: Direction,
    currentLocation: Coordinates?,
    googleRoutesKey: String?,
    telegramBotToken: String?,
): DirectionTestResult? {
    if (!cfg.isMonitoringEnabled) return DirectionTestResult.MonitoringPaused

    val route = cfg.commuteRoute(direction) ?: return DirectionTestResult.MissingLocation

    if (currentLocation == null) return DirectionTestResult.LocationUnavailable

    val isInsideActivationRadius =
        isWithinRadius(
            currentLat = currentLocation.latitude,
            currentLon = currentLocation.longitude,
            originLat = route.origin.latitude,
            originLon = route.origin.longitude,
            radiusMeters = cfg.activationRadiusMeters,
        )
    if (!isInsideActivationRadius) {
        val distance =
            haversineDistanceMeters(
                lat1 = currentLocation.latitude,
                lon1 = currentLocation.longitude,
                lat2 = route.origin.latitude,
                lon2 = route.origin.longitude,
            ).toInt()
        return DirectionTestResult.OutsideRadius(
            distanceMeters = distance,
            radiusMeters = cfg.activationRadiusMeters.toInt(),
            originName = route.origin.name.ifBlank { "origin" },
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
