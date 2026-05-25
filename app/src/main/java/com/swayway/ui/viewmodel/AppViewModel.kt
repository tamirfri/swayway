package com.swayway.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swayway.api.factory.ApiClientFactory
import com.swayway.api.google.LatLng
import com.swayway.api.google.LocationContainer
import com.swayway.api.google.RoutesRequest
import com.swayway.api.google.Waypoint
import com.swayway.api.telegram.SendMessageRequest
import com.swayway.api.telegram.firstPrivateChatId
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.DirectionTestResult
import com.swayway.domain.History
import com.swayway.domain.Location
import com.swayway.domain.LocationProvider
import com.swayway.domain.LocationTarget
import com.swayway.domain.OkHttpShortLinkExpander
import com.swayway.domain.RouteSample
import com.swayway.domain.Secrets
import com.swayway.domain.SharedLocation
import com.swayway.domain.ShortLinkExpander
import com.swayway.domain.TriggerSource
import com.swayway.domain.haversineDistanceMeters
import com.swayway.domain.isWithinRadius
import com.swayway.domain.resolveSharedLocation
import com.swayway.domain.toGoogleDurationOrNull
import com.swayway.security.SecretRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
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

/**
 * Per-LocationSection status for the paste-to-resolve flow. Each section
 * (Home/Work) drives its own status independently; this is keyed by
 * [LocationTarget] inside the ViewModel rather than carried on a global
 * channel because the user already told us which slot they meant when
 * they pasted into a specific section.
 */
sealed interface PasteStatus {
    data object Idle : PasteStatus

    data object InFlight : PasteStatus

    data class Failure(
        val sourceText: String,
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
    private val shortLinkExpander: ShortLinkExpander = OkHttpShortLinkExpander(OkHttpClient()),
) : ViewModel() {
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

    // Drives the global confirmation card at the top of ConfigScreen — used
    // ONLY by the Sharesheet entrypoint, where we don't know which slot the
    // user meant. The paste path bypasses this entirely (it has a target).
    private val _pendingLocation = MutableStateFlow<PendingLocation?>(null)
    val pendingLocation: StateFlow<PendingLocation?> = _pendingLocation.asStateFlow()

    // Per-section paste resolution status. LocationSection collects its own
    // entry by target; success applies directly and resets to Idle, so the
    // observable states are Idle / InFlight / Failure.
    private val _pasteStatus = MutableStateFlow<Map<LocationTarget, PasteStatus>>(emptyMap())
    val pasteStatus: StateFlow<Map<LocationTarget, PasteStatus>> = _pasteStatus.asStateFlow()

    private val _chatIdDiscovery = MutableStateFlow<ChatIdDiscovery>(ChatIdDiscovery.Idle)
    val chatIdDiscovery: StateFlow<ChatIdDiscovery> = _chatIdDiscovery.asStateFlow()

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

    /**
     * Handle text the user pasted into a specific [LocationSection]'s field.
     * The target is typed, so on success we apply directly to that slot
     * without involving the global card. Status (in-flight / failure) is
     * surfaced per-section via [pasteStatus] so each LocationSection can
     * render its own feedback inline.
     */
    fun receivePastedTextFor(
        text: String,
        target: LocationTarget,
    ) {
        viewModelScope.launch {
            updatePasteStatus(target, PasteStatus.InFlight)
            val resolved = resolveText(text)
            if (resolved != null) {
                applyResolvedTo(target, resolved.latLng, resolved.name)
                updatePasteStatus(target, PasteStatus.Idle)
            } else {
                updatePasteStatus(target, PasteStatus.Failure(text))
            }
        }
    }

    fun dismissPasteStatus(target: LocationTarget) {
        updatePasteStatus(target, PasteStatus.Idle)
    }

    private fun updatePasteStatus(
        target: LocationTarget,
        status: PasteStatus,
    ) {
        _pasteStatus.update { current ->
            if (status == PasteStatus.Idle) current - target else current + (target to status)
        }
    }

    private suspend fun resolveText(text: String): SharedLocation? =
        withContext(Dispatchers.IO) {
            resolveSharedLocation(text, shortLinkExpander)
        }

    /**
     * Apply a confirmed pending location (from the Sharesheet path) to the
     * chosen Home/Work slot, then dismiss the global card. Paste path uses
     * [applyResolvedTo] directly without going through this card-bound
     * helper.
     */
    fun applyPendingLocationTo(target: LocationTarget) {
        val pending = _pendingLocation.value as? PendingLocation.Resolved ?: return
        applyResolvedTo(target = target, latLng = pending.latLng, sharedName = pending.name)
        _pendingLocation.value = null
    }

    /**
     * Write a resolved (latLng + optional name) into the chosen slot.
     * Priority for the slot's [Location.name]: name from the share itself
     * > existing slot name > target label fallback ("Home" / "Work"). The
     * shared name wins because it's literally what the user tapped Share
     * on; the fallbacks only kick in for bare coords / dropped pins.
     */
    private fun applyResolvedTo(
        target: LocationTarget,
        latLng: LatLng,
        sharedName: String?,
    ) {
        val current = config.value
        val name =
            sharedName?.takeIf { it.isNotBlank() }
                ?: when (target) {
                    LocationTarget.Home -> current.homeLocation?.name?.takeIf { it.isNotBlank() } ?: "Home"
                    LocationTarget.Work -> current.workLocation?.name?.takeIf { it.isNotBlank() } ?: "Work"
                }
        val newLocation =
            Location(
                latitude = latLng.latitude,
                longitude = latLng.longitude,
                name = name,
            )
        val updated =
            when (target) {
                LocationTarget.Home -> current.copy(homeLocation = newLocation)
                LocationTarget.Work -> current.copy(workLocation = newLocation)
            }
        updateConfig(updated)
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
                } catch (e: Exception) {
                    ChatIdDiscovery.Failure("Couldn't reach Telegram: ${e.message ?: "unknown error"}")
                }
        }
    }

    fun dismissChatIdDiscovery() {
        _chatIdDiscovery.value = ChatIdDiscovery.Idle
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
    fun runDirectionTest(direction: Direction) {
        viewModelScope.launch {
            updateTestStatus(direction, TestStatus.InFlight)
            val result =
                withContext(Dispatchers.IO) {
                    runDirectionTestBlocking(direction)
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

    private suspend fun runDirectionTestBlocking(direction: Direction): DirectionTestResult {
        val cfg = config.value
        if (!cfg.isMonitoringEnabled) return DirectionTestResult.MonitoringPaused

        val (origin, destination) =
            when (direction) {
                Direction.HomeToWork -> (cfg.homeLocation to cfg.workLocation)
                Direction.WorkToHome -> (cfg.workLocation to cfg.homeLocation)
            }
        if (origin == null || destination == null) return DirectionTestResult.MissingLocation

        val current = locationProvider.current() ?: return DirectionTestResult.LocationUnavailable
        if (!isWithinRadius(
                currentLat = current.latitude,
                currentLon = current.longitude,
                originLat = origin.latitude,
                originLon = origin.longitude,
                radiusMeters = cfg.activationRadiusMeters,
            )
        ) {
            val distance =
                haversineDistanceMeters(
                    current.latitude,
                    current.longitude,
                    origin.latitude,
                    origin.longitude,
                ).toInt()
            return DirectionTestResult.OutsideRadius(
                distanceMeters = distance,
                radiusMeters = cfg.activationRadiusMeters.toInt(),
                originName = origin.name.ifBlank { "origin" },
            )
        }

        val secrets = secretRepository.getSecrets()
        val googleKey = secrets.googleRoutesApiKey
        val telegramToken = secrets.telegramBotToken
        val chatId = cfg.telegramChatId
        if (googleKey.isNullOrBlank() || telegramToken.isNullOrBlank() || chatId.isNullOrBlank()) {
            return DirectionTestResult.MissingSecrets
        }

        return try {
            val response =
                ApiClientFactory.createGoogleRoutesApi().computeRoutes(
                    apiKey = googleKey,
                    request =
                        RoutesRequest(
                            origin =
                                Waypoint(LocationContainer(LatLng(origin.latitude, origin.longitude))),
                            destination =
                                Waypoint(LocationContainer(LatLng(destination.latitude, destination.longitude))),
                        ),
                )
            val route = response.routes.firstOrNull() ?: return DirectionTestResult.RouteFailure("Routes API returned no routes")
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

            // Silent Telegram log line so the chat record stays complete; pin
            // and loud-once state are deliberately not touched by test runs.
            val arrow = if (direction == Direction.HomeToWork) "🏠→🏢" else "🏢→🏠"
            val message = "$arrow ${durationSeconds / 60} min · test"
            ApiClientFactory.createTelegramApi().sendMessage(
                url = telegramMethodUrl(telegramToken, "sendMessage"),
                request =
                    SendMessageRequest(
                        chat_id = chatId,
                        text = message,
                        disable_notification = true,
                    ),
            )

            DirectionTestResult.Success(durationMinutes = durationSeconds / 60)
        } catch (e: Exception) {
            DirectionTestResult.RouteFailure(e.message ?: e::class.simpleName.orEmpty())
        }
    }

    fun saveSecrets(secrets: Secrets) {
        viewModelScope.launch(Dispatchers.IO) {
            secretRepository.saveSecrets(secrets)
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
}
