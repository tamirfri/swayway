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
import com.swayway.api.google.RoutesRequest
import com.swayway.api.google.Waypoint
import com.swayway.api.telegram.SendMessageRequest
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.domain.AdaptiveSampler
import com.swayway.domain.AlertDecision
import com.swayway.domain.AppConfig
import com.swayway.domain.RouteSample
import com.swayway.domain.alertDecision
import com.swayway.domain.toGoogleDurationOrNull
import com.swayway.security.SecretRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class CommuteWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    private val secretRepository = SecretRepository(appContext)
    private val configRepository = ConfigRepository(appContext)
    private val routeHistoryRepository = RouteHistoryRepository(appContext)
    private val sampler = AdaptiveSampler()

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

        val duration: kotlin.time.Duration? =
            try {
                runRouteCheck(
                    config = config,
                    home = home,
                    work = work,
                    googleKey = googleKey,
                    telegramToken = telegramToken,
                )
            } catch (e: CancellationException) {
                // Honor coroutine cancellation — never schedule successor work
                // when WorkManager is tearing the worker down.
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Route check failed; rescheduling at maxDelay", e)
                null
            }

        // Always reschedule via AdaptiveSampler — even on failure — so a
        // transient outage doesn't kill the self-rescheduling chain. Result.retry()
        // would have used WorkManager's default backoff and bypassed the
        // configured min/max bounds.
        scheduleNextCheck(duration = duration, threshold = config.alertThresholdMinutes.minutes)
        return Result.success()
    }

    private suspend fun runRouteCheck(
        config: AppConfig,
        home: com.swayway.domain.Location,
        work: com.swayway.domain.Location,
        googleKey: String,
        telegramToken: String,
    ): Duration? {
        val request =
            RoutesRequest(
                origin = Waypoint(LocationContainer(LatLng(home.latitude, home.longitude))),
                destination = Waypoint(LocationContainer(LatLng(work.latitude, work.longitude))),
            )
        val response = googleApi.computeRoutes(googleKey, request = request)
        val route = response.routes.firstOrNull()
        val durationString = route?.duration // e.g. "1200s"
        Log.d(TAG, "Route duration: $durationString")
        val parsedDuration = durationString?.toGoogleDurationOrNull()

        if (durationString != null) {
            val durationSeconds = parsedDuration?.inWholeSeconds?.toInt()
            val staticDurationSeconds =
                route.staticDuration
                    ?.toGoogleDurationOrNull()
                    ?.inWholeSeconds
                    ?.toInt()
            if (durationSeconds != null) {
                routeHistoryRepository.addSample(
                    RouteSample(
                        timestamp = System.currentTimeMillis(),
                        durationSeconds = durationSeconds,
                        staticDurationSeconds = staticDurationSeconds,
                        distanceMeters = route.distanceMeters,
                        originName = home.name,
                        destinationName = work.name,
                    ),
                )
            }

            maybeSendAlert(
                config = config,
                durationSeconds = durationSeconds,
                telegramToken = telegramToken,
            )
        }

        return parsedDuration
    }

    private suspend fun maybeSendAlert(
        config: AppConfig,
        durationSeconds: Int?,
        telegramToken: String,
    ) {
        val now = System.currentTimeMillis()
        val decision = config.alertDecision(durationSeconds = durationSeconds, nowEpochMillis = now)
        when (decision) {
            is AlertDecision.NotConfigured, AlertDecision.AboveThreshold -> {
                return
            }

            is AlertDecision.Suppressed -> {
                Log.d(TAG, "Within cooldown (${decision.sinceLastAlertMillis} ms since last); skipping alert")
                return
            }

            is AlertDecision.Send -> {
                sendAndPin(decision = decision, config = config, now = now, telegramToken = telegramToken)
            }
        }
    }

    private suspend fun sendAndPin(
        decision: AlertDecision.Send,
        config: AppConfig,
        now: Long,
        telegramToken: String,
    ) {
        val message = "Commute is now ${decision.durationMinutes} minutes"
        val response =
            telegramApi.sendMessage(
                url = telegramMethodUrl(telegramToken, "sendMessage"),
                request = SendMessageRequest(decision.chatId, message),
            )

        val messageResult = response.result
        if (response.ok && messageResult != null) {
            configRepository.updateConfig(config.copy(lastAlertAtEpochMillis = now))
            try {
                telegramApi.pinChatMessage(
                    url = telegramMethodUrl(telegramToken, "pinChatMessage"),
                    chatId = decision.chatId,
                    messageId = messageResult.message_id,
                    disableNotification = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to pin message", e)
            }
        }
    }

    private fun scheduleNextCheck(
        duration: Duration?,
        threshold: Duration,
    ) {
        val nextDelay = sampler.calculateNextDelay(routeDuration = duration, threshold = threshold)
        Log.d(TAG, "Scheduling next check in $nextDelay")

        val nextRequest =
            OneTimeWorkRequestBuilder<CommuteWorker>()
                .setInitialDelay(nextDelay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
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
    }
}
