package com.aruaru.questhud.skin

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

internal object CompassSkinPolicy {
    const val FILE_NAME = "compass_skin.png"
    const val MAX_BYTES = 10L * 1024L * 1024L
    const val MIN_WIDTH = 480
    const val MIN_HEIGHT = 64
    const val MAX_DIMENSION = 8_192
    const val MAX_PIXELS = 8_388_608L
}

internal class CompassSkinImporter(
    private val contentResolver: ContentResolver,
    filesDirectory: File,
) {
    private val target = filesDirectory.resolve(CompassSkinPolicy.FILE_NAME)
    private val installer = BoundedFileInstaller(
        directory = filesDirectory,
        target = target,
        maxBytes = CompassSkinPolicy.MAX_BYTES,
        validator = AndroidCompassSkinValidator,
        committer = AtomicFileCommitter,
    )

    @Synchronized
    fun import(uri: Uri): File {
        val mimeType = contentResolver.getType(uri)
        if (mimeType != null && !mimeType.equals(PNG_MIME_TYPE, ignoreCase = true)) {
            throw CompassSkinImportException("Choose a PNG image")
        }

        return contentResolver.openInputStream(uri).use { input ->
            if (input == null) {
                throw CompassSkinImportException("Unable to open the selected image")
            }
            installer.install(input)
        }
    }

    private companion object {
        const val PNG_MIME_TYPE = "image/png"
    }
}

internal fun interface StagedFileValidator {
    fun validate(file: File)
}

internal fun interface StagedFileCommitter {
    fun commit(staged: File, target: File)
}

internal class BoundedFileInstaller(
    private val directory: File,
    private val target: File,
    private val maxBytes: Long,
    private val validator: StagedFileValidator,
    private val committer: StagedFileCommitter,
) {
    fun install(input: InputStream): File {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Unable to prepare app storage")
        }

        val staged = File.createTempFile(".compass-skin-", ".tmp", directory)
        try {
            FileOutputStream(staged).use { output ->
                copyBounded(input, output, maxBytes)
                output.fd.sync()
            }
            validator.validate(staged)
            committer.commit(staged, target)
            return target
        } finally {
            staged.delete()
        }
    }
}

internal fun copyBounded(
    input: InputStream,
    output: FileOutputStream,
    maxBytes: Long,
): Long {
    require(maxBytes >= 0) { "maxBytes must not be negative" }
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        if (copied > maxBytes - count) {
            throw CompassSkinImportException("Skin must be 10 MB or smaller")
        }
        output.write(buffer, 0, count)
        copied += count
    }
    return copied
}

internal object AndroidCompassSkinValidator : StagedFileValidator {
    override fun validate(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)

        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 || bounds.outMimeType != "image/png") {
            throw CompassSkinImportException("The selected file is not a decodable PNG")
        }
        if (width > CompassSkinPolicy.MAX_DIMENSION || height > CompassSkinPolicy.MAX_DIMENSION) {
            throw CompassSkinImportException("Skin dimensions must not exceed 8192 px")
        }
        if (width.toLong() * height.toLong() > CompassSkinPolicy.MAX_PIXELS) {
            throw CompassSkinImportException("Skin must not exceed 8 megapixels")
        }
        if (width < CompassSkinPolicy.MIN_WIDTH || height < CompassSkinPolicy.MIN_HEIGHT) {
            throw CompassSkinImportException("Skin must be at least 480 × 64 px")
        }

        val bitmap = try {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
            )
        } catch (error: OutOfMemoryError) {
            throw CompassSkinImportException("The selected PNG is too complex to decode", error)
        } ?: throw CompassSkinImportException("The selected PNG could not be decoded")

        try {
            if (!bitmap.hasAlpha()) {
                throw CompassSkinImportException("Use a PNG with an alpha channel")
            }
        } finally {
            bitmap.recycle()
        }
    }
}

internal object AtomicFileCommitter : StagedFileCommitter {
    override fun commit(staged: File, target: File) {
        val atomicFile = AtomicFile(target)
        val output = atomicFile.startWrite()
        try {
            staged.inputStream().use { input -> input.copyTo(output) }
            atomicFile.finishWrite(output)
        } catch (error: Throwable) {
            runCatching { atomicFile.failWrite(output) }
                .exceptionOrNull()
                ?.let(error::addSuppressed)
            throw error
        }
    }
}

internal class CompassSkinImportException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)
