package com.aruaru.questhud.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HudSpaceAndFitTest {
    @Test
    fun onlyOrdinaryAndroidAllowsLiveSpeech() {
        assertEquals(true, liveSpeechAllowed(hasSession = false, xrDevice = false, spatialContentEnabled = false))
        assertEquals(false, liveSpeechAllowed(hasSession = true, xrDevice = false, spatialContentEnabled = false))
        assertEquals(false, liveSpeechAllowed(hasSession = false, xrDevice = true, spatialContentEnabled = false))
        assertEquals(false, liveSpeechAllowed(hasSession = true, xrDevice = true, spatialContentEnabled = true))
        assertEquals(false, liveSpeechAllowed(hasSession = false, xrDevice = false, spatialContentEnabled = true))
    }

    @Test
    fun deviceLockRunsInHomeSpaceAndAppFollowInFullSpace() {
        assertEquals(XrSpaceRequest.HOME_SPACE, xrSpaceRequestFor(HudFollowMode.DEVICE_LOCK, inFullSpace = true))
        assertNull(xrSpaceRequestFor(HudFollowMode.DEVICE_LOCK, inFullSpace = false))
        assertEquals(XrSpaceRequest.FULL_SPACE, xrSpaceRequestFor(HudFollowMode.APP_FOLLOW, inFullSpace = false))
        assertNull(xrSpaceRequestFor(HudFollowMode.APP_FOLLOW, inFullSpace = true))
        assertEquals(XrSpaceRequest.FULL_SPACE, xrSpaceRequestFor(HudFollowMode.APP_FOLLOW_SMOOTH, inFullSpace = false))
    }

    @Test
    fun defaultGeometryFitsTheNormalSizeOnly() {
        assertEquals(10, maxFittingScaleTenths())
    }

    @Test
    fun fitRoundsDownAndStaysInRange() {
        assertEquals(14, maxFittingScaleTenths(1000f, 500f, 1450f, 1000f))
        assertEquals(10, maxFittingScaleTenths(1000f, 1000f, 1000f, 1000f))
        assertEquals(HudScale.MIN_TENTHS, maxFittingScaleTenths(1000f, 1000f, 100f, 100f))
        assertEquals(HudScale.MAX_TENTHS, maxFittingScaleTenths(100f, 100f, 1000f, 1000f))
        assertEquals(HudScale.MIN_TENTHS, maxFittingScaleTenths(0f, 760f))
    }

    @Test
    fun smoothAppFollowClampsTheDrawnScaleToo() {
        val smooth = HudSettings(scaleTenths = 14, followMode = HudFollowMode.APP_FOLLOW_SMOOTH)
        assertEquals(maxFittingScaleTenths(), effectiveHudScaleTenths(smooth, inFullSpace = true))
    }

    @Test
    fun appFollowInFullSpaceClampsTheDrawnScaleButKeepsTheSavedOne() {
        val saved = HudSettings(scaleTenths = 14, followMode = HudFollowMode.APP_FOLLOW)
        assertEquals(10, effectiveHudScaleTenths(saved, inFullSpace = true))
        assertEquals(14, saved.scaleTenths)
        // Still waiting for Full Space: the flat window fits at any scale.
        assertEquals(14, effectiveHudScaleTenths(saved, inFullSpace = false))
        assertEquals(14, effectiveHudScaleTenths(saved.copy(followMode = HudFollowMode.DEVICE_LOCK), inFullSpace = true))
        assertEquals(8, effectiveHudScaleTenths(saved.copy(scaleTenths = 8), inFullSpace = true))
    }

    @Test
    fun resetViewRestoresSizeAndDeviceLockOnly() {
        val custom = HudSettings(
            scaleTenths = 16,
            railSide = HudSide.RIGHT,
            minimapCorner = HudSide.RIGHT,
            followMode = HudFollowMode.DEVICE_LOCK,
        )
        assertEquals(
            HudSettings(scaleTenths = 10, railSide = HudSide.RIGHT, minimapCorner = HudSide.RIGHT),
            resetHudView(custom),
        )
    }
}
