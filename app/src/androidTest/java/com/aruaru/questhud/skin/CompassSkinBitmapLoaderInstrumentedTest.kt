package com.aruaru.questhud.skin

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompassSkinBitmapLoaderInstrumentedTest {
    @Test
    fun loadsASampledBitmapAndPreservesTheRevisionKey() {
        withPng(width = 2_048, height = 256) { file ->
            val request = CompassSkinBitmapRequest(
                file = file,
                revision = 7,
                targetWidthPx = 256,
                targetHeightPx = 32,
            )

            val result = runBlocking { CompassSkinBitmapLoader().load(request) }
            assertTrue(result is CompassSkinBitmapLoadResult.Loaded)
            result as CompassSkinBitmapLoadResult.Loaded
            try {
                assertEquals(request, result.request)
                assertEquals(8, result.inSampleSize)
                assertEquals(256, result.bitmap.width)
                assertEquals(32, result.bitmap.height)
            } finally {
                result.bitmap.recycle()
            }
        }
    }

    @Test
    fun convertsDecoderOutOfMemoryToAnUnavailableResult() {
        val request = CompassSkinBitmapRequest(
            file = File("unused.png"),
            revision = 0,
            targetWidthPx = 480,
            targetHeightPx = 64,
        )
        val loader = CompassSkinBitmapLoader(
            dispatcher = Dispatchers.Unconfined,
            decoder = CompassSkinBitmapDecoder { throw OutOfMemoryError("simulated") },
        )

        val result = runBlocking { loader.load(request) }

        assertEquals(
            CompassSkinBitmapLoadResult.Unavailable(
                request = request,
                reason = CompassSkinBitmapFailure.OUT_OF_MEMORY,
            ),
            result,
        )
    }

    @Test
    fun cancellationDuringDecodeRecyclesTheUndeliveredBitmap() {
        val request = CompassSkinBitmapRequest(
            file = File("unused.png"),
            revision = 1,
            targetWidthPx = 480,
            targetHeightPx = 64,
        )
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        var decodedBitmap: Bitmap? = null
        val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try {
            val loader = CompassSkinBitmapLoader(
                dispatcher = dispatcher,
                decoder = CompassSkinBitmapDecoder {
                    val bitmap = Bitmap.createBitmap(480, 64, Bitmap.Config.ARGB_8888)
                    decodedBitmap = bitmap
                    started.countDown()
                    check(release.await(5, TimeUnit.SECONDS)) { "Decode release timed out" }
                    CompassSkinBitmapLoadResult.Loaded(
                        request = request,
                        bitmap = bitmap,
                        sourceWidth = 480,
                        sourceHeight = 64,
                        inSampleSize = 1,
                    )
                },
            )

            runBlocking {
                val job = launch(start = CoroutineStart.UNDISPATCHED) { loader.load(request) }
                assertTrue("Decoder did not start", started.await(5, TimeUnit.SECONDS))
                job.cancel()
                release.countDown()
                job.join()
            }

            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (decodedBitmap?.isRecycled == false && System.nanoTime() < deadline) {
                Thread.sleep(10)
            }
            assertTrue("Cancelled decode bitmap was not recycled", decodedBitmap?.isRecycled == true)
        } finally {
            release.countDown()
            dispatcher.close()
            decodedBitmap?.takeUnless(Bitmap::isRecycled)?.recycle()
        }
    }

    private inline fun withPng(
        width: Int,
        height: Int,
        block: (File) -> Unit,
    ) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File.createTempFile("compass-skin-loader-", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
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
