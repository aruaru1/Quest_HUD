package com.aruaru.questhud.ui

import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Estimates where the head is at a given moment from the last few tracked poses.
 *
 * ARCore for Jetpack XR 1.0.0 samples the head pose, then waits 20 ms before it publishes it, and
 * only then takes the next one. A frame therefore sees a pose that is roughly 20 to 45 ms old, and
 * the age changes from frame to frame. While the head turns, a HUD put on that pose jumps back and
 * forth against the view. Extrapolating by the real age of the sample removes the varying part.
 *
 * Near stillness the prediction fades out, so tracking noise is not amplified.
 * Not thread-safe: call from one thread.
 */
class HeadPosePredictor {
    private var last: Pose? = null
    private var lastNanos = 0L
    private var angular = Vector3(0f, 0f, 0f) // rad/s, in the tracking space
    private var linear = Vector3(0f, 0f, 0f) // m/s

    fun reset() {
        last = null
        clearMotion()
    }

    /** Adds a tracked [pose] that was measured at [sampleNanos]. Older or repeated samples are ignored. */
    fun addSample(pose: Pose, sampleNanos: Long) {
        // One bad pose would otherwise stay in the smoothed motion.
        if (!isFinite(pose)) return
        val previous = last
        if (previous != null) {
            val gapNanos = sampleNanos - lastNanos
            if (gapNanos < MIN_GAP_NANOS) return
            if (gapNanos > MAX_GAP_NANOS) {
                clearMotion()
            } else {
                val seconds = gapNanos / 1e9f
                val measuredAngular = clampLength(
                    rotationVector(pose.rotation * previous.rotation.inverse) * (1f / seconds),
                    MAX_ANGULAR_SPEED,
                )
                val measuredLinear = clampLength(
                    (pose.translation - previous.translation) * (1f / seconds),
                    MAX_LINEAR_SPEED,
                )
                angular = angular * (1f - NEW_SAMPLE_WEIGHT) + measuredAngular * NEW_SAMPLE_WEIGHT
                linear = linear * (1f - NEW_SAMPLE_WEIGHT) + measuredLinear * NEW_SAMPLE_WEIGHT
            }
        }
        last = pose
        lastNanos = sampleNanos
    }

    /** The expected pose at [targetNanos], or null before the first sample. */
    fun predict(targetNanos: Long): Pose? {
        val pose = last ?: return null
        val ahead = (targetNanos - lastNanos).coerceIn(0L, MAX_AHEAD_NANOS) / 1e9f
        val angularSpeed = length(angular)
        val turn = angular * (ahead * fadeIn(angularSpeed, ANGULAR_STILL, ANGULAR_MOVING))
        val shift = linear * (ahead * fadeIn(length(linear), LINEAR_STILL, LINEAR_MOVING))
        return Pose(pose.translation + shift, fromRotationVector(turn) * pose.rotation)
    }

    private fun clearMotion() {
        angular = Vector3(0f, 0f, 0f)
        linear = Vector3(0f, 0f, 0f)
    }

    private companion object {
        const val MIN_GAP_NANOS = 1_000_000L
        const val MAX_GAP_NANOS = 150_000_000L
        const val MAX_AHEAD_NANOS = 90_000_000L
        const val NEW_SAMPLE_WEIGHT = 0.7f
        const val DEGREE = 0.017453293f
        const val MAX_ANGULAR_SPEED = 500f * DEGREE
        const val MAX_LINEAR_SPEED = 2f
        const val ANGULAR_STILL = 2f * DEGREE
        const val ANGULAR_MOVING = 10f * DEGREE
        const val LINEAR_STILL = 0.02f
        const val LINEAR_MOVING = 0.08f
    }
}

private fun isFinite(pose: Pose): Boolean = with(pose) {
    (translation.x + translation.y + translation.z).isFinite() &&
        (rotation.x + rotation.y + rotation.z + rotation.w).isFinite()
}

private fun length(v: Vector3): Float = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)

private fun clampLength(v: Vector3, max: Float): Vector3 {
    val length = length(v)
    return if (length > max) v * (max / length) else v
}

/** 0 at or below [from], 1 at or above [to], linear in between. */
private fun fadeIn(value: Float, from: Float, to: Float): Float = ((value - from) / (to - from)).coerceIn(0f, 1f)

/** Axis times angle (radians), the short way round. */
private fun rotationVector(q: Quaternion): Vector3 {
    val sign = if (q.w < 0f) -1f else 1f
    val sinHalf = sqrt(q.x * q.x + q.y * q.y + q.z * q.z)
    // For tiny turns angle / sin(half angle) is 2.
    val factor = if (sinHalf < 1e-6f) 2f else 2f * atan2(sinHalf, abs(q.w)) / sinHalf
    return Vector3(q.x, q.y, q.z) * (sign * factor)
}

private fun fromRotationVector(v: Vector3): Quaternion {
    val angle = length(v)
    if (angle < 1e-6f) return Quaternion.Identity
    val scale = sin(angle / 2f) / angle
    return Quaternion(v.x * scale, v.y * scale, v.z * scale, cos(angle / 2f))
}

/**
 * Decides when the compass may redraw if it should hold still while the head turns. It reports
 * turning from the yaw speed and stays that way until the head has been calm for a moment.
 */
class TurnHold {
    private var lastYaw: Double? = null
    private var lastMs = 0L
    private var calmSinceMs: Long? = null
    private var turning = false

    /** Feeds one yaw sample; true while the compass should keep its current heading. */
    fun isTurning(yawDegrees: Double, nowMs: Long): Boolean {
        val previous = lastYaw
        if (previous == null) {
            lastYaw = yawDegrees
            lastMs = nowMs
            return false
        }
        val elapsedMs = nowMs - lastMs
        if (elapsedMs < MIN_WINDOW_MS) return turning
        val change = ((yawDegrees - previous + 540.0) % 360.0) - 180.0
        val speed = abs(change) * 1000.0 / elapsedMs
        lastYaw = yawDegrees
        lastMs = nowMs
        if (speed > TURNING_DEGREES_PER_SECOND) {
            turning = true
            calmSinceMs = null
        } else if (turning) {
            val since = calmSinceMs ?: nowMs.also { calmSinceMs = it }
            if (nowMs - since >= CALM_MS) turning = false
        }
        return turning
    }

    private companion object {
        const val MIN_WINDOW_MS = 30L
        const val CALM_MS = 150L
        const val TURNING_DEGREES_PER_SECOND = 12.0
    }
}
