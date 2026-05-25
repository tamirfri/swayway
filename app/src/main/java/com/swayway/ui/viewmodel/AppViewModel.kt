package com.swayway.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swayway.api.google.LatLng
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
 */
sealed interface PendingLocation {
    data class Resolved(
        val latLng: LatLng,
        val sourceText: String,
    ) : PendingLocation

    data class Unparseable(
        val sourceText: String,
    ) : PendingLocation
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
                    PendingLocation.Resolved(latLng = resolved, sourceText = text)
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
        val seedName =
            when (target) {
                LocationTarget.Home -> current.homeLocation?.name?.takeIf { it.isNotBlank() } ?: "Home"
                LocationTarget.Work -> current.workLocation?.name?.takeIf { it.isNotBlank() } ?: "Work"
            }
        val newLocation =
            Location(
                latitude = pending.latLng.latitude,
                longitude = pending.latLng.longitude,
                name = seedName,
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
