package com.swayway.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.swayway.api.factory.ApiClientFactory
import com.swayway.api.google.LatLng
import com.swayway.api.google.LocationContainer
import com.swayway.api.google.Waypoint
import com.swayway.api.google.trafficAwareDrivingRoutesRequest
import com.swayway.api.telegram.SendMessageRequest
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.data.ConfigRepository
import com.swayway.data.WorkerStateRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.domain.AlertDecision
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.MIN_CHECK_INTERVAL_MINUTES
import com.swayway.domain.RouteForecastDecision
import com.swayway.domain.RouteForecastDeparture
import com.swayway.domain.RouteForecastSample
import com.swayway.domain.RouteForecastSamplePoint
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import com.swayway.domain.activeDirection
import com.swayway.domain.activeWindowEnd
import com.swayway.domain.alertDecision
import com.swayway.domain.errorLog
import com.swayway.domain.haversineDistanceMeters
import com.swayway.domain.isWithinRadius
import com.swayway.domain.minutesUntilNextWindow
import com.swayway.domain.routeForecastDecision
import com.swayway.domain.routeForecastDepartures
import com.swayway.domain.routeForecastRefinementDeparture
import com.swayway.domain.toGoogleDurationOrNull
import com.swayway.location.FusedLocationProviderImpl
import com.swayway.security.SecretRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class CommuteWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    private val secretRepository = SecretRepository(appContext)
    private val configRepository = ConfigRepository(appContext)
    private val workerStateRepository = WorkerStateRepository(appContext)
    private val routeHistoryRepository = RouteHistoryRepository(appContext)
    private val locationProvider = FusedLocationProviderImpl(appContext)

    private val googleApi = ApiClientFactory.createGoogleRoutesApi()
    private val telegramApi = ApiClientFactory.createTelegramApi()

    override suspend fun doWork(): Result {
        Log.d(TAG, "Worker started")

        val config = configRepository.configFlow.first()
        if (!config.isMonitoringEnabled) {
            Log.d(TAG, "Monitoring disabled, stopping.")
            return Result.success()
        }

        val secrets = secretRepository.getSecrets()
        val googleKey = secrets.googleRoutesApiKey
        val telegramToken = secrets.telegramBotToken

        if (googleKey.isNullOrBlank() || telegramToken.isNullOrBlank()) {
            Log.e(TAG, "Missing Google Routes API key or Telegram bot token")
            return Result.failure()
        }

        val home = config.homeLocation ?: return Result.failure()
        val work = config.workLocation ?: return Result.failure()

        // Watch-window gate: if the current local time isn't inside any
        // configured window, skip the Routes call and reschedule to the
        // next window's start. The user pays no API quota outside windows.
        val now = ZonedDateTime.now()
        val direction = config.activeDirection(now)
        if (direction == null) {
            scheduleAtNextWindowStart(config, now)
            return Result.success()
        }
        val windowEnd =
            config.activeWindowEnd(now) ?: run {
                scheduleAtNextWindowStart(config, now)
                return Result.success()
            }

        // Activation-radius gate: AND of "inside watch window" + "near the
        // active direction's origin". Replaces the previous system-level
        // geofence registration. Outside the radius, skip the Routes call
        // and try again at the upper check interval.
        val origin =
            when (direction) {
                Direction.HomeToWork -> home
                Direction.WorkToHome -> work
            }
        val current = locationProvider.current()
        if (current == null) {
            Log.w(TAG, "Location unavailable; rescheduling at upper check interval")
            scheduleAtCheckInterval(config)
            return Result.success()
        }
        if (!isWithinRadius(
                currentLat = current.latitude,
                currentLon = current.longitude,
                originLat = origin.latitude,
                originLon = origin.longitude,
                radiusMeters = config.activationRadiusMeters,
            )
        ) {
            val distance =
                haversineDistanceMeters(
                    current.latitude,
                    current.longitude,
                    origin.latitude,
                    origin.longitude,
                ).toInt()
            Log.d(
                TAG,
                "Outside activation radius for ${direction.name}: ${distance}m > " +
                    "${config.activationRadiusMeters.toInt()}m; rescheduling at upper check interval",
            )
            scheduleAtCheckInterval(config)
            return Result.success()
        }

        val forecastDecision: RouteForecastDecision? =
            try {
                runRouteCheck(
                    config = config,
                    direction = direction,
                    home = home,
                    work = work,
                    googleKey = googleKey,
                    telegramToken = telegramToken,
                    now = now,
                    windowEnd = windowEnd,
                )
            } catch (e: CancellationException) {
                // Honor coroutine cancellation — never schedule successor work
                // when WorkManager is tearing the worker down.
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Route check failed; rescheduling at maxDelay", e)
                // Telegram is the canonical observability stream — silent
                // failures would leave the user with logcat as the only
                // signal. Send a silent error log instead.
                sendLog(
                    decision = config.errorLog(direction = direction, error = e, now = now),
                    nowEpochMillis = now.toInstant().toEpochMilli(),
                    telegramToken = telegramToken,
                )
                null
            }

        // Keep the adaptive cadence shape: when the live duration is above
        // the dynamic go-out target, check again around when that gap could
        // disappear. Missing forecast data backs off to Max Check Interval.
        scheduleNextCheck(
            config = config,
            delay = forecastDecision?.nextDelay ?: config.maxCheckDelay(),
        )
        return Result.success()
    }

    private suspend fun runRouteCheck(
        config: AppConfig,
        direction: Direction,
        home: com.swayway.domain.Location,
        work: com.swayway.domain.Location,
        googleKey: String,
        telegramToken: String,
        now: ZonedDateTime,
        windowEnd: ZonedDateTime,
    ): RouteForecastDecision? {
        // Origin/destination flip based on the active direction. The brief
        // mentions both directions; we previously only ever queried H→W.
        val (origin, destination) =
            when (direction) {
                Direction.HomeToWork -> home to work
                Direction.WorkToHome -> work to home
            }
        val departures = routeForecastDepartures(now = now, windowEnd = windowEnd)
        val expectedForecastPoints =
            departures
                .filter { it.point != RouteForecastSamplePoint.LiveNow }
                .mapTo(mutableSetOf()) { it.point }
        val liveDeparture = departures.single { it.point == RouteForecastSamplePoint.LiveNow }
        val liveCheck =
            fetchRouteSample(
                googleKey = googleKey,
                origin = origin,
                destination = destination,
                departureTime = liveDeparture.departureTime,
            )
        Log.d(TAG, "Route ${direction.name} live duration: ${liveCheck.durationString}")

        val forecastSamples =
            mutableListOf(
                RouteForecastSample(
                    point = RouteForecastSamplePoint.LiveNow,
                    duration = liveCheck.parsedDuration,
                ),
            )

        if (liveCheck.durationSeconds != null) {
            archiveRouteSample(
                check = liveCheck,
                timestamp = System.currentTimeMillis(),
                origin = origin,
                destination = destination,
                triggerSource = TriggerSource.Interval,
                direction = direction,
            )
        }
        if (liveCheck.parsedDuration == null) return null

        departures
            .filter { it.point != RouteForecastSamplePoint.LiveNow }
            .forEach { departure ->
                fetchAndArchiveForecastSample(
                    googleKey = googleKey,
                    origin = origin,
                    destination = destination,
                    direction = direction,
                    departure = departure,
                )?.let { sample -> forecastSamples += sample }
            }

        val refinementDeparture =
            routeForecastRefinementDeparture(
                now = now,
                windowEnd = windowEnd,
                samples = forecastSamples,
            )
        if (refinementDeparture != null) {
            expectedForecastPoints += refinementDeparture.point
        }

        refinementDeparture?.let { departure ->
            fetchAndArchiveForecastSample(
                googleKey = googleKey,
                origin = origin,
                destination = destination,
                direction = direction,
                departure = departure,
            )?.let { sample -> forecastSamples += sample }
        }

        val successfulForecastPoints =
            forecastSamples
                .filter { it.point != RouteForecastSamplePoint.LiveNow && it.duration != null }
                .mapTo(mutableSetOf()) { it.point }
        val scanComplete = expectedForecastPoints.all { it in successfulForecastPoints }

        val forecastDecision =
            routeForecastDecision(
                samples = forecastSamples,
                maxDelay = config.maxCheckDelay(),
                scanComplete = scanComplete,
            )

        if (liveCheck.durationSeconds != null) {
            // Read fresh worker state for the loud-once gate. Reading right
            // before the decision (rather than at doWork() start) avoids any
            // window where two ticks both think they're "first of window".
            val workerState = workerStateRepository.stateFlow.first()
            sendLog(
                decision =
                    config.alertDecision(
                        direction = direction,
                        durationSeconds = liveCheck.durationSeconds,
                        dynamicTargetSeconds = forecastDecision?.dynamicTarget?.ceilWholeSeconds(),
                        estimatedMinimumSeconds = forecastDecision?.estimatedMinimumDuration?.ceilWholeSeconds(),
                        toleranceSeconds = forecastDecision?.tolerance?.ceilWholeSeconds(),
                        now = now,
                        workerState = workerState,
                    ),
                nowEpochMillis = now.toInstant().toEpochMilli(),
                telegramToken = telegramToken,
            )
        }

        return forecastDecision
    }

    private suspend fun fetchAndArchiveForecastSample(
        googleKey: String,
        origin: com.swayway.domain.Location,
        destination: com.swayway.domain.Location,
        direction: Direction,
        departure: RouteForecastDeparture,
    ): RouteForecastSample? {
        val requestedDeparture = departure.departureTime ?: return null
        val forecastCheck =
            try {
                fetchRouteSample(
                    googleKey = googleKey,
                    origin = origin,
                    destination = destination,
                    departureTime = requestedDeparture,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Forecast route check failed for ${departure.point}", e)
                return null
            }

        Log.d(TAG, "Route ${direction.name} ${departure.point} duration: ${forecastCheck.durationString}")
        archiveRouteSample(
            check = forecastCheck,
            timestamp = requestedDeparture.toEpochMilli(),
            origin = origin,
            destination = destination,
            triggerSource = TriggerSource.Forecast,
            direction = direction,
        )
        return RouteForecastSample(
            point = departure.point,
            duration = forecastCheck.parsedDuration,
        )
    }

    private suspend fun fetchRouteSample(
        googleKey: String,
        origin: com.swayway.domain.Location,
        destination: com.swayway.domain.Location,
        departureTime: Instant?,
    ): RouteCheckSample {
        val request =
            trafficAwareDrivingRoutesRequest(
                origin = Waypoint(LocationContainer(LatLng(origin.latitude, origin.longitude))),
                destination = Waypoint(LocationContainer(LatLng(destination.latitude, destination.longitude))),
                departureTime = departureTime?.toString(),
            )
        val response = googleApi.computeRoutes(googleKey, request = request)
        val route = response.routes.firstOrNull()
        val durationString = route?.duration
        val parsedDuration = durationString?.toGoogleDurationOrNull()
        val staticDurationSeconds =
            route
                ?.staticDuration
                ?.toGoogleDurationOrNull()
                ?.inWholeSeconds
                ?.toInt()
        return RouteCheckSample(
            durationString = durationString,
            parsedDuration = parsedDuration,
            durationSeconds = parsedDuration?.inWholeSeconds?.toInt(),
            staticDurationSeconds = staticDurationSeconds,
            distanceMeters = route?.distanceMeters,
        )
    }

    private suspend fun archiveRouteSample(
        check: RouteCheckSample,
        timestamp: Long,
        origin: com.swayway.domain.Location,
        destination: com.swayway.domain.Location,
        triggerSource: TriggerSource,
        direction: Direction,
    ) {
        val durationSeconds = check.durationSeconds ?: return
        routeHistoryRepository.addSample(
            RouteSample(
                timestamp = timestamp,
                durationSeconds = durationSeconds,
                staticDurationSeconds = check.staticDurationSeconds,
                distanceMeters = check.distanceMeters,
                originName = origin.name,
                destinationName = destination.name,
                triggerSource = triggerSource,
                direction = direction,
            ),
        )
    }

    /**
     * Dispatch one [AlertDecision] to Telegram. The Telegram chat is the
     * user's log stream: every check produces a message, loud or silent.
     * Repeated ✅ logs remain silent after the first loud one in a window.
     *
     * Errors talking to Telegram are logged but never thrown — the worker
     * has already done its primary job (Routes call + Room write); failing
     * to deliver the log shouldn't crash the chain.
     */
    private suspend fun sendLog(
        decision: AlertDecision,
        nowEpochMillis: Long,
        telegramToken: String,
    ) {
        if (decision !is AlertDecision.Log) return

        val response =
            try {
                telegramApi.sendMessage(
                    url = telegramMethodUrl(telegramToken, "sendMessage"),
                    request =
                        SendMessageRequest(
                            chat_id = decision.chatId,
                            text = decision.text,
                            disable_notification = !decision.loud,
                        ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send Telegram log message", e)
                return
            }

        val messageResult = response.result
        if (!response.ok || messageResult == null) {
            Log.w(TAG, "Telegram sendMessage returned not-ok: ${response.description}")
            return
        }

        if (decision.loud) {
            workerStateRepository.update { current ->
                current.copy(lastLoudAtEpochMillis = nowEpochMillis)
            }
        }
    }

    private fun scheduleNextCheck(
        config: AppConfig,
        delay: Duration,
    ) {
        Log.d(TAG, "Scheduling next check in $delay")

        val nextRequest =
            OneTimeWorkRequestBuilder<CommuteWorker>()
                .setInitialDelay(delay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build()

        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            nextRequest,
        )
    }

    /**
     * Inside the watch window but outside the activation radius (or location
     * unavailable). Reschedule at the user-configured upper check interval —
     * the same knob that bounds organic check cadence — instead of the
     * window-start cadence used when off-day or off-hours.
     */
    private fun scheduleAtCheckInterval(config: AppConfig) {
        val minutes = config.checkIntervalMinutes.toLong().coerceAtLeast(1)
        val nextRequest =
            OneTimeWorkRequestBuilder<CommuteWorker>()
                .setInitialDelay(minutes, TimeUnit.MINUTES)
                .build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            nextRequest,
        )
    }

    /**
     * Out-of-window: schedule the next wakeup at the next window's start
     * minute, capped at 24h. Cap protects against pathological configs (no
     * weekdays for the next month — shouldn't happen, but the cap means the
     * worker will at least re-check daily and pick up config changes).
     */
    private fun scheduleAtNextWindowStart(
        config: AppConfig,
        now: ZonedDateTime,
    ) {
        val minutesUntil = config.minutesUntilNextWindow(now)
        if (minutesUntil == null) {
            Log.d(TAG, "No watch windows configured; not scheduling.")
            return
        }
        val cappedMinutes = minutesUntil.coerceAtMost(MAX_OUT_OF_WINDOW_DELAY_MINUTES)
        Log.d(TAG, "Out of window; sleeping $cappedMinutes min until next window (raw=$minutesUntil).")

        val nextRequest =
            OneTimeWorkRequestBuilder<CommuteWorker>()
                .setInitialDelay(cappedMinutes, TimeUnit.MINUTES)
                .build()

        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            nextRequest,
        )
    }

    companion object {
        private const val TAG = "CommuteWorker"
        const val UNIQUE_WORK_NAME = "commute_check"

        // Cap reschedule delay at 24h so config changes get picked up at
        // least daily even if windows are far away or misconfigured.
        private const val MAX_OUT_OF_WINDOW_DELAY_MINUTES = 24L * 60L
    }
}

private data class RouteCheckSample(
    val durationString: String?,
    val parsedDuration: Duration?,
    val durationSeconds: Int?,
    val staticDurationSeconds: Int?,
    val distanceMeters: Int?,
)

private fun AppConfig.maxCheckDelay(): Duration = checkIntervalMinutes.coerceAtLeast(MIN_CHECK_INTERVAL_MINUTES).minutes

private fun Duration.ceilWholeSeconds(): Int =
    ((inWholeMilliseconds + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()

private const val MILLIS_PER_SECOND = 1_000L
