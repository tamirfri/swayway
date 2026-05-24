package com.swayway.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.domain.AppConfig
import com.swayway.domain.History
import com.swayway.domain.Secrets
import com.swayway.security.SecretRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppViewModel(
    private val configRepository: ConfigRepository,
    private val secretRepository: SecretRepository,
    private val routeHistoryRepository: RouteHistoryRepository,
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

    fun updateConfig(newConfig: AppConfig) {
        viewModelScope.launch {
            configRepository.updateConfig(newConfig)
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
