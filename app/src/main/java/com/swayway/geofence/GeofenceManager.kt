package com.swayway.geofence

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.swayway.domain.Location

class GeofenceManager(
    private val context: Context,
) {
    private val geofencingClient = LocationServices.getGeofencingClient(context)

    private val pendingIntent: PendingIntent by lazy {
        val intent = Intent(context, GeofenceReceiver::class.java)
        PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    @SuppressLint("MissingPermission")
    fun addHomeGeofence(
        location: Location,
        radiusMeters: Float,
    ) {
        val geofence =
            Geofence
                .Builder()
                .setRequestId(HOME_GEOFENCE_ID)
                .setCircularRegion(location.latitude, location.longitude, radiusMeters)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()

        val request =
            GeofencingRequest
                .Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_EXIT)
                .addGeofence(geofence)
                .build()

        geofencingClient.addGeofences(request, pendingIntent).run {
            addOnSuccessListener {
                Log.d("GeofenceManager", "Successfully added home geofence")
            }
            addOnFailureListener {
                Log.e("GeofenceManager", "Failed to add home geofence", it)
            }
        }
    }

    fun removeGeofences() {
        geofencingClient.removeGeofences(pendingIntent).run {
            addOnSuccessListener {
                Log.d("GeofenceManager", "Successfully removed geofences")
            }
            addOnFailureListener {
                Log.e("GeofenceManager", "Failed to remove geofences", it)
            }
        }
    }

    companion object {
        const val HOME_GEOFENCE_ID = "home"
    }
}
