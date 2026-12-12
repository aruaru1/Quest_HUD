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
    fun everyHeadingShowsAbsoluteTicksAndAllInRangeDirectionAndNumberLabels() {
        val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        for (heading in 0 until 360) {
            val marks = compassMarks(heading, halfSpan = 60)
            val visible = (-60..60).map { (heading + it + 360) % 360 }
            assertEquals("Ticks at $heading", visible.filter { it % 10 == 0 },
                marks.filter { it.hasTick }.map { it.bearing })
            val expectedLabels = visible.mapNotNull { bearing ->
                when {
                    bearing % 45 == 0 -> directions[bearing / 45]
                    bearing % 30 == 0 -> bearing.toString()
                    else -> null
                }
            }
            assertEquals("Labels at $heading", expectedLabels, marks.mapNotNull { it.label })
            for (mark in marks) {
                val relative = relativeBearingDegrees(heading, mark.bearing)
                assertEquals(relative, mark.offsetDegrees)
                assertEquals(0, compassTargetMarker(relative, 60).turnDirection)
            }
            for (width in listOf(120f, 204f, 320f, 800f)) {
                val track = CompassTrack(width, 60)
                assertEquals(width / 2f, track.x(0), 0.001f)
                var right = 0f
                for (mark in marks.filter { it.label != null }) {
                    val x = track.x(mark.offsetDegrees)
                    val marker = compassTargetMarker(relativeBearingDegrees(heading, mark.bearing), 60)
                    assertEquals(track.x(marker.offsetDegrees), x, 0.001f)
                    assertTrue("Overlap at $heading, width $width", x - track.labelWidth / 2f >= right)
                    right = x + track.labelWidth / 2f
                    assertTrue("Clipped at $heading, width $width", right <= width)
                }
            }
        }
    }

    @Test
    fun northCrossesTheCenterContinuouslyAndAppearsOnce() {
        val track = CompassTrack(316f, 60)
        fun north(heading: Int) = compassMarks(heading, 60).single { it.bearing == 0 }
        assertEquals(160f, track.x(north(359).offsetDegrees), 0.001f)
        assertEquals(158f, track.x(north(0).offsetDegrees), 0.001f)
        assertEquals(156f, track.x(north(1).offsetDegrees), 0.001f)
        assertEquals(compassMarks(0, 60), compassMarks(360, 60))
        assertEquals(compassMarks(359, 60), compassMarks(-1, 60))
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
