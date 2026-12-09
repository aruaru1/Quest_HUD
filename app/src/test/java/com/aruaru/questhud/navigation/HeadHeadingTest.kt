package com.aruaru.questhud.navigation

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadHeadingTest {
    /** Quaternion (x, y, z, w) for a rotation of [degrees] about the axis (ax, ay, az). */
    private fun axisAngle(ax: Float, ay: Float, az: Float, degrees: Double): FloatArray {
        val half = Math.toRadians(degrees) / 2.0
        val s = sin(half).toFloat()
        return floatArrayOf(ax * s, ay * s, az * s, cos(half).toFloat())
    }

    /** Hamilton product a * b, both (x, y, z, w). */
    private fun multiply(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
        a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
        a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
        a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2],
    )

    private fun yaw(q: FloatArray): Double? = headYawDegrees(q[0], q[1], q[2], q[3])

    @Test
    fun identityLooksAtZeroYaw() {
        assertEquals(0.0, yaw(floatArrayOf(0f, 0f, 0f, 1f))!!, 1e-6)
    }

    @Test
    fun turningRightIncreasesYawClockwise() {
        // Turning right is a negative (clockwise from above) rotation about +Y.
        assertEquals(90.0, yaw(axisAngle(0f, 1f, 0f, -90.0))!!, 1e-3)
        assertEquals(270.0, yaw(axisAngle(0f, 1f, 0f, 90.0))!!, 1e-3)
        assertEquals(180.0, yaw(axisAngle(0f, 1f, 0f, 180.0))!!, 1e-3)
        assertEquals(315.0, yaw(axisAngle(0f, 1f, 0f, 45.0))!!, 1e-3)
    }

    @Test
    fun pitchAndRollDoNotChangeYaw() {
        val turnRight30 = axisAngle(0f, 1f, 0f, -30.0)
        val lookDown40 = axisAngle(1f, 0f, 0f, -40.0)
        val tilt25 = axisAngle(0f, 0f, 1f, 25.0)
        // Yaw first (world), then pitch and roll in the head's frame.
        val pose = multiply(multiply(turnRight30, lookDown40), tilt25)
        assertEquals(30.0, yaw(pose)!!, 1e-3)
    }

    @Test
    fun unnormalizedQuaternionIsAccepted() {
        val q = axisAngle(0f, 1f, 0f, -60.0).map { it * 3f }.toFloatArray()
        assertEquals(60.0, yaw(q)!!, 1e-3)
    }

    @Test
    fun lookingStraightUpOrZeroQuaternionHasNoYaw() {
        assertNull(yaw(axisAngle(1f, 0f, 0f, 90.0)))
        assertNull(headYawDegrees(0f, 0f, 0f, 0f))
    }

    @Test
    fun wrapKeepsAnglesInRange() {
        assertEquals(350.0, wrapDegrees(-10.0), 1e-9)
        assertEquals(10.0, wrapDegrees(370.0), 1e-9)
        assertEquals(0.0, wrapDegrees(720.0), 1e-9)
        assertEquals(359.5, wrapDegrees(-0.5), 1e-9)
    }

    @Test
    fun offsetAndHeadingWrapAroundNorth() {
        val offset = northOffsetDegrees(sensorHeadingDegrees = 10, headYawDegrees = 350.0)
        assertEquals(20.0, offset, 1e-9)
        assertEquals(10, headHeadingDegrees(offset, 350.0))
        assertEquals(30, headHeadingDegrees(offset, 10.0))
        assertEquals(0, headHeadingDegrees(offset, 340.0))
        assertEquals(0, headHeadingDegrees(0.0, 359.6))
    }

    @Test
    fun routerUsesSensorUntilHeadYawArrives() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }

        router.onSensorHeading(90)
        router.onHeadYaw(0.0)
        router.onHeadYaw(30.0)
        // The tethered sensor no longer moves the compass while the head drives it.
        router.onSensorHeading(200)
        router.onHeadYaw(300.0)

        assertEquals(listOf(90 to false, 90 to true, 120 to true, 30 to true), published)
        assertTrue(router.headActive)
    }

    @Test
    fun routerWithoutSensorStartsRelativeAndAlignsWhenSensorAppears() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }

        router.onHeadYaw(45.0)
        router.onHeadYaw(55.0)
        router.onSensorHeading(180)
        router.onHeadYaw(65.0)

        assertEquals(listOf(0 to true, 10 to true, 190 to true), published)
    }

    @Test
    fun recalibrateRealignsToLatestSensorHeading() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }

        router.onSensorHeading(0)
        router.onHeadYaw(0.0)
        router.onHeadYaw(90.0)
        router.onSensorHeading(270)
        router.recalibrate()
        router.onHeadYaw(100.0)

        assertEquals(listOf(0 to false, 0 to true, 90 to true, 270 to true, 280 to true), published)
    }

    @Test
    fun routerFallsBackToSensorWhenHeadStops() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }

        router.onSensorHeading(40)
        router.onHeadYaw(0.0)
        router.onHeadYaw(20.0)
        router.onHeadUnavailable()
        router.onSensorHeading(41)

        assertFalse(router.headActive)
        assertEquals(listOf(40 to false, 40 to true, 60 to true, 40 to false, 41 to false), published)
    }

    @Test
    fun nonFiniteQuaternionHasNoYaw() {
        assertNull(headYawDegrees(Float.NaN, 0f, 0f, 1f))
        assertNull(headYawDegrees(0f, Float.NaN, 0f, Float.NaN))
        assertNull(headYawDegrees(Float.POSITIVE_INFINITY, 0f, 0f, 1f))
        assertNull(headYawDegrees(0f, Float.NEGATIVE_INFINITY, 0f, 1f))
    }

    @Test
    fun routerSkipsNonFiniteYawAndKeepsLastGoodHeading() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }
        router.onSensorHeading(90)
        router.onHeadYaw(0.0)
        val before = published.toList()

        router.onHeadYaw(Double.NaN)
        router.onHeadYaw(Double.POSITIVE_INFINITY)
        router.onHeadYaw(Double.NEGATIVE_INFINITY)

        assertEquals(before, published)
        router.onHeadYaw(10.0)
        assertEquals(100 to true, published.last())
    }

    @Test
    fun declinationTurnsMagneticHeadingToTrueNorth() {
        // Seoul is about 8° west: magnetic north reads 352° true.
        assertEquals(352.0, applyDeclination(0.0, -8.0), 1e-9)
        assertEquals(7.5, applyDeclination(359.0, 8.5), 1e-9)
        assertEquals(90.0, applyDeclination(90.0, 0.0), 1e-9)
    }

    @Test
    fun declinationArrivingAfterCalibrationShiftsHeadHeadingWithoutRecalibrating() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }
        router.onSensorHeading(90)
        router.onHeadYaw(0.0)
        assertEquals(90 to true, published.last())

        router.setDeclination(-8.0)
        assertEquals(82 to true, published.last())

        router.onHeadYaw(20.0)
        assertEquals(102 to true, published.last())
        // A later magnetic sensor reading must not re-add or drop the correction.
        router.onSensorHeading(110)
        router.onHeadYaw(20.0)
        assertEquals(102 to true, published.last())
    }

    @Test
    fun declinationAlsoCorrectsSensorFallback() {
        val published = mutableListOf<Pair<Int, Boolean>>()
        val router = HeadingRouter { degrees, fromHead -> published += degrees to fromHead }
        router.setDeclination(-8.0)
        router.onSensorHeading(4)
        assertEquals(356 to false, published.last())
        router.setDeclination(Double.NaN)
        assertEquals(356 to false, published.last())
    }
}
