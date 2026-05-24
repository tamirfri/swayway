package com.swayway.api.google

import kotlinx.serialization.Serializable

@Serializable
data class RoutesRequest(
    val origin: Waypoint,
    val destination: Waypoint,
    val travelMode: String = "DRIVE",
    val routingPreference: String = "TRAFFIC_AWARE",
    val computeAlternativeRoutes: Boolean = false,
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
