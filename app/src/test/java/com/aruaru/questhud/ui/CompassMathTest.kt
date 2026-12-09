package com.aruaru.questhud.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassMathTest {
    @Test
    fun relativeBearingWrapsAcrossNorth() {
        assertEquals(20, relativeBearingDegrees(350, 10))
        assertEquals(-20, relativeBearingDegrees(10, 350))
    }

    @Test
    fun labelsUseNormalizedCardinalBearings() {
        assertEquals("N", compassLabel(360))
        assertEquals("NW", compassLabel(-45))
        assertEquals(null, compassLabel(10))
    }

    @Test
    fun targetMarkerClampsToRibbonEdgesAndPreservesTurnDirection() {
        assertEquals(CompassTargetMarker(-60, -1), compassTargetMarker(-120, halfSpan = 60))
        assertEquals(CompassTargetMarker(60, 1), compassTargetMarker(95, halfSpan = 60))
        assertEquals(CompassTargetMarker(25, 0), compassTargetMarker(25, halfSpan = 60))
    }

    @Test
    fun drawersOpenTowardCenterAndCloseTowardEdges() {
        assertEquals(true, drawerExpandedAfterDrag(isLeftDrawer = true, isExpanded = false, dragDistance = 50f))
        assertEquals(false, drawerExpandedAfterDrag(isLeftDrawer = true, isExpanded = true, dragDistance = -50f))
        assertEquals(true, drawerExpandedAfterDrag(isLeftDrawer = false, isExpanded = false, dragDistance = -50f))
        assertEquals(false, drawerExpandedAfterDrag(isLeftDrawer = false, isExpanded = true, dragDistance = 50f))
        assertEquals(true, drawerExpandedAfterDrag(isLeftDrawer = true, isExpanded = true, dragDistance = 10f))
    }

    @Test
    fun squareMiniMapMarkerStaysInsideTheFrame() {
        val half = 60f
        val margin = 13f
        listOf(0, 45, 90, 135, -45, -135, 180).forEach { degrees ->
            val point = squareMiniMapMarker(degrees, distanceMeters = 10_000, rangeMeters = 250, halfSize = half, marginPx = margin)
            assertTrue(kotlin.math.abs(point.x) <= half - margin + 0.001f)
            assertTrue(kotlin.math.abs(point.y) <= half - margin + 0.001f)
        }
        val ahead = squareMiniMapMarker(0, distanceMeters = 125, rangeMeters = 250, halfSize = half, marginPx = margin)
        assertEquals(0f, ahead.x, 0.001f)
        assertEquals(-30f, ahead.y, 0.001f)
        // A diagonal target can use the corner area that a circular map would waste.
        val corner = squareMiniMapMarker(45, distanceMeters = 200, rangeMeters = 250, halfSize = half, marginPx = margin)
        assertTrue(kotlin.math.hypot(corner.x, corner.y) > half * 0.8f)
    }

    @Test
    fun headingUpMiniMapPutsNorthWhereNorthIs() {
        val half = 50f
        val inset = 10f
        fun north(heading: Int) = miniMapNorthPoint(heading, half, inset)
        assertPoint(0f, -40f, north(0)) // facing north: N at the top
        assertPoint(-40f, 0f, north(90)) // facing east: N on the left
        assertPoint(0f, 40f, north(180)) // facing south: N at the bottom
        assertPoint(40f, 0f, north(270)) // facing west: N on the right
        assertPoint(-40f, -40f, north(45)) // facing north-east: top-left corner
    }

    @Test
    fun squareEdgePointStaysOnTheInsetSquare() {
        for (degrees in -180..180 step 7) {
            val point = squareEdgePoint(degrees, halfSize = 50f, insetPx = 10f)
            val edge = maxOf(kotlin.math.abs(point.x), kotlin.math.abs(point.y))
            assertEquals(40f, edge, 1e-3f)
        }
    }

    private fun assertPoint(x: Float, y: Float, actual: MiniMapPoint) {
        assertEquals(x, actual.x, 1e-3f)
        assertEquals(y, actual.y, 1e-3f)
    }
}
