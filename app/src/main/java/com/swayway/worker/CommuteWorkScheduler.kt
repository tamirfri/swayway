package com.swayway.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.swayway.domain.AppConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach

fun interface CommuteWorkScheduler {
    fun sync(config: AppConfig)

    object Noop : CommuteWorkScheduler {
        override fun sync(config: AppConfig) = Unit
    }
}

class WorkManagerCommuteWorkScheduler(
    context: Context,
) : CommuteWorkScheduler {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun sync(config: AppConfig) {
        when (config.commuteWorkAction()) {
            CommuteWorkAction.EnqueueImmediate -> {
                val request = OneTimeWorkRequestBuilder<CommuteWorker>().build()
                workManager.enqueueUniqueWork(
                    CommuteWorker.UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }

            CommuteWorkAction.Cancel -> {
                workManager.cancelUniqueWork(CommuteWorker.UNIQUE_WORK_NAME)
            }
        }
    }
}

internal enum class CommuteWorkAction {
    EnqueueImmediate,
    Cancel,
}

internal fun AppConfig.commuteWorkAction(): CommuteWorkAction =
    if (isMonitoringEnabled) {
        CommuteWorkAction.EnqueueImmediate
    } else {
        CommuteWorkAction.Cancel
    }

internal fun Flow<AppConfig>.syncCommuteWorkTo(scheduler: CommuteWorkScheduler): Flow<AppConfig> =
    distinctUntilChanged()
        .onEach { scheduler.sync(it) }
