package com.aruaru.questhud.skin

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CompassSkinBitmapLoaderTest {
    @Test
    fun `sample size reduces an 8k ribbon to its display dimensions`() {
        assertEquals(
            16,
            calculateCompassSkinInSampleSize(
                sourceWidth = 8_192,
                sourceHeight = 1_024,
                targetWidth = 512,
                targetHeight = 64,
            ),
        )
    }

    @Test
    fun `sample size never undershoots either target dimension`() {
        assertEquals(
            4,
            calculateCompassSkinInSampleSize(
                sourceWidth = 4_096,
                sourceHeight = 512,
                targetWidth = 600,
                targetHeight = 100,
            ),
        )
    }

    @Test
    fun `sample size remains one when source is smaller than display`() {
        assertEquals(
            1,
            calculateCompassSkinInSampleSize(
                sourceWidth = 480,
                sourceHeight = 64,
                targetWidth = 960,
                targetHeight = 128,
            ),
        )
    }

    @Test
    fun `request revision invalidates an otherwise identical path and size`() {
        val first = request(revision = 1)
        val replacement = request(revision = 2)

        assertNotEquals(first, replacement)
        assertEquals(first.file, replacement.file)
        assertEquals(first.targetWidthPx, replacement.targetWidthPx)
        assertEquals(first.targetHeightPx, replacement.targetHeightPx)
    }

    @Test
    fun `request rejects an unusable render size`() {
        assertThrows(IllegalArgumentException::class.java) {
            request(revision = 0, targetWidth = 0)
        }
    }

    private fun request(
        revision: Long,
        targetWidth: Int = 512,
        targetHeight: Int = 64,
    ) = CompassSkinBitmapRequest(
        file = File("compass_skin.png"),
        revision = revision,
        targetWidthPx = targetWidth,
        targetHeightPx = targetHeight,
    )
}
