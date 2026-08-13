package com.aruaru.questhud.skin

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompassSkinValidatorInstrumentedTest {
    @Test
    fun acceptsMinimumSizePngWithAlpha() {
        withPng(width = 480, height = 64, hasAlpha = true) { file ->
            AndroidCompassSkinValidator.validate(file)
        }
    }

    @Test
    fun rejectsPngBelowMinimumDimensions() {
        withPng(width = 479, height = 64, hasAlpha = true) { file ->
            val error = assertThrows(CompassSkinImportException::class.java) {
                AndroidCompassSkinValidator.validate(file)
            }

            assertEquals("Skin must be at least 480 × 64 px", error.message)
        }
    }

    @Test
    fun rejectsPngWithoutAlphaChannel() {
        withPng(width = 480, height = 64, hasAlpha = false) { file ->
            val error = assertThrows(CompassSkinImportException::class.java) {
                AndroidCompassSkinValidator.validate(file)
            }

            assertEquals("Use a PNG with an alpha channel", error.message)
        }
    }

    private inline fun withPng(
        width: Int,
        height: Int,
        hasAlpha: Boolean,
        block: (File) -> Unit,
    ) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File.createTempFile("compass-skin-", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(if (hasAlpha) Color.TRANSPARENT else Color.BLACK)
            setHasAlpha(hasAlpha)
        }
        try {
            file.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            block(file)
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }
}
