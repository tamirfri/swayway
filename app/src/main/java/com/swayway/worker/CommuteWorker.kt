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
import com.swayway.domain.RouteSample
import com.swayway.domain.toGoogleDurationOrNull
import com.swayway.security.SecretRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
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
        Log.d("CommuteWorker", "Worker started")

        val config = configRepository.configFlow.first()
        if (!config.isMonitoringEnabled) {
            Log.d("CommuteWorker", "Monitoring disabled, stopping.")
            return Result.success()
        }

        val secrets = secretRepository.getSecrets()
        val googleKey = secrets.googleRoutesApiKey
        val telegramToken = secrets.telegramBotToken

        if (googleKey.isNullOrBlank() || telegramToken.isNullOrBlank()) {
            Log.e("CommuteWorker", "Missing Google Routes API key or Telegram bot token")
            return Result.failure()
        }

        val home = config.homeLocation ?: return Result.failure()
        val work = config.workLocation ?: return Result.failure()

        try {
            val request =
                RoutesRequest(
                    origin = Waypoint(LocationContainer(LatLng(home.latitude, home.longitude))),
                    destination = Waypoint(LocationContainer(LatLng(work.latitude, work.longitude))),
                )
            val response = googleApi.computeRoutes(googleKey, request = request)
            val route = response.routes.firstOrNull()

            val duration = route?.duration // e.g. "1200s"
            Log.d("CommuteWorker", "Route duration: $duration")

            if (duration != null) {
                val durationSeconds = duration.toGoogleDurationOrNull()?.inWholeSeconds?.toInt()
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

                val chatId = config.telegramChatId
                val thresholdSeconds = config.alertThresholdMinutes * 60

                if (
                    !chatId.isNullOrBlank() &&
                    durationSeconds != null &&
                    durationSeconds <= thresholdSeconds
                ) {
                    val durationMinutes = durationSeconds / 60
                    val message = "Commute is now $durationMinutes minutes"
                    val response =
                        telegramApi.sendMessage(
                            url = telegramMethodUrl(telegramToken, "sendMessage"),
                            request = SendMessageRequest(chatId, message),
                        )

                    val messageResult = response.result
                    if (response.ok && messageResult != null) {
                        try {
                            telegramApi.pinChatMessage(
                                url = telegramMethodUrl(telegramToken, "pinChatMessage"),
                                chatId = chatId,
                                messageId = messageResult.message_id,
                                disableNotification = true,
                            )
                        } catch (e: Exception) {
                            Log.e("CommuteWorker", "Failed to pin message", e)
                        }
                    }
                }
            }

            // Schedule next check
            val nextDelay =
                sampler.calculateNextDelay(
                    routeDuration = duration?.toGoogleDurationOrNull(),
                    threshold = config.alertThresholdMinutes.minutes,
                )
            Log.d("CommuteWorker", "Scheduling next check in $nextDelay")

            val nextRequest =
                OneTimeWorkRequestBuilder<CommuteWorker>()
                    .setInitialDelay(nextDelay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                    .build()

            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                nextRequest,
            )

            return Result.success()
        } catch (e: Exception) {
            Log.e("CommuteWorker", "Error in worker", e)
            return Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "commute_check"
    }
}
