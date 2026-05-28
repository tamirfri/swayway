package com.swayway.api.google

import kotlinx.serialization.Serializable

private const val TRAVEL_MODE_DRIVE = "DRIVE"
private const val ROUTING_PREFERENCE_TRAFFIC_AWARE_OPTIMAL = "TRAFFIC_AWARE_OPTIMAL"

// SwayWay alerts on "this commute is going to hurt"; bias the duration estimate
// upward so borderline-bad days fire the alert. PESSIMISTIC requires
// routingPreference=TRAFFIC_AWARE_OPTIMAL + travelMode=DRIVE; same SKU as the
// default BEST_GUESS, no extra cost.
private const val TRAFFIC_MODEL_PESSIMISTIC = "PESSIMISTIC"

@Serializable
data class RoutesRequest(
    val origin: Waypoint,
    val destination: Waypoint,
    val travelMode: String,
    val routingPreference: String,
    val trafficModel: String? = null,
    val computeAlternativeRoutes: Boolean = false,
)

fun trafficAwareDrivingRoutesRequest(
    origin: Waypoint,
    destination: Waypoint,
): RoutesRequest =
    RoutesRequest(
        origin = origin,
        destination = destination,
        travelMode = TRAVEL_MODE_DRIVE,
        routingPreference = ROUTING_PREFERENCE_TRAFFIC_AWARE_OPTIMAL,
        trafficModel = TRAFFIC_MODEL_PESSIMISTIC,
    )

@Serializable
data class Waypoint(
    val location: LocationContainer,
)

@Serializable
data class LocationContainer(
    val latLng: LatLng,
)

@Serializable
data class LatLng(
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class RoutesResponse(
    val routes: List<Route> = emptyList(),
)

@Serializable
data class Route(
    val duration: String? = null,
    val staticDuration: String? = null,
    val distanceMeters: Int? = null,
)
