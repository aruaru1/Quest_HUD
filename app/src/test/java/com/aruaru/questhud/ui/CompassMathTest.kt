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
}
