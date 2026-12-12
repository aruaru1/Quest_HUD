package com.aruaru.questhud.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HudPreferencesTest {
    @Test
    fun defaultsAreNormalScaleRailLeftAndMinimapBottomLeft() {
        val defaults = HudSettings()

        assertEquals(10, defaults.scaleTenths)
        assertEquals(1.0f, defaults.scale, 0f)
        assertEquals(HudSide.LEFT, defaults.railSide)
        assertEquals(HudSide.RIGHT, defaults.scheduleSide)
        assertEquals(HudSide.LEFT, defaults.minimapCorner)
        assertEquals(defaults, decodeHudSettings(null, null, null))
    }

    @Test
    fun scaleStepsByTenthsAndStaysWithinRange() {
        assertEquals(11, HudScale.step(10, 1))
        assertEquals(9, HudScale.step(10, -1))
        assertEquals(18, HudScale.step(18, 1))
        assertEquals(6, HudScale.step(6, -1))
        assertEquals(18, HudScale.step(40, 5))
        assertEquals(6, HudScale.clampTenths(0))
        var tenths = HudScale.DEFAULT_TENTHS
        repeat(20) { tenths = HudScale.step(tenths, 1) }
        assertEquals(1.8f, HudSettings(scaleTenths = tenths).scale, 0f)
        assertEquals("0.6×", HudScale.label(6))
        assertEquals("1.8×", HudScale.label(18))
    }

    @Test
    fun decodeClampsScaleAndIgnoresUnknownSides() {
        val restored = decodeHudSettings(scaleTenths = 25, railSide = "RIGHT", minimapCorner = "TOP")

        assertEquals(18, restored.scaleTenths)
        assertEquals(HudSide.RIGHT, restored.railSide)
        assertEquals(HudSide.LEFT, restored.scheduleSide)
        assertEquals(HudSide.LEFT, restored.minimapCorner)
        assertEquals(6, decodeHudSettings(2, null, null).scaleTenths)
    }

    @Test
    fun followModeDefaultsToViewLockAndRestoresKnownValues() {
        assertEquals(HudFollowMode.APP_FOLLOW, HudSettings().followMode)
        assertEquals(HudFollowMode.APP_FOLLOW, decodeHudSettings(null, null, null, followMode = null).followMode)
        assertEquals(HudFollowMode.APP_FOLLOW, decodeHudSettings(null, null, null, followMode = "SPIN").followMode)
        assertEquals(HudFollowMode.DEVICE_LOCK, decodeHudSettings(null, null, null, followMode = "DEVICE_LOCK").followMode)
        assertEquals(HudFollowMode.APP_FOLLOW, savedFollowMode(HudFollowMode.APP_FOLLOW_PREDICT))
        assertEquals(HudFollowMode.APP_FOLLOW, savedFollowMode(HudFollowMode.APP_FOLLOW_PREDICT_MORE))
        assertEquals(HudFollowMode.APP_FOLLOW_SMOOTH, savedFollowMode(HudFollowMode.APP_FOLLOW_SMOOTH))
        assertEquals(false, decodeHudSettings(null, null, null).holdCompassWhileTurning)
        assertEquals(true, decodeHudSettings(null, null, null, holdCompassWhileTurning = true).holdCompassWhileTurning)
    }
}
