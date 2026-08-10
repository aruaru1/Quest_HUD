package com.aruaru.questhud.ui

import org.junit.Assert.assertEquals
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
}
