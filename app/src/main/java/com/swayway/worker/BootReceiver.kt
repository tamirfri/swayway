package com.swayway.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.swayway.SwayWayApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Re-arms the commute worker after the events that silently break its
 * self-re-enqueuing OneTimeWork chain: a device reboot ([Intent.ACTION_BOOT_COMPLETED])
 * and an app update/reinstall ([Intent.ACTION_MY_PACKAGE_REPLACED]). Without
 * this, monitoring stays dead until the user next opens the app, because
 * WorkManager does not restore completed one-time work across either event.
 *
 * The decision is the same one [AppViewModel] makes on launch: read the saved
 * config and [WorkManagerCommuteWorkScheduler.sync] it — enqueue when
 * monitoring is on, cancel when off. The enqueue/cancel rule lives in the pure,
 * tested [AppConfig.commuteWorkAction]; this receiver is only the wiring.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in RESYNC_ACTIONS) return

        // configFlow.first() is suspend (DataStore read); goAsync() keeps the
        // receiver alive past onReceive so the coroutine can finish off the
        // main thread.
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val graph = (appContext as SwayWayApplication).graph
                val config = graph.configRepository.configFlow.first()
                graph.commuteWorkScheduler.sync(config)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to re-arm commute worker after ${intent.action}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
        val RESYNC_ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}
