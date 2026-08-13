package com.aruaru.questhud.skin

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassSkinImporterTest {
    @Test
    fun `install accepts a file exactly at the byte limit`() {
        withTempDirectory { directory ->
            val target = directory.resolve("skin.png")
            val payload = ByteArray(32) { it.toByte() }
            val installer = installer(
                directory = directory,
                target = target,
                maxBytes = payload.size.toLong(),
            )

            val installed = installer.install(ByteArrayInputStream(payload))

            assertEquals(target, installed)
            assertArrayEquals(payload, target.readBytes())
            assertNoStagedFiles(directory)
        }
    }

    @Test
    fun `oversized input is stopped before validation and preserves the existing skin`() {
        withTempDirectory { directory ->
            val target = directory.resolve("skin.png").apply { writeText("previous") }
            var validated = false
            var committed = false
            val installer = installer(
                directory = directory,
                target = target,
                maxBytes = 4,
                validator = StagedFileValidator { validated = true },
                committer = StagedFileCommitter { _, _ -> committed = true },
            )

            val error = assertThrows(CompassSkinImportException::class.java) {
                installer.install(ByteArrayInputStream(ByteArray(5)))
            }

            assertEquals("Skin must be 10 MB or smaller", error.message)
            assertFalse(validated)
            assertFalse(committed)
            assertEquals("previous", target.readText())
            assertNoStagedFiles(directory)
        }
    }

    @Test
    fun `validation failure preserves the existing skin and removes the staged file`() {
        withTempDirectory { directory ->
            val target = directory.resolve("skin.png").apply { writeText("previous") }
            var committed = false
            val installer = installer(
                directory = directory,
                target = target,
                validator = StagedFileValidator { throw CompassSkinImportException("invalid image") },
                committer = StagedFileCommitter { _, _ -> committed = true },
            )

            val error = assertThrows(CompassSkinImportException::class.java) {
                installer.install(ByteArrayInputStream("replacement".toByteArray()))
            }

            assertEquals("invalid image", error.message)
            assertFalse(committed)
            assertEquals("previous", target.readText())
            assertNoStagedFiles(directory)
        }
    }

    @Test
    fun `commit failure is surfaced and staged data is removed`() {
        withTempDirectory { directory ->
            val target = directory.resolve("skin.png").apply { writeText("previous") }
            val installer = installer(
                directory = directory,
                target = target,
                committer = StagedFileCommitter { _, _ -> throw IOExceptionForTest() },
            )

            assertThrows(IOExceptionForTest::class.java) {
                installer.install(ByteArrayInputStream("replacement".toByteArray()))
            }

            assertEquals("previous", target.readText())
            assertNoStagedFiles(directory)
        }
    }

    private fun installer(
        directory: File,
        target: File,
        maxBytes: Long = 1_024,
        validator: StagedFileValidator = StagedFileValidator { assertTrue(it.isFile) },
        committer: StagedFileCommitter = StagedFileCommitter { staged, destination ->
            staged.copyTo(destination, overwrite = true)
        },
    ) = BoundedFileInstaller(directory, target, maxBytes, validator, committer)

    private fun assertNoStagedFiles(directory: File) {
        assertTrue(directory.listFiles().orEmpty().none { it.name.startsWith(".compass-skin-") })
    }

    private inline fun withTempDirectory(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("quest-hud-skin-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }

    private class IOExceptionForTest : Exception()
}
