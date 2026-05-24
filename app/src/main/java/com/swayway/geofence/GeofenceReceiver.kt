package com.swayway.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.swayway.worker.CommuteWorker

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val event = GeofencingEvent.fromIntent(intent)
        if (event == null) {
            Log.e("GeofenceReceiver", "GeofencingEvent is null")
            return
        }

        if (event.hasError()) {
            Log.e("GeofenceReceiver", "Geofencing error: ${event.errorCode}")
            return
        }

        val transition = event.geofenceTransition
        Log.d("GeofenceReceiver", "Geofence transition: $transition")

        if (transition == Geofence.GEOFENCE_TRANSITION_EXIT) {
            val triggeringGeofences = event.triggeringGeofences ?: emptyList()
            for (geofence in triggeringGeofences) {
                if (geofence.requestId == GeofenceManager.HOME_GEOFENCE_ID) {
                    Log.d("GeofenceReceiver", "Exited home geofence, starting CommuteWorker")
                    val workRequest = OneTimeWorkRequestBuilder<CommuteWorker>().build()
                    WorkManager.getInstance(context).enqueueUniqueWork(
                        CommuteWorker.UNIQUE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        workRequest,
                    )
                }
            }
        }
    }
}
