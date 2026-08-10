package com.aruaru.questhud.navigation

import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class CalendarTargetResolver(
    private val geocoder: Geocoder,
) {
    suspend fun resolve(locationLabel: String): GeoPoint {
        parseCoordinateLocation(locationLabel)?.let { return it }
        check(Geocoder.isPresent()) { "Address lookup is unavailable on this device" }

        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            resolveAsynchronously(locationLabel)
        } else {
            resolveOnWorker(locationLabel)
        }
        return address
            ?.takeIf { it.hasLatitude() && it.hasLongitude() }
            ?.let { GeoPoint(it.latitude, it.longitude) }
            ?: error("No coordinates found for this event location")
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun resolveAsynchronously(locationLabel: String): Address? =
        suspendCancellableCoroutine { continuation ->
            geocoder.getFromLocationName(
                locationLabel,
                1,
                object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                IOException(errorMessage ?: "Address lookup failed"),
                            )
                        }
                    }
                },
            )
        }

    @Suppress("DEPRECATION")
    private suspend fun resolveOnWorker(locationLabel: String): Address? = withContext(Dispatchers.IO) {
        geocoder.getFromLocationName(locationLabel, 1)?.firstOrNull()
    }

    companion object {
        fun create(context: android.content.Context): CalendarTargetResolver =
            CalendarTargetResolver(Geocoder(context.applicationContext, Locale.getDefault()))
    }
}

internal fun parseCoordinateLocation(value: String): GeoPoint? {
    val coordinateText = value.trim()
        .removePrefix("geo:")
        .substringBefore('?')
    val parts = coordinateText.split(',').map(String::trim)
    if (parts.size != 2) return null
    val latitude = parts[0].toDoubleOrNull() ?: return null
    val longitude = parts[1].toDoubleOrNull() ?: return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return GeoPoint(latitude, longitude)
}
