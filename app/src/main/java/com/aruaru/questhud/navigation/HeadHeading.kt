package com.aruaru.questhud.navigation

import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Clockwise yaw of the head in degrees [0, 360) from its orientation quaternion (x, y, z, w).
 *
 * Android XR poses are right-handed with +Y up and −Z forward. The head's forward vector is
 * projected onto the horizontal plane, so pitch and roll do not leak into the yaw. Turning to
 * the right increases the result, matching how compass headings grow. Returns null when the
 * head looks almost straight up or down and the horizontal direction is undefined.
 */
fun headYawDegrees(x: Float, y: Float, z: Float, w: Float): Double? {
    val norm = sqrt(x * x + y * y + z * z + w * w)
    // NaN fails every comparison, so check finiteness explicitly: a bad pose must not reach roundToInt.
    if (!norm.isFinite() || norm < 1e-6f) return null
    val qx = x / norm
    val qy = y / norm
    val qz = z / norm
    val qw = w / norm
    // Forward = rotate (0, 0, −1). Clockwise yaw = atan2(forward.x, −forward.z).
    val forwardX = -2f * (qx * qz + qw * qy)
    val forwardMinusZ = 1f - 2f * (qx * qx + qy * qy)
    val horizontal = sqrt(forwardX * forwardX + forwardMinusZ * forwardMinusZ)
    if (!horizontal.isFinite() || horizontal < MIN_HORIZONTAL_FORWARD) return null
    return wrapDegrees(Math.toDegrees(atan2(forwardX.toDouble(), forwardMinusZ.toDouble())))
}

/** Wraps any angle into [0, 360). */
fun wrapDegrees(degrees: Double): Double {
    val wrapped = degrees % 360.0
    return if (wrapped < 0.0) wrapped + 360.0 else wrapped
}

/** Offset that turns head yaw into a compass heading: heading = offset + yaw. */
fun northOffsetDegrees(sensorHeadingDegrees: Int, headYawDegrees: Double): Double =
    wrapDegrees(sensorHeadingDegrees - headYawDegrees)

/**
 * True-north heading from a magnetic one. [declinationDegrees] is east-positive, as
 * android.hardware.GeomagneticField reports it: true = magnetic + declination.
 */
fun applyDeclination(magneticHeadingDegrees: Double, declinationDegrees: Double): Double =
    wrapDegrees(magneticHeadingDegrees + declinationDegrees)

/** Compass heading in whole degrees [0, 359] from the calibrated offset and head yaw. */
fun headHeadingDegrees(northOffsetDegrees: Double, headYawDegrees: Double): Int =
    wrapDegrees(northOffsetDegrees + headYawDegrees).roundToInt() % 360

private const val MIN_HORIZONTAL_FORWARD = 0.05f

/**
 * Chooses the heading source. While head yaw arrives (from the glasses' own tracking), the
 * compass follows the head, aligned to north by a single rotation-vector reading. The
 * rotation-vector sensor may sit in a tethered compute unit that does not turn with the head,
 * so it is only used for that calibration and as a fallback when head pose is unavailable.
 *
 * The offset is kept relative to magnetic north (what the sensor measures); [setDeclination]
 * turns every published heading to true north, so it matches target bearings from GPS. A
 * declination that arrives after calibration (location usually comes later) applies at once.
 *
 * Not thread-safe: call from one thread (the main thread in the app).
 */
class HeadingRouter(private val publish: (degrees: Int, fromHead: Boolean) -> Unit) {
    private var northOffset: Double? = null
    private var calibratedFromSensor = false
    private var lastSensorHeading: Int? = null
    private var lastHeadYaw: Double? = null
    private var lastPublished: Pair<Int, Boolean>? = null
    private var declination = 0.0

    /** True while head yaw drives the compass. */
    var headActive: Boolean = false
        private set

    fun onSensorHeading(degrees: Int) {
        val heading = wrapDegrees(degrees.toDouble()).roundToInt() % 360
        lastSensorHeading = heading
        if (headActive) {
            // First sensor reading after head tracking started without one: align to north now.
            if (!calibratedFromSensor) lastHeadYaw?.let { calibrate(it) }
        } else {
            emitSensor(heading)
        }
    }

    fun onHeadYaw(yawDegrees: Double) {
        // Skip a non-finite sample and keep the last good heading and offset.
        if (!yawDegrees.isFinite()) return
        headActive = true
        lastHeadYaw = yawDegrees
        if (northOffset == null || !calibratedFromSensor) calibrate(yawDegrees)
        emitHead(yawDegrees)
    }

    /** Magnetic declination (east-positive) at the user's location; 0 until one is known. */
    fun setDeclination(degrees: Double) {
        if (!degrees.isFinite() || degrees == declination) return
        declination = degrees
        val yaw = lastHeadYaw
        if (headActive && yaw != null) {
            emitHead(yaw)
        } else {
            lastSensorHeading?.let(::emitSensor)
        }
    }

    /** Head pose stopped (permission revoked, tracking lost, HUD left): fall back to the sensor. */
    fun onHeadUnavailable() {
        if (!headActive) return
        headActive = false
        lastHeadYaw = null
        lastSensorHeading?.let(::emitSensor)
    }

    /** Re-aligns north from the latest sensor reading at the next (or current) head yaw. */
    fun recalibrate() {
        calibratedFromSensor = false
        lastHeadYaw?.let { yaw ->
            calibrate(yaw)
            emitHead(yaw)
        }
    }

    private fun calibrate(yawDegrees: Double) {
        val sensor = lastSensorHeading
        if (sensor != null) {
            northOffset = northOffsetDegrees(sensor, yawDegrees)
            calibratedFromSensor = true
        } else if (northOffset == null) {
            // No sensor reading yet: the direction faced now reads as 0° until a sensor aligns it.
            northOffset = wrapDegrees(-yawDegrees)
        }
    }

    private fun emitHead(yawDegrees: Double) {
        emit(headHeadingDegrees(northOffset ?: 0.0, yawDegrees + declination), fromHead = true)
    }

    private fun emitSensor(magneticDegrees: Int) {
        emit(applyDeclination(magneticDegrees.toDouble(), declination).roundToInt() % 360, fromHead = false)
    }

    private fun emit(degrees: Int, fromHead: Boolean) {
        val next = degrees to fromHead
        if (next == lastPublished) return
        lastPublished = next
        publish(degrees, fromHead)
    }
}
