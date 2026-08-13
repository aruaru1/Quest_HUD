package com.aruaru.questhud.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestNavigationResolutionTest {
    @Test
    fun startingNewResolutionInvalidatesPreviousResult() {
        val resolution = LatestNavigationResolution()
        val first = resolution.begin()
        val second = resolution.begin()

        assertFalse(resolution.isCurrent(first))
        assertTrue(resolution.isCurrent(second))
    }

    @Test
    fun cancellationInvalidatesPendingResult() {
        val resolution = LatestNavigationResolution()
        val pending = resolution.begin()

        assertTrue(resolution.cancel())
        assertFalse(resolution.isCurrent(pending))
        assertFalse(resolution.cancel())
    }

    @Test
    fun lateCompletionCannotFinishNewResolution() {
        val resolution = LatestNavigationResolution()
        val first = resolution.begin()
        val second = resolution.begin()

        resolution.finish(first)

        assertTrue(resolution.isCurrent(second))
        resolution.finish(second)
        assertFalse(resolution.isCurrent(second))
    }
}
