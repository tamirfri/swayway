package com.swayway.domain

/**
 * Outcome of a manual one-shot test run from the Settings screen. Exhaustive
 * sealed type so the UI's `when` over results is the same shape as the
 * worker's gate logic, just surfaced to the user verbatim.
 *
 * Failure variants carry only the data needed to render a self-describing
 * error in the inline status line — no exception types leak through, so the
 * UI doesn't take a dependency on the route-check internals.
 */
sealed interface DirectionTestResult {
    /** Monitoring is paused — the worker doesn't run, so we don't either. */
    data object MonitoringPaused : DirectionTestResult

    /** Required home/work location isn't configured for this direction. */
    data object MissingLocation : DirectionTestResult

    /** Location permission isn't granted, or no fix could be acquired. */
    data object LocationUnavailable : DirectionTestResult

    /**
     * Device is outside the activation radius of this direction's origin.
     * Carries actual distance + configured radius so the message is concrete.
     */
    data class OutsideRadius(
        val distanceMeters: Int,
        val radiusMeters: Int,
        val originName: String,
    ) : DirectionTestResult

    /** Google Routes API key or Telegram bot token isn't configured. */
    data object MissingSecrets : DirectionTestResult

    /** Routes API call failed; carries the cause so the UI can show it. */
    data class RouteFailure(
        val cause: String,
    ) : DirectionTestResult

    /** Successful test run; the route duration the API returned. */
    data class Success(
        val durationMinutes: Int,
    ) : DirectionTestResult
}
