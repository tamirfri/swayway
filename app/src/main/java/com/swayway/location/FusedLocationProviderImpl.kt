package com.swayway.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.swayway.domain.Coordinates
import com.swayway.domain.LocationProvider
import com.swayway.permissions.LocationPermissions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * [LocationProvider] backed by FusedLocationProviderClient. Uses
 * `getCurrentLocation` with a fresh high-accuracy request. The activation
 * radius is only 2-5km, so approximate/coarse locations can falsely reject
 * a valid check when Android returns an area center instead of the phone's
 * actual neighborhood.
 *
 * Returns null when:
 * - ACCESS_FINE_LOCATION isn't granted (we check inline; lint pattern-
 *   matches the call shape and won't accept an extracted helper)
 * - The Play Services task fails (location services off, no providers, etc.)
 */
class FusedLocationProviderImpl(
    private val context: Context,
) : LocationProvider {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    override suspend fun current(): Coordinates? {
        if (!LocationPermissions.isPreciseForegroundGranted(context)) {
            Log.w(TAG, "current(): ACCESS_FINE_LOCATION not granted")
            return null
        }
        return suspendCancellableCoroutine { cont ->
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "current(): ACCESS_FINE_LOCATION not granted")
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val task = client.getCurrentLocation(freshPreciseLocationRequest(), null)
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

internal fun freshPreciseLocationRequest(): CurrentLocationRequest =
    CurrentLocationRequest
        .Builder()
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
        .setMaxUpdateAgeMillis(0)
        .setDurationMillis(CURRENT_LOCATION_TIMEOUT_MILLIS)
        .build()

private const val CURRENT_LOCATION_TIMEOUT_MILLIS = 10_000L
