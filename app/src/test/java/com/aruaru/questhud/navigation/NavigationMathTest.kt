package com.aruaru.questhud.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationMathTest {
    @Test
    fun destinationRoundTripPreservesBearingAndDistance() {
        val origin = GeoPoint(35.6812, 139.7671)
        val target = destinationPoint(origin, bearingDegrees = 330.0, distanceMeters = 240.0)

        assertTrue(distanceMeters(origin, target) in 239..240)
        assertTrue(initialBearingDegrees(origin, target) in 329..330)
    }

    @Test
    fun headingLabelsWrapAcrossNorth() {
        assertEquals("N", headingLabel(359))
        assertEquals("NE", headingLabel(44))
        assertEquals("W", headingLabel(-90))
        assertEquals(5, normalizeDegrees(365))
    }

    @Test
    fun coordinateEventLocationsAreParsedLocally() {
        assertEquals(GeoPoint(35.6812, 139.7671), parseCoordinateLocation("35.6812, 139.7671"))
        assertEquals(GeoPoint(-33.8688, 151.2093), parseCoordinateLocation("geo:-33.8688,151.2093?q=ignored"))
    }

    @Test
    fun invalidOrFreeFormLocationsRequireGeocoding() {
        assertEquals(null, parseCoordinateLocation("Tokyo Station"))
        assertEquals(null, parseCoordinateLocation("91, 181"))
        assertEquals(null, parseCoordinateLocation("35.6"))
    }
}
