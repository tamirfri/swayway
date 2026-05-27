package com.swayway.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swayway.api.factory.ApiClientFactory
import com.swayway.api.google.LatLng
import com.swayway.api.google.LocationContainer
import com.swayway.api.google.Waypoint
import com.swayway.api.google.trafficAwareDrivingRoutesRequest
import com.swayway.api.telegram.SendMessageRequest
import com.swayway.api.telegram.firstPrivateChatId
import com.swayway.api.telegram.telegramBotChatUrl
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.DirectionTestResult
import com.swayway.domain.History
import com.swayway.domain.LocationProvider
import com.swayway.domain.LocationTarget
import com.swayway.domain.PlaceNameResolver
import com.swayway.domain.RouteSample
import com.swayway.domain.Secrets
import com.swayway.domain.SharedLocation
import com.swayway.domain.ShortLinkExpander
import com.swayway.domain.TriggerSource
import com.swayway.domain.compactRouteEmojiLabel
import com.swayway.domain.defaultShortLinkExpander
import com.swayway.domain.directionTestGate
import com.swayway.domain.formatSampleDuration
import com.swayway.domain.resolveSharedLocation
import com.swayway.domain.toGoogleDurationOrNull
import com.swayway.security.SecretRepository
import com.swayway.worker.CommuteWorkScheduler
import com.swayway.worker.syncCommuteWorkTo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Holds the not-yet-applied output of a Google Maps share. UI shows a
 * confirmation card while non-null; dismissed or applied -> back to null.
 *
 * `name` may be present when the shared link points at a Maps "place"
 * page (e.g. "Ha-Tirosh St 4, Rishon LeZion") — we extract it from the
 * URL path so the user doesn't have to re-type it. Null for bare
 * coordinate shares and dropped pins.
 */
sealed interface PendingLocation {
    data class Resolved(
        val latLng: LatLng,
        val name: String?,
        val sourceText: String,
    ) : PendingLocation

    data class Unparseable(
        val sourceText: String,
    ) : PendingLocation
}

sealed interface PasteStatus {
    data object Idle : PasteStatus

    data class InFlight(
        val target: LocationTarget,
    ) : PasteStatus

    data class Failure(
        val target: LocationTarget,
        val sourceText: String,
    ) : PasteStatus

    data class Success(
        val target: LocationTarget,
        val latLng: LatLng,
        val name: String?,
    ) : PasteStatus
}

/**
 * UI state for the chat-ID discovery flow. Idle until the user taps
 * Discover; then in-flight while we call getUpdates; then one of the
 * three terminal states until the user dismisses or retries.
 */
sealed interface ChatIdDiscovery {
    data object Idle : ChatIdDiscovery

    data object InFlight : ChatIdDiscovery

    data class Success(
        val chatId: String,
    ) : ChatIdDiscovery

    data class Failure(
        val message: String,
    ) : ChatIdDiscovery
}

sealed interface TelegramChatOpen {
    data object Idle : TelegramChatOpen

    data object InFlight : TelegramChatOpen

    data class Failure(
        val message: String,
    ) : TelegramChatOpen
}

/**
 * Per-direction status for a manual test run from Settings. Idle while no
 * test is pending; InFlight while the route check is running; Completed
 * carries the terminal [DirectionTestResult] (success or any failure
 * variant) until the user dismisses or runs another test.
 */
sealed interface TestStatus {
    data object Idle : TestStatus

    data object InFlight : TestStatus

    data class Completed(
        val result: DirectionTestResult,
    ) : TestStatus
}

class AppViewModel(
    private val configRepository: ConfigRepository,
    private val secretRepository: SecretRepository,
    private val routeHistoryRepository: RouteHistoryRepository,
    private val locationProvider: LocationProvider,
    private val commuteWorkScheduler: CommuteWorkScheduler = CommuteWorkScheduler.Noop,
    private val shortLinkExpander: ShortLinkExpander = defaultShortLinkExpander(),
    private val placeNameResolver: PlaceNameResolver = PlaceNameResolver { null },
) : ViewModel() {
    init {
        configRepository.configFlow
            .syncCommuteWorkTo(commuteWorkScheduler)
            .launchIn(viewModelScope)
    }

    val config: StateFlow<AppConfig> =
        configRepository.configFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppConfig())

    // Decryption (Keystore + Cipher.doFinal) runs on IO so the UI thread never
    // blocks on it; the resulting Secrets value is republished on Main.
    val secrets: StateFlow<Secrets> =
        secretRepository.secretsFlow
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Secrets())

    val history: StateFlow<History> =
        routeHistoryRepository.historyFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), History())

    // Drives the global confirmation card at the top of ConfigScreen for
    // Sharesheet input, where the target is unknown until the user chooses.
    private val _pendingLocation = MutableStateFlow<PendingLocation?>(null)
    val pendingLocation: StateFlow<PendingLocation?> = _pendingLocation.asStateFlow()

    private val _pasteStatus = MutableStateFlow<PasteStatus>(PasteStatus.Idle)
    val pasteStatus: StateFlow<PasteStatus> = _pasteStatus.asStateFlow()

    private val _chatIdDiscovery = MutableStateFlow<ChatIdDiscovery>(ChatIdDiscovery.Idle)
    val chatIdDiscovery: StateFlow<ChatIdDiscovery> = _chatIdDiscovery.asStateFlow()

    private val _telegramChatOpen = MutableStateFlow<TelegramChatOpen>(TelegramChatOpen.Idle)
    val telegramChatOpen: StateFlow<TelegramChatOpen> = _telegramChatOpen.asStateFlow()

    // Per-direction test status — keyed so each button maintains its own
    // Idle/InFlight/Completed independently. Buttons disable on InFlight to
    // prevent double-tap quota burn against the Routes API.
    private val _testStatus = MutableStateFlow<Map<Direction, TestStatus>>(emptyMap())
    val testStatus: StateFlow<Map<Direction, TestStatus>> = _testStatus.asStateFlow()

    fun updateConfig(newConfig: AppConfig) {
        viewModelScope.launch {
            configRepository.updateConfig(newConfig)
        }
    }

    /**
     * Handle text shared into SwayWay from outside the screen (Google Maps'
     * Sharesheet → MainActivity intent filter). The share path doesn't know
     * which slot the user intends, so the result lands on the global
     * `pendingLocation` card with a Home/Work picker.
     */
    fun receiveSharedText(text: String) {
        viewModelScope.launch {
            val resolved = resolveText(text)
            _pendingLocation.value =
                if (resolved != null) {
                    PendingLocation.Resolved(
                        latLng = resolved.latLng,
                        name = resolved.name,
                        sourceText = text,
                    )
                } else {
                    PendingLocation.Unparseable(sourceText = text)
                }
        }
    }

    fun receivePastedTextFor(
        text: String,
        target: LocationTarget,
    ) {
        val source = text.trim()
        if (source.isBlank()) return
        viewModelScope.launch {
            _pasteStatus.value = PasteStatus.InFlight(target)
            val resolved = resolveText(source)
            if (resolved != null) {
                _pasteStatus.value =
                    PasteStatus.Success(
                        target = target,
                        latLng = resolved.latLng,
                        name = resolved.name,
                    )
            } else {
                _pasteStatus.value = PasteStatus.Failure(target = target, sourceText = source)
            }
        }
    }

    fun dismissPasteStatus() {
        _pasteStatus.value = PasteStatus.Idle
    }

    private suspend fun resolveText(text: String): SharedLocation? =
        withContext(Dispatchers.IO) {
            resolveSharedLocation(text, shortLinkExpander, placeNameResolver)
        }

    fun dismissPendingLocation() {
        _pendingLocation.value = null
    }

    /**
     * Calls Telegram getUpdates with the user's saved bot token to find
     * their private chat ID. The user must have sent /start to the bot
     * first; if no private-chat update exists in the bot's update queue,
     * we surface a Failure with a hint to re-tap /start. On success, we
     * write the chat ID into AppConfig directly so the user doesn't have
     * to copy-paste it.
     */
    fun discoverChatId() {
        viewModelScope.launch {
            val token =
                withContext(Dispatchers.IO) {
                    secretRepository.getSecrets().telegramBotToken
                }
            if (token.isNullOrBlank()) {
                _chatIdDiscovery.value =
                    ChatIdDiscovery.Failure("Save your Telegram bot token first, then try again.")
                return@launch
            }

            _chatIdDiscovery.value = ChatIdDiscovery.InFlight
            _chatIdDiscovery.value =
                try {
                    val response =
                        withContext(Dispatchers.IO) {
                            ApiClientFactory
                                .createTelegramApi()
                                .getUpdates(telegramMethodUrl(token, "getUpdates"))
                        }
                    val chatId = response.result?.firstPrivateChatId()
                    when {
                        !response.ok -> {
                            ChatIdDiscovery.Failure(
                                response.description ?: "Telegram rejected the request.",
                            )
                        }

                        chatId == null -> {
                            ChatIdDiscovery.Failure(
                                "No /start message found yet. Open your bot in Telegram, " +
                                    "tap /start, and try again.",
                            )
                        }

                        else -> {
                            updateConfig(config.value.copy(telegramChatId = chatId))
                            ChatIdDiscovery.Success(chatId)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ChatIdDiscovery.Failure("Couldn't reach Telegram: ${e.message ?: "unknown error"}")
                }
        }
    }

    fun dismissChatIdDiscovery() {
        _chatIdDiscovery.value = ChatIdDiscovery.Idle
    }

    fun openTelegramChat(context: Context) {
        // Use the application context for the eventual startActivity. The
        // Activity that launched this call may be destroyed before the
        // suspending getMe() round-trip returns (rotation, backgrounding); the
        // viewModelScope outlives it. Holding the Activity in the closure
        // would leak it for the duration of the network call.
        val appContext = context.applicationContext
        viewModelScope.launch {
            _telegramChatOpen.value = TelegramChatOpen.InFlight
            val token =
                withContext(Dispatchers.IO) {
                    secretRepository.getSecrets().telegramBotToken
                }
            if (token.isNullOrBlank()) {
                _telegramChatOpen.value = TelegramChatOpen.Failure("Save your Telegram bot token first.")
                return@launch
            }

            val response =
                try {
                    withContext(Dispatchers.IO) {
                        ApiClientFactory
                            .createTelegramApi()
                            .getMe(telegramMethodUrl(token, "getMe"))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _telegramChatOpen.value =
                        TelegramChatOpen.Failure("Couldn't reach Telegram: ${e.message ?: "unknown error"}")
                    return@launch
                }
            if (!response.ok) {
                _telegramChatOpen.value =
                    TelegramChatOpen.Failure(response.description ?: "Telegram rejected the bot token.")
                return@launch
            }

            val username = response.result?.username
            if (username.isNullOrBlank()) {
                _telegramChatOpen.value = TelegramChatOpen.Failure("Telegram did not return a bot username.")
                return@launch
            }

            try {
                appContext.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(telegramBotChatUrl(username)),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                _telegramChatOpen.value = TelegramChatOpen.Idle
            } catch (e: Exception) {
                _telegramChatOpen.value =
                    TelegramChatOpen.Failure("Couldn't open Telegram: ${e.message ?: "unknown error"}")
            }
        }
    }

    /**
     * Run a manual one-shot route check for [direction]. Bypasses the
     * watch-window/weekday gate — that's the whole point of a "test" — but
     * still respects the gates that protect data integrity:
     *  - Monitoring must be enabled
     *  - The direction's locations must be configured
     *  - Device must be inside the activation radius of the trip's origin
     *  - Routes API key + Telegram bot token must be set
     *
     * On success, writes a [RouteSample] with [TriggerSource.Test] to Room
     * and sends a silent Telegram log line (so the chat history records the
     * test). The pin and "loud once per window" state are not touched —
     * tests don't pretend to be the first organic alert of the day.
     */
    fun runDirectionTest(
        direction: Direction,
        cfg: AppConfig = config.value,
    ) {
        viewModelScope.launch {
            updateTestStatus(direction, TestStatus.InFlight)
            val result =
                withContext(Dispatchers.IO) {
                    runDirectionTestBlocking(direction, cfg)
                }
            updateTestStatus(direction, TestStatus.Completed(result))
        }
    }

    fun dismissTestStatus(direction: Direction) {
        updateTestStatus(direction, TestStatus.Idle)
    }

    private fun updateTestStatus(
        direction: Direction,
        status: TestStatus,
    ) {
        _testStatus.update { current ->
            if (status == TestStatus.Idle) current - direction else current + (direction to status)
        }
    }

    private suspend fun runDirectionTestBlocking(
        direction: Direction,
        cfg: AppConfig,
    ): DirectionTestResult {
        // Pre-flight gates (monitoring, locations, radius, secrets). Logic
        // lives in :common as a pure function so the matrix of failure
        // outcomes is JVM-testable; here we just supply the live inputs.
        val secrets = secretRepository.getSecrets()
        directionTestGate(
            cfg = cfg,
            direction = direction,
            currentLocation = locationProvider.current(),
            googleRoutesKey = secrets.googleRoutesApiKey,
            telegramBotToken = secrets.telegramBotToken,
        )?.let { return it }

        // Gates passed — origin/destination, secrets, and chatId are all
        // non-null. Re-derive the locals the Routes/Telegram calls need.
        val (origin, destination) =
            when (direction) {
                Direction.HomeToWork -> (cfg.homeLocation!! to cfg.workLocation!!)
                Direction.WorkToHome -> (cfg.workLocation!! to cfg.homeLocation!!)
            }
        val googleKey = secrets.googleRoutesApiKey!!
        val telegramToken = secrets.telegramBotToken!!
        val chatId = cfg.telegramChatId!!

        // Routes API call is the only side-effect that can determine
        // success/failure — wrap just it (plus the silent Telegram log,
        // which is best-effort) in the catch. CancellationException is
        // re-thrown explicitly so structured concurrency stays intact when
        // the ViewModel scope is cancelled (activity destroyed, navigation).
        val routeResponse =
            try {
                ApiClientFactory.createGoogleRoutesApi().computeRoutes(
                    apiKey = googleKey,
                    request =
                        trafficAwareDrivingRoutesRequest(
                            origin =
                                Waypoint(LocationContainer(LatLng(origin.latitude, origin.longitude))),
                            destination =
                                Waypoint(LocationContainer(LatLng(destination.latitude, destination.longitude))),
                        ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return DirectionTestResult.RouteFailure(e.message ?: e::class.simpleName.orEmpty())
            }

        val route = routeResponse.routes.firstOrNull() ?: return DirectionTestResult.RouteFailure("Routes API returned no routes")
        val durationSeconds =
            route.duration
                ?.toGoogleDurationOrNull()
                ?.inWholeSeconds
                ?.toInt()
                ?: return DirectionTestResult.RouteFailure("Routes API returned no duration")
        val staticDurationSeconds =
            route.staticDuration
                ?.toGoogleDurationOrNull()
                ?.inWholeSeconds
                ?.toInt()

        // Telegram-before-Room: if the silent log fails we'd rather surface
        // a RouteFailure with no Room row than a Success-with-Room-row
        // accompanied by a missing Telegram entry. The chat record is the
        // canonical observability artifact; Room is the secondary copy.
        val arrow = direction.compactRouteEmojiLabel()
        val message = "$arrow ${durationSeconds.formatSampleDuration()} · test"
        try {
            ApiClientFactory.createTelegramApi().sendMessage(
                url = telegramMethodUrl(telegramToken, "sendMessage"),
                request =
                    SendMessageRequest(
                        chat_id = chatId,
                        text = message,
                        disable_notification = true,
                    ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return DirectionTestResult.RouteFailure("Telegram log failed: ${e.message ?: e::class.simpleName.orEmpty()}")
        }

        // Both side-effects landed; record the sample to history and report
        // success.
        routeHistoryRepository.addSample(
            RouteSample(
                timestamp = System.currentTimeMillis(),
                durationSeconds = durationSeconds,
                staticDurationSeconds = staticDurationSeconds,
                distanceMeters = route.distanceMeters,
                originName = origin.name,
                destinationName = destination.name,
                triggerSource = TriggerSource.Test,
                direction = direction,
            ),
        )
        return DirectionTestResult.Success(durationSeconds = durationSeconds)
    }

    fun saveSecrets(secrets: Secrets) {
        viewModelScope.launch(Dispatchers.IO) {
            secretRepository.saveSecrets(secrets)
            commuteWorkScheduler.sync(config.value)
        }
    }

    fun exportHistory(context: Context) {
        viewModelScope.launch {
            // Disk read + write happen off Main; only startActivity goes back.
            val uri =
                withContext(Dispatchers.IO) {
                    val historyJsonl = routeHistoryRepository.exportJsonl()
                    val filename = "swayway_history_${System.currentTimeMillis()}.jsonl"
                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val exportFile =
                        File(exportDir, filename).apply {
                            writeText(historyJsonl)
                        }
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        exportFile,
                    )
                }
            val sendIntent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(Intent.createChooser(sendIntent, "Export route history JSONL"))
        }
    }

    fun deleteHistorySamples(sampleIds: Set<Long>) {
        val ids = sampleIds.filter { it > 0 }.toSet()
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            routeHistoryRepository.deleteSamples(ids)
        }
    }
}
