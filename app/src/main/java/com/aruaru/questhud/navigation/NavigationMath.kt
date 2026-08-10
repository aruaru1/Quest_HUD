package com.aruaru.questhud.navigation

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt

private const val EARTH_RADIUS_METERS = 6_371_000.0

data class GeoPoint(val latitude: Double, val longitude: Double)

internal fun destinationPoint(origin: GeoPoint, bearingDegrees: Double, distanceMeters: Double): GeoPoint {
    val angularDistance = distanceMeters / EARTH_RADIUS_METERS
    val bearing = Math.toRadians(bearingDegrees)
    val latitude = Math.toRadians(origin.latitude)
    val longitude = Math.toRadians(origin.longitude)
    val destinationLatitude = asin(
        sin(latitude) * cos(angularDistance) +
            cos(latitude) * sin(angularDistance) * cos(bearing),
    )
    val destinationLongitude = longitude + atan2(
        sin(bearing) * sin(angularDistance) * cos(latitude),
        cos(angularDistance) - sin(latitude) * sin(destinationLatitude),
    )
    return GeoPoint(
        latitude = Math.toDegrees(destinationLatitude),
        longitude = normalizeLongitude(Math.toDegrees(destinationLongitude)),
    )
}

internal fun distanceMeters(from: GeoPoint, to: GeoPoint): Int {
    val latitudeDelta = Math.toRadians(to.latitude - from.latitude)
    val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
    val fromLatitude = Math.toRadians(from.latitude)
    val toLatitude = Math.toRadians(to.latitude)
    val haversine = sin(latitudeDelta / 2).let { it * it } +
        cos(fromLatitude) * cos(toLatitude) * sin(longitudeDelta / 2).let { it * it }
    return (2 * EARTH_RADIUS_METERS * atan2(sqrt(haversine), sqrt(1 - haversine)))
        .toInt()
        .coerceAtLeast(0)
}

internal fun initialBearingDegrees(from: GeoPoint, to: GeoPoint): Int {
    val fromLatitude = Math.toRadians(from.latitude)
    val toLatitude = Math.toRadians(to.latitude)
    val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
    val y = sin(longitudeDelta) * cos(toLatitude)
    val x = cos(fromLatitude) * sin(toLatitude) -
        sin(fromLatitude) * cos(toLatitude) * cos(longitudeDelta)
    return normalizeDegrees(Math.toDegrees(atan2(y, x)).roundToInt())
}

internal fun normalizeDegrees(degrees: Int): Int = ((degrees % 360) + 360) % 360

internal fun headingLabel(degrees: Int): String = when ((normalizeDegrees(degrees) + 22) / 45 % 8) {
    0 -> "N"
    1 -> "NE"
    2 -> "E"
    3 -> "SE"
    4 -> "S"
    5 -> "SW"
    6 -> "W"
    else -> "NW"
}

private fun normalizeLongitude(longitude: Double): Double = (longitude + 540.0) % 360.0 - 180.0
