package com.aruaru.questhud.data

import android.content.Context
import android.content.ContextWrapper
import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.conversation.SourceReviewState
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AtomicLocalWorkspaceStorageInstrumentedTest {
    @Test fun interruptedAtomicWriteRestoresPreviousFileAndCorruptionIsNotOverwritten() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.noBackupFilesDir, "atomic-workspace-test").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getNoBackupFilesDir() = folder }
        val storage = AtomicLocalWorkspaceStorage(isolated)
        val target = File(folder, "local-workspace-v1.bin")
        try {
            storage.write(LocalWorkspaceSnapshot(SourceReviewState(input = "이전 원문")))
            val atomic = AtomicFile(target)
            // Simulate process interruption: close an incomplete new write without finishWrite/failWrite.
            atomic.startWrite().use { it.write(byteArrayOf(1, 2, 3)); it.fd.sync() }
            assertEquals("이전 원문", AtomicLocalWorkspaceStorage(isolated).read().review.input)
            target.writeBytes(byteArrayOf(1, 2, 3))
            assertThrows(Exception::class.java) { storage.read() }
            assertArrayEquals(byteArrayOf(1, 2, 3), target.readBytes())
            assertEquals(context.noBackupFilesDir.canonicalPath, folder.parentFile!!.canonicalPath)
        } finally { folder.deleteRecursively() }
    }
}
