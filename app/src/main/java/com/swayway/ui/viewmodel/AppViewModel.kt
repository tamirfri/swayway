package com.swayway.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swayway.api.factory.ApiClientFactory
import com.swayway.api.google.LatLng
import com.swayway.api.telegram.firstPrivateChatId
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.domain.AppConfig
import com.swayway.domain.History
import com.swayway.domain.Location
import com.swayway.domain.LocationTarget
import com.swayway.domain.OkHttpShortLinkExpander
import com.swayway.domain.Secrets
import com.swayway.domain.ShortLinkExpander
import com.swayway.domain.resolveSharedLocation
import com.swayway.security.SecretRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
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

class AppViewModel(
    private val configRepository: ConfigRepository,
    private val secretRepository: SecretRepository,
    private val routeHistoryRepository: RouteHistoryRepository,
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

    private val _pendingLocation = MutableStateFlow<PendingLocation?>(null)
    val pendingLocation: StateFlow<PendingLocation?> = _pendingLocation.asStateFlow()

    private val _chatIdDiscovery = MutableStateFlow<ChatIdDiscovery>(ChatIdDiscovery.Idle)
    val chatIdDiscovery: StateFlow<ChatIdDiscovery> = _chatIdDiscovery.asStateFlow()

    fun updateConfig(newConfig: AppConfig) {
        viewModelScope.launch {
            configRepository.updateConfig(newConfig)
        }
    }

    /**
     * Handle text shared into SwayWay (e.g. from Google Maps' Sharesheet).
     * Resolution (including any short-link follow) happens off Main; the
     * resulting [PendingLocation] is published for ConfigScreen to confirm.
     */
    fun receiveSharedText(text: String) {
        viewModelScope.launch {
            val resolved =
                withContext(Dispatchers.IO) {
                    resolveSharedLocation(text, shortLinkExpander)
                }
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
     * Apply a confirmed pending location to the chosen Home/Work slot. The
     * existing name is preserved if set; otherwise we seed it with the target
     * label so isReadyPlace() passes immediately and the user can rename later.
     */
    fun applyPendingLocationTo(target: LocationTarget) {
        val pending = _pendingLocation.value as? PendingLocation.Resolved ?: return
        val current = config.value
        // Priority: name extracted from the share itself > existing slot name
        // > target label fallback. The shared name is the most user-meaningful
        // (it's literally what they tapped Share on); we only fall back when
        // the share didn't carry one (bare coords, dropped pin).
        val name =
            pending.name?.takeIf { it.isNotBlank() }
                ?: when (target) {
                    LocationTarget.Home -> current.homeLocation?.name?.takeIf { it.isNotBlank() } ?: "Home"
                    LocationTarget.Work -> current.workLocation?.name?.takeIf { it.isNotBlank() } ?: "Work"
                }
        val newLocation =
            Location(
                latitude = pending.latLng.latitude,
                longitude = pending.latLng.longitude,
                name = name,
            )
        val updated =
            when (target) {
                LocationTarget.Home -> current.copy(homeLocation = newLocation)
                LocationTarget.Work -> current.copy(workLocation = newLocation)
            }
        updateConfig(updated)
        _pendingLocation.value = null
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
