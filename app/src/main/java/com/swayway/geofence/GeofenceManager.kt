package com.swayway.geofence

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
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

    /**
     * Result of a geofence registration attempt. Caller can map a Denied
     * outcome to a user-facing prompt to grant the missing permission.
     */
    sealed interface AddResult {
        data object Submitted : AddResult

        data class Denied(
            val missingPermission: String,
        ) : AddResult
    }

    fun addHomeGeofence(
        location: Location,
        radiusMeters: Float,
    ): AddResult {
        // Lint pattern-matches `checkSelfPermission(...) != PERMISSION_GRANTED`
        // *inline* — extracting it into a helper loses the safety proof and
        // forces a @SuppressLint. Foreground location is the floor;
        // ACCESS_BACKGROUND_LOCATION is required separately on API 29+.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Geofence registration skipped: missing ACCESS_FINE_LOCATION")
            return AddResult.Denied(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Geofence registration skipped: missing ACCESS_BACKGROUND_LOCATION")
            return AddResult.Denied(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }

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
            addOnSuccessListener { Log.d(TAG, "Successfully added home geofence") }
            addOnFailureListener { Log.e(TAG, "Failed to add home geofence", it) }
        }
        return AddResult.Submitted
    }

    fun removeGeofences() {
        geofencingClient.removeGeofences(pendingIntent).run {
            addOnSuccessListener { Log.d(TAG, "Successfully removed geofences") }
            addOnFailureListener { Log.e(TAG, "Failed to remove geofences", it) }
        }
    }

    companion object {
        private const val TAG = "GeofenceManager"
        const val HOME_GEOFENCE_ID = "home"
    }
}
