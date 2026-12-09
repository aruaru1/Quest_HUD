package com.aruaru.questhud.navigation

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.view.Display
import android.view.Surface
import com.aruaru.questhud.R
import com.aruaru.questhud.model.DirectionHudDefaults
import com.aruaru.questhud.ui.UiText
import kotlin.math.abs
import kotlin.math.roundToInt

class AndroidNavigationTracker(
    context: Context,
    private val onHeading: (Int) -> Unit,
    private val onDeclination: (Double) -> Unit,
    private val onWaypoint: (label: String, bearingDegrees: Int, distanceMeters: Int, isDemo: Boolean) -> Unit,
    private val onHeadingUnavailable: () -> Unit,
    private val onLocationUnavailable: (UiText) -> Unit,
) : SensorEventListener, LocationListener {
    private val applicationContext = context.applicationContext
    private val sensorManager = applicationContext.getSystemService(SensorManager::class.java)
    private val locationManager = applicationContext.getSystemService(LocationManager::class.java)
    private val displayManager = applicationContext.getSystemService(DisplayManager::class.java)
    private val rotationMatrix = FloatArray(9)
    private val remappedRotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private var headingSensor: Sensor? = null
    private var lastHeading: Int? = null
    private var currentPoint: GeoPoint? = null
    private var waypoint = NavigationWaypoint(
        label = DirectionHudDefaults.DEMO_WAYPOINT,
        point = null,
        isDemo = true,
    )
    private var activeLocationProvider: String? = null

    fun startHeading() {
        if (headingSensor != null) return
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensor == null) {
            onHeadingUnavailable()
            return
        }
        headingSensor = sensor
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stopHeading() {
        sensorManager.unregisterListener(this)
        headingSensor = null
    }

    @SuppressLint("MissingPermission")
    fun startLocation() {
        if (activeLocationProvider != null) return
        if (applicationContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val provider = preferredLocationProvider() ?: run {
            onLocationUnavailable(UiText.of(R.string.nav_provider_unavailable))
            return
        }
        activeLocationProvider = provider
        runCatching {
            locationManager.requestLocationUpdates(provider, 2_000L, 2f, this, Looper.getMainLooper())
            locationManager.getLastKnownLocation(provider)?.let(::onLocationChanged)
        }.onFailure {
            activeLocationProvider = null
            onLocationUnavailable(UiText.of(R.string.nav_location_unavailable))
        }
    }

    fun stopLocation() {
        if (activeLocationProvider == null) return
        locationManager.removeUpdates(this)
        activeLocationProvider = null
        currentPoint = null
    }

    fun selectWaypoint(label: String, point: GeoPoint) {
        waypoint = NavigationWaypoint(label = label, point = point, isDemo = false)
        currentPoint?.let(::publishWaypoint)
    }

    fun clearWaypoint() {
        val current = currentPoint
        waypoint = NavigationWaypoint(
            label = DirectionHudDefaults.DEMO_WAYPOINT,
            point = current?.let {
                destinationPoint(
                    origin = it,
                    bearingDegrees = INITIAL_WAYPOINT_BEARING,
                    distanceMeters = INITIAL_WAYPOINT_DISTANCE,
                )
            },
            isDemo = true,
        )
        current?.let(::publishWaypoint)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        val matrix = when (displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation) {
            Surface.ROTATION_90 -> remap(SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X)
            Surface.ROTATION_180 -> remap(SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y)
            Surface.ROTATION_270 -> remap(SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X)
            else -> rotationMatrix
        }
        SensorManager.getOrientation(matrix, orientation)
        val azimuth = Math.toDegrees(orientation[0].toDouble())
        // A non-finite sample is skipped; the last good heading stays on screen.
        if (!azimuth.isFinite()) return
        val heading = normalizeDegrees(azimuth.roundToInt())
        val previous = lastHeading
        if (previous == null || angularDistance(previous, heading) >= 1) {
            lastHeading = heading
            onHeading(heading)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onLocationChanged(location: Location) {
        val current = GeoPoint(location.latitude, location.longitude)
        currentPoint = current
        // The rotation-vector sensor measures magnetic north; target bearings are true north.
        runCatching {
            GeomagneticField(
                location.latitude.toFloat(),
                location.longitude.toFloat(),
                if (location.hasAltitude()) location.altitude.toFloat() else 0f,
                System.currentTimeMillis(),
            ).declination.toDouble()
        }.getOrNull()?.takeIf { it.isFinite() }?.let(onDeclination)
        if (waypoint.point == null) {
            waypoint = waypoint.copy(
                point = destinationPoint(
                    origin = current,
                    bearingDegrees = INITIAL_WAYPOINT_BEARING,
                    distanceMeters = INITIAL_WAYPOINT_DISTANCE,
                ),
            )
        }
        publishWaypoint(current)
    }

    private fun publishWaypoint(current: GeoPoint) {
        val activeWaypoint = waypoint
        val target = activeWaypoint.point ?: return
        onWaypoint(
            activeWaypoint.label,
            initialBearingDegrees(current, target),
            distanceMeters(current, target),
            activeWaypoint.isDemo,
        )
    }

    @Deprecated("Required by LocationListener on older Android versions")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderDisabled(provider: String) {
        if (provider == activeLocationProvider) {
            onLocationUnavailable(UiText.of(R.string.nav_location_off))
        }
    }

    private fun preferredLocationProvider(): String? = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.FUSED_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
    ).firstOrNull { provider ->
        runCatching { provider in locationManager.allProviders && locationManager.isProviderEnabled(provider) }
            .getOrDefault(false)
    }

    private fun remap(xAxis: Int, yAxis: Int): FloatArray {
        SensorManager.remapCoordinateSystem(rotationMatrix, xAxis, yAxis, remappedRotationMatrix)
        return remappedRotationMatrix
    }

    private fun angularDistance(first: Int, second: Int): Int {
        val difference = abs(first - second)
        return minOf(difference, 360 - difference)
    }

    private companion object {
        const val INITIAL_WAYPOINT_BEARING = 330.0
        const val INITIAL_WAYPOINT_DISTANCE = 240.0
    }

    private data class NavigationWaypoint(
        val label: String,
        val point: GeoPoint?,
        val isDemo: Boolean,
    )
}
