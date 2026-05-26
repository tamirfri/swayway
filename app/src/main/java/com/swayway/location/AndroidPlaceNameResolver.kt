package com.swayway.location

import android.annotation.TargetApi
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.swayway.api.google.LatLng
import com.swayway.domain.PlaceNameResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

class AndroidPlaceNameResolver(
    context: Context,
) : PlaceNameResolver {
    private val geocoder = Geocoder(context, Locale.getDefault())

    override suspend fun resolve(name: String): LatLng? {
        if (!Geocoder.isPresent()) return null
        return listOf(name, "$name, Israel")
            .distinct()
            .firstNotNullOfOrNull { query ->
                geocode(query)
                    .firstOrNull { it.hasLatitude() && it.hasLongitude() }
                    ?.let { LatLng(latitude = it.latitude, longitude = it.longitude) }
            }
    }

    private suspend fun geocode(query: String): List<Address> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocodeAsync(query)
        } else {
            geocodeBlocking(query)
        }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun geocodeAsync(query: String): List<Address> =
        suspendCancellableCoroutine { continuation ->
            geocoder.getFromLocationName(
                query,
                MAX_GEOCODER_RESULTS,
                ISRAEL_MIN_LATITUDE,
                ISRAEL_MIN_LONGITUDE,
                ISRAEL_MAX_LATITUDE,
                ISRAEL_MAX_LONGITUDE,
                object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) {
                            continuation.resume(addresses)
                        }
                    }

                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) {
                            continuation.resume(emptyList())
                        }
                    }
                },
            )
        }

    @Suppress("DEPRECATION")
    private suspend fun geocodeBlocking(query: String): List<Address> =
        withContext(Dispatchers.IO) {
            try {
                geocoder
                    .getFromLocationName(
                        query,
                        MAX_GEOCODER_RESULTS,
                        ISRAEL_MIN_LATITUDE,
                        ISRAEL_MIN_LONGITUDE,
                        ISRAEL_MAX_LATITUDE,
                        ISRAEL_MAX_LONGITUDE,
                    ).orEmpty()
            } catch (_: IOException) {
                emptyList()
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        }
}

private const val MAX_GEOCODER_RESULTS = 1
private const val ISRAEL_MIN_LATITUDE = 29.0
private const val ISRAEL_MAX_LATITUDE = 33.5
private const val ISRAEL_MIN_LONGITUDE = 34.0
private const val ISRAEL_MAX_LONGITUDE = 36.0
