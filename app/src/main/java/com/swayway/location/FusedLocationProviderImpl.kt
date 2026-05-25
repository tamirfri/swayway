package com.swayway.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.swayway.domain.Coordinates
import com.swayway.domain.LocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * [LocationProvider] backed by FusedLocationProviderClient. Uses
 * `getCurrentLocation` with PRIORITY_BALANCED_POWER_ACCURACY — cell+wifi
 * fixes (~1-3km accuracy, no GPS warmup) — which matches the "near home /
 * work?" question SwayWay actually asks. The activation-radius slider's
 * 2000m floor is well within balanced-power's confidence interval.
 *
 * Returns null when:
 * - ACCESS_COARSE_LOCATION isn't granted (we check inline; lint pattern-
 *   matches the call shape and won't accept an extracted helper)
 * - The Play Services task fails (location services off, no providers, etc.)
 */
class FusedLocationProviderImpl(
    private val context: Context,
) : LocationProvider {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    override suspend fun current(): Coordinates? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "current(): ACCESS_COARSE_LOCATION not granted")
            return null
        }
        return suspendCancellableCoroutine { cont ->
            val task = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
            task.addOnSuccessListener { android ->
                if (android == null) {
                    Log.w(TAG, "current(): FusedLocationProviderClient returned null")
                    cont.resume(null)
                } else {
                    cont.resume(Coordinates(android.latitude, android.longitude))
                }
            }
            task.addOnFailureListener { e ->
                Log.e(TAG, "current(): location task failed", e)
                cont.resume(null)
            }
            task.addOnCanceledListener {
                cont.cancel(CancellationException("location task cancelled"))
            }
        }
    }

    private companion object {
        const val TAG = "FusedLocationProvider"
    }
}
