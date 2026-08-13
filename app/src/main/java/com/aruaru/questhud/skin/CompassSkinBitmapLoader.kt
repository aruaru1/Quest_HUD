package com.aruaru.questhud.skin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Identifies one render of a skin.
 *
 * [revision] is intentionally part of data-class identity. The importer installs every skin at
 * the same path, so callers must increment the revision after a successful replacement and use
 * this request as the key for their asynchronous UI load.
 */
internal data class CompassSkinBitmapRequest(
    val file: File,
    val revision: Long,
    val targetWidthPx: Int,
    val targetHeightPx: Int,
) {
    init {
        require(revision >= 0L) { "revision must not be negative" }
        require(targetWidthPx > 0) { "targetWidthPx must be positive" }
        require(targetHeightPx > 0) { "targetHeightPx must be positive" }
    }
}

internal sealed interface CompassSkinBitmapLoadResult {
    val request: CompassSkinBitmapRequest

    /** The caller owns [bitmap] after this result is returned. */
    data class Loaded(
        override val request: CompassSkinBitmapRequest,
        val bitmap: Bitmap,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val inSampleSize: Int,
    ) : CompassSkinBitmapLoadResult

    data class Unavailable(
        override val request: CompassSkinBitmapRequest,
        val reason: CompassSkinBitmapFailure,
    ) : CompassSkinBitmapLoadResult
}

internal enum class CompassSkinBitmapFailure {
    MISSING_FILE,
    INVALID_IMAGE,
    OUT_OF_POLICY_BOUNDS,
    DECODE_FAILED,
    OUT_OF_MEMORY,
}

internal fun interface CompassSkinBitmapDecoder {
    fun decode(request: CompassSkinBitmapRequest): CompassSkinBitmapLoadResult
}

/**
 * Loads a display-sized skin on [dispatcher]. This class deliberately does not cache Bitmaps:
 * the UI owns the returned image and request identity (including revision) controls reloads.
 */
internal class CompassSkinBitmapLoader(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val decoder: CompassSkinBitmapDecoder = AndroidCompassSkinBitmapDecoder,
) {
    suspend fun load(request: CompassSkinBitmapRequest): CompassSkinBitmapLoadResult =
        suspendCancellableCoroutine { continuation ->
            CoroutineScope(continuation.context).launch(dispatcher) {
                if (!continuation.isActive) return@launch
                val result = try {
                    decoder.decode(request)
                } catch (_: OutOfMemoryError) {
                    CompassSkinBitmapLoadResult.Unavailable(
                        request = request,
                        reason = CompassSkinBitmapFailure.OUT_OF_MEMORY,
                    )
                }

                if (!continuation.isActive) {
                    recycleLoaded(result)
                    return@launch
                }
                // The cancellation callback owns the narrow race between resume and delivery.
                // Once load returns normally, ownership transfers to the caller.
                continuation.resume(result) { _, cancelledResult, _ ->
                    recycleLoaded(cancelledResult)
                }
            }
        }
}

private fun recycleLoaded(result: CompassSkinBitmapLoadResult) {
    (result as? CompassSkinBitmapLoadResult.Loaded)?.bitmap?.recycle()
}

internal object AndroidCompassSkinBitmapDecoder : CompassSkinBitmapDecoder {
    override fun decode(request: CompassSkinBitmapRequest): CompassSkinBitmapLoadResult {
        if (!request.file.isFile) return request.unavailable(CompassSkinBitmapFailure.MISSING_FILE)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            BitmapFactory.decodeFile(request.file.absolutePath, bounds)
        } catch (_: OutOfMemoryError) {
            return request.unavailable(CompassSkinBitmapFailure.OUT_OF_MEMORY)
        } catch (_: Exception) {
            return request.unavailable(CompassSkinBitmapFailure.DECODE_FAILED)
        }

        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        if (sourceWidth <= 0 || sourceHeight <= 0 || bounds.outMimeType != PNG_MIME_TYPE) {
            return request.unavailable(CompassSkinBitmapFailure.INVALID_IMAGE)
        }
        if (
            sourceWidth > CompassSkinPolicy.MAX_DIMENSION ||
            sourceHeight > CompassSkinPolicy.MAX_DIMENSION ||
            sourceWidth.toLong() * sourceHeight.toLong() > CompassSkinPolicy.MAX_PIXELS
        ) {
            return request.unavailable(CompassSkinBitmapFailure.OUT_OF_POLICY_BOUNDS)
        }

        var sampleSize = calculateCompassSkinInSampleSize(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetWidth = request.targetWidthPx,
            targetHeight = request.targetHeightPx,
        )
        repeat(MAX_DECODE_ATTEMPTS) { attempt ->
            var ranOutOfMemory = false
            val bitmap = try {
                BitmapFactory.decodeFile(
                    request.file.absolutePath,
                    BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        inSampleSize = sampleSize
                        inScaled = false
                    },
                )
            } catch (_: OutOfMemoryError) {
                ranOutOfMemory = true
                null
            } catch (_: Exception) {
                return request.unavailable(CompassSkinBitmapFailure.DECODE_FAILED)
            }

            if (bitmap != null) {
                if (!bitmap.hasAlpha()) {
                    bitmap.recycle()
                    return request.unavailable(CompassSkinBitmapFailure.INVALID_IMAGE)
                }
                return CompassSkinBitmapLoadResult.Loaded(
                    request = request,
                    bitmap = bitmap,
                    sourceWidth = sourceWidth,
                    sourceHeight = sourceHeight,
                    inSampleSize = sampleSize,
                )
            }

            if (!ranOutOfMemory) {
                return request.unavailable(CompassSkinBitmapFailure.DECODE_FAILED)
            }

            if (attempt < MAX_DECODE_ATTEMPTS - 1) {
                sampleSize = nextSampleSize(sampleSize)
            }
        }

        return request.unavailable(CompassSkinBitmapFailure.OUT_OF_MEMORY)
    }

    private const val PNG_MIME_TYPE = "image/png"
    private const val MAX_DECODE_ATTEMPTS = 3
}

private fun CompassSkinBitmapRequest.unavailable(
    reason: CompassSkinBitmapFailure,
) = CompassSkinBitmapLoadResult.Unavailable(this, reason)

private fun nextSampleSize(current: Int): Int =
    if (current > Int.MAX_VALUE / 2) Int.MAX_VALUE else current * 2

/**
 * Returns the largest power-of-two sample that keeps both decoded dimensions at least as large
 * as the requested render. BitmapFactory may then use substantially less memory than a full-size
 * decode while avoiding unnecessary upscaling in either axis.
 */
internal fun calculateCompassSkinInSampleSize(
    sourceWidth: Int,
    sourceHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
): Int {
    require(sourceWidth > 0) { "sourceWidth must be positive" }
    require(sourceHeight > 0) { "sourceHeight must be positive" }
    require(targetWidth > 0) { "targetWidth must be positive" }
    require(targetHeight > 0) { "targetHeight must be positive" }

    var sampleSize = 1
    while (sampleSize <= Int.MAX_VALUE / 2) {
        val next = sampleSize * 2
        if (sourceWidth / next < targetWidth || sourceHeight / next < targetHeight) break
        sampleSize = next
    }
    return sampleSize
}
