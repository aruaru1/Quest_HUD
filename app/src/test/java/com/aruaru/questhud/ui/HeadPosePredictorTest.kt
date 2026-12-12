package com.aruaru.questhud.ui

import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import com.aruaru.questhud.navigation.headYawDegrees
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadPosePredictorTest {
    private val ms = 1_000_000L

    /** Turned [degrees] to the right, like [headYawDegrees] counts. */
    private fun yawPose(degrees: Double, x: Float = 0f): Pose {
        val half = Math.toRadians(-degrees) / 2
        return Pose(Vector3(x, 0f, 0f), Quaternion(0f, sin(half).toFloat(), 0f, cos(half).toFloat()))
    }

    private fun yaw(pose: Pose): Double {
        val q = pose.rotation
        val degrees = headYawDegrees(q.x, q.y, q.z, q.w)!!
        return if (degrees > 180) degrees - 360 else degrees
    }

    @Test
    fun noSampleNoPose() {
        assertNull(HeadPosePredictor().predict(0))
    }

    /** Replays the library's timing: sampled every ~22 ms, seen 21 ms later, drawn at 90 Hz. */
    @Test
    fun steadyTurnIsTrackedWithoutTheSawtoothOfRawSamples() {
        val speed = 100.0 // degrees per second
        val predictor = HeadPosePredictor()
        val rawErrors = mutableListOf<Double>()
        val predictedErrors = mutableListOf<Double>()
        var nextSample = 0L
        var raw = 0.0
        var frame = 0L
        while (frame < 1_500 * ms) {
            while (nextSample + 21 * ms <= frame) {
                raw = speed * nextSample / 1e9
                predictor.addSample(yawPose(raw), nextSample)
                nextSample += 22 * ms + (nextSample / ms % 3) * ms
            }
            if (frame > 300 * ms) {
                val actual = speed * frame / 1e9
                rawErrors += raw - actual
                predictedErrors += wrap(yaw(predictor.predict(frame)!!) - actual)
            }
            frame += 11_111_111L
        }
        assertTrue("raw ${rawErrors.max() - rawErrors.min()}", rawErrors.max() - rawErrors.min() > 1.5)
        assertTrue("predicted ${predictedErrors.maxOf { abs(it) }}", predictedErrors.all { abs(it) < 0.1 })
    }

    @Test
    fun noiseOfAStillHeadIsNotAmplified() {
        val predictor = HeadPosePredictor()
        for (i in 0 until 50) {
            val noisy = if (i % 2 == 0) 0.02 else -0.02
            predictor.addSample(yawPose(noisy), i * 22 * ms)
            assertEquals(noisy, yaw(predictor.predict(i * 22 * ms + 60 * ms)!!), 0.005)
        }
    }

    @Test
    fun predictionDistanceIsLimitedAndGapsForgetTheMotion() {
        val predictor = HeadPosePredictor()
        for (i in 0..10) predictor.addSample(yawPose(i * 2.0), i * 20 * ms)
        val limit = yaw(predictor.predict(200 * ms + 90 * ms)!!)
        assertEquals(limit, yaw(predictor.predict(5_000 * ms)!!), 0.01)
        predictor.addSample(yawPose(50.0), 1_000 * ms)
        assertEquals(50.0, yaw(predictor.predict(1_060 * ms)!!), 0.01)
    }

    @Test
    fun signFlippedQuaternionIsTheSameRotation() {
        val predictor = HeadPosePredictor()
        for (i in 0..10) {
            val pose = yawPose(i * 2.0)
            val q = pose.rotation
            val flipped = if (i % 2 == 0) pose else Pose(pose.translation, Quaternion(-q.x, -q.y, -q.z, -q.w))
            predictor.addSample(flipped, i * 20 * ms)
        }
        assertEquals(24.0, yaw(predictor.predict(240 * ms)!!), 0.1)
    }

    @Test
    fun brokenPoseIsIgnored() {
        val predictor = HeadPosePredictor()
        predictor.addSample(yawPose(10.0), 0)
        predictor.addSample(Pose(Vector3(Float.NaN, 0f, 0f), Quaternion(0f, Float.NaN, 0f, 1f)), 20 * ms)
        assertEquals(10.0, yaw(predictor.predict(40 * ms)!!), 0.01)
    }

    @Test
    fun movingHeadIsPredictedToo() {
        val predictor = HeadPosePredictor()
        for (i in 0..20) predictor.addSample(yawPose(0.0, x = i * 0.01f), i * 20 * ms)
        assertEquals(0.22f, predictor.predict(440 * ms)!!.translation.x, 0.002f)
    }

    @Test
    fun compassHoldsDuringATurnAndIsReleasedAfterIt() {
        val hold = TurnHold()
        var now = 0L
        var degrees = 350.0
        repeat(10) { assertFalse(hold.isTurning(degrees, now)); now += 33 }
        repeat(10) { degrees = (degrees + 3) % 360; assertTrue(hold.isTurning(degrees, now)); now += 33 }
        val stoppedAt = now
        while (hold.isTurning(degrees, now)) now += 33
        assertTrue("released after ${now - stoppedAt} ms", now - stoppedAt in 100..300)
    }

    private fun wrap(degrees: Double): Double = (degrees % 360 + 540) % 360 - 180
}
