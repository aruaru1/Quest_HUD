package com.aruaru.questhud.data

import com.aruaru.questhud.conversation.*
import com.aruaru.questhud.model.identity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import com.aruaru.questhud.R
import com.aruaru.questhud.ui.UiText
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LocalWorkspacePersistenceTest {
    private class Disk : LocalWorkspaceStorage {
        var bytes: ByteArray? = null
        var failRead = false
        var failWrite = false
        var uncertainWrite = false
        var writes = 0
        @Volatile var beforeWrite: (() -> Unit)? = null
        override fun read(): LocalWorkspaceSnapshot {
            if (failRead) throw IOException("test")
            return bytes?.let(LocalWorkspaceCodec::decode) ?: LocalWorkspaceSnapshot()
        }
        override fun write(snapshot: LocalWorkspaceSnapshot) {
            beforeWrite?.invoke()
            if (failWrite) throw IOException("test")
            bytes = LocalWorkspaceCodec.encode(snapshot); writes++
            if (uncertainWrite) throw LocalWorkspaceCommitUnknownException()
        }
    }
    private fun run(block: suspend CoroutineScope.(Disk) -> Unit) {
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { dispatcher ->
            runBlocking(dispatcher) { withTimeout(10_000) { block(Disk()) } }
        }
    }
    private suspend fun SourceReviewWorkspace.saved() { state.first { !it.busy } }
    private suspend fun ready(workspace: SourceReviewWorkspace) {
        workspace.saved()
        workspace.input("금요일까지 초안을 보내겠습니다."); workspace.saved()
        workspace.reviewText(); workspace.saved()
        workspace.addAction("초안 보내기", workspace.state.value.session!!.utterances.single().id); workspace.saved()
        workspace.decide(workspace.state.value.session!!.review!!.actionCandidates.single().id, true); workspace.saved()
    }

    @Test fun publishedSourceAndCompletionRestoreTogetherAndCannotDuplicate() = run { disk ->
        val first = SourceReviewWorkspace(disk, this)
        ready(first)
        first.requestConfirmation(); first.saved()
        first.publishConfirmed(); first.saved()
        val id = first.localQuests.value.single().identity
        first.completeLocal(id); first.saved()
        val fresh = SourceReviewWorkspace(disk, this); fresh.saved()
        assertEquals("금요일까지 초안을 보내겠습니다.", fresh.state.value.session!!.utterances.single().transcript)
        assertEquals(1, fresh.state.value.publishedCount)
        assertTrue(fresh.localQuests.value.single().completed)
        fresh.publishConfirmed(); fresh.saved()
        assertEquals(1, fresh.localQuests.value.size)
        fresh.editSource(fresh.state.value.session!!.utterances.single().id, "변경"); fresh.saved()
        assertNotNull(fresh.state.value.error)
    }

    @Test fun quickTaskSurvivesRestartAndKeepsTheOpenReview() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        val review = first.state.value.session
        var result: UiText? = UiText.of(R.string.source_review_busy)
        first.quickAdd("  우유 사기  ") { result = it }; first.saved()
        assertNull(result)
        first.quickAdd("우유 사기") { result = it }; first.saved()
        val fresh = SourceReviewWorkspace(disk, this); fresh.saved()
        assertEquals(listOf("우유 사기", "우유 사기"), fresh.localQuests.value.map { it.title })
        assertEquals(2, fresh.localQuests.value.map { it.id }.distinct().size)
        assertEquals(review, fresh.state.value.session)
        fresh.completeLocal(fresh.localQuests.value.first().identity); fresh.saved()
        assertTrue(disk.read().quests.first().completed)
    }

    @Test fun quickTaskKeepsAnUnsavedDraft() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("아직 쓰는 중")
        first.quickAdd("우유 사기") {}; first.saved()
        assertEquals("아직 쓰는 중", disk.read().review.input)
        assertEquals("우유 사기", disk.read().quests.single().title)
    }

    @Test fun quickTaskReportsWhyItWasNotSaved() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        val results = mutableListOf<UiText?>()
        first.quickAdd("   ") { results += it }
        first.quickAdd("가".repeat(201)) { results += it }
        disk.failWrite = true
        first.quickAdd("우유 사기") { results += it }; first.saved()
        assertEquals(listOf(
            UiText.of(R.string.source_review_error_check_input),
            UiText.of(R.string.source_review_error_check_input),
            UiText.of(R.string.source_review_error_write_failed),
        ), results)
        assertTrue(first.localQuests.value.isEmpty())
        disk.failWrite = false
        first.quickAdd("우유 사기") { results += it }; first.saved()
        assertNull(results.last())
        assertEquals(1, first.localQuests.value.size)
    }

    @Test fun pendingConfirmationIsNeverRestoredAsWritePermission() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved()
        val fresh = SourceReviewWorkspace(disk, this); fresh.saved()
        assertNull(fresh.state.value.confirmationRevision)
        fresh.publishConfirmed(); fresh.saved()
        assertTrue(fresh.localQuests.value.isEmpty())
        assertFalse(fresh.state.value.session!!.approvedActionsConfirmed)
        fresh.requestConfirmation(); fresh.saved(); fresh.publishConfirmed(); fresh.saved()
        assertEquals(1, fresh.localQuests.value.size)
    }

    @Test fun failedPublicationKeepsPriorDiskAndNeedsNewFinalConfirmation() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved()
        val oldBytes = disk.bytes!!.copyOf()
        disk.failWrite = true
        first.publishConfirmed(); first.saved()
        assertArrayEquals(oldBytes, disk.bytes)
        assertNull(first.state.value.publishedCount)
        assertNull(first.state.value.confirmationRevision)
        assertTrue(first.localQuests.value.isEmpty())
        assertNotNull(first.state.value.error)
        disk.failWrite = false
        first.publishConfirmed(); first.saved()
        assertTrue(first.localQuests.value.isEmpty())
        first.requestConfirmation(); first.saved(); first.publishConfirmed(); first.saved()
        assertEquals(1, first.localQuests.value.size)
    }

    @Test fun failedCompletionNeverAppearsCommittedAndCanRetry() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved(); first.publishConfirmed(); first.saved()
        val id = first.localQuests.value.single().identity
        disk.failWrite = true; first.completeLocal(id); first.saved()
        assertFalse(first.localQuests.value.single().completed)
        assertFalse(disk.read().quests.single().completed)
        disk.failWrite = false; first.completeLocal(id); first.saved()
        assertTrue(first.localQuests.value.single().completed)
        assertTrue(disk.read().quests.single().completed)
    }

    @Test fun readFailureBlocksAllWritesAndRetryPreservesOriginal() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("보존 원문"); first.saved()
        val oldBytes = disk.bytes!!.copyOf(); val oldWrites = disk.writes
        disk.failRead = true
        val fresh = SourceReviewWorkspace(disk, this); fresh.saved()
        assertTrue(fresh.state.value.storageBlocked)
        assertTrue(fresh.state.value.storageReadFailed)
        fresh.input("덮어쓰기"); fresh.deleteAllLocal(); fresh.saved()
        assertEquals(oldWrites, disk.writes); assertArrayEquals(oldBytes, disk.bytes)
        disk.failRead = false; fresh.reload(); fresh.saved()
        assertEquals("보존 원문", fresh.state.value.input)
    }

    @Test fun captureProtectsDebouncedInputAndFailedReplacementKeepsItOnDisk() = run { disk ->
        val workspace = SourceReviewWorkspace(disk, this)
        workspace.saved()
        val capture = newScriptedConversation().start(0).appendNextScriptedUtterance(1).stop(2)
        workspace.input("pending draft")
        assertTrue(workspace.hasInputDraft)
        workspace.reviewCapture(capture)
        workspace.saved()
        assertNull(workspace.state.value.session)
        assertEquals("pending draft", disk.read().review.input)
        assertEquals(UiText.of(R.string.source_review_replace_draft_title), workspace.state.value.error)

        disk.failWrite = true
        workspace.reviewCapture(capture, replaceDraft = true)
        workspace.saved()
        assertTrue(workspace.state.value.storageError)
        assertEquals("pending draft", disk.read().review.input)
        disk.failWrite = false
        workspace.reviewCapture(capture, replaceDraft = true)
        workspace.saved()
        assertEquals(capture.id, disk.read().review.session?.id)
        assertEquals("", disk.read().review.input)
    }

    @Test fun queuedTypingAndExplicitDeletionHaveDefinedRetention() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("a"); first.input("ab"); first.input("abc"); first.saved()
        assertEquals("abc", disk.read().review.input)
        ready(first); first.requestConfirmation(); first.saved(); first.publishConfirmed(); first.saved()
        first.startNew(); first.saved()
        assertNull(disk.read().review.session); assertEquals(1, disk.read().quests.size)
        first.deleteAllLocal(); first.saved()
        assertTrue(disk.read().quests.isEmpty()); assertNull(disk.read().review.session)
    }

    @Test fun recoveryAndCleanupRequireExplicitActionsAndPreserveCurrentReview() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved(); first.publishConfirmed(); first.saved()
        first.completeLocal(first.localQuests.value.single().identity); first.saved()
        first.removeCompletedLocal(); first.saved()
        assertEquals(1, disk.read().quests.size) // Current locked review still has its Quest.
        first.startNew(); first.saved(); first.removeCompletedLocal(); first.saved()
        assertTrue(disk.read().quests.isEmpty())
        disk.bytes = byteArrayOf(1, 2, 3)
        val fresh = SourceReviewWorkspace(disk, this); fresh.saved()
        assertTrue(fresh.state.value.storageBlocked)
        assertTrue(fresh.state.value.storageError)
        fresh.resetUnreadableStorage(); fresh.saved()
        assertFalse(fresh.state.value.storageBlocked)
        assertTrue(disk.read().quests.isEmpty())
        assertNull(disk.read().review.session)
    }

    @Test fun uncertainCommitBlocksAlreadyQueuedWritesUntilReload() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved()
        disk.uncertainWrite = true
        first.publishConfirmed()
        first.startNew() // Already queued before the first write reports an uncertain result.
        first.saved()
        assertTrue(first.state.value.storageBlocked)
        assertFalse(first.state.value.storageReadFailed)
        val writesBeforeReset = disk.writes
        first.resetUnreadableStorage(); first.saved()
        assertEquals(writesBeforeReset, disk.writes)
        assertEquals(1, disk.read().review.publishedCount)
        assertEquals(1, disk.read().quests.size)
        disk.uncertainWrite = false
        first.reload(); first.saved()
        assertEquals(1, first.state.value.publishedCount)
        assertEquals(1, first.localQuests.value.size)
    }

    @Test fun oversizeErrorSurvivesAcceptedValueReplayAndPendingSave() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("정상 원문")
        first.input("x".repeat(4001))
        first.input("정상 원문") // TextField's rollback callback must not clear the error.
        first.saved()
        assertEquals(UiText.of(R.string.source_review_error_input_too_long), first.state.value.error)
        assertEquals("정상 원문", disk.read().review.input)
        first.input("정상 원문", force = true); first.saved()
        assertNull(first.state.value.error)
    }

    @Test fun revertingToStoredInputDuringWriteIsQueuedAndSurvivesRestart() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("a"); first.saved()
        val started = CountDownLatch(1); val release = CountDownLatch(1)
        disk.beforeWrite = { started.countDown(); check(release.await(5, TimeUnit.SECONDS)) }
        try {
            first.input("ab"); first.flushInput()
            withContext(Dispatchers.IO) { check(started.await(5, TimeUnit.SECONDS)) }
            first.input("a"); first.flushInput() // Mirrors onStop before the older write completes.
        } finally { disk.beforeWrite = null; release.countDown() }
        first.saved()
        assertEquals("a", disk.read().review.input)
        val fresh = SourceReviewWorkspace(disk, this); fresh.saved()
        assertEquals("a", fresh.state.value.input)
    }

    @Test fun oversizeReplayKeepsErrorWhileAcceptedInputWriteIsInFlight() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("a"); first.saved()
        val started = CountDownLatch(1); val release = CountDownLatch(1)
        disk.beforeWrite = { started.countDown(); check(release.await(5, TimeUnit.SECONDS)) }
        try {
            first.input("ab"); first.flushInput()
            withContext(Dispatchers.IO) { check(started.await(5, TimeUnit.SECONDS)) }
            first.input("x".repeat(4001)); first.input("ab")
        } finally { disk.beforeWrite = null; release.countDown() }
        first.saved()
        assertEquals("ab", disk.read().review.input)
        assertEquals(UiText.of(R.string.source_review_error_input_too_long), first.state.value.error)
    }

    @Test fun codecRejectsTruncationUnsupportedVersionAndInvalidPublishedPair() {
        val bytes = LocalWorkspaceCodec.encode(LocalWorkspaceSnapshot(SourceReviewState(input = "日本語 한국어 😀")))
        assertEquals("日本語 한국어 😀", LocalWorkspaceCodec.decode(bytes).review.input)
        assertThrows(Exception::class.java) { LocalWorkspaceCodec.decode(bytes.copyOf(bytes.size - 1)) }
        val future = bytes.copyOf(); future[7] = 2
        assertThrows(Exception::class.java) { LocalWorkspaceCodec.decode(future) }
        assertThrows(Exception::class.java) { LocalWorkspaceCodec.decode(bytes + byteArrayOf(1)) }
        assertThrows(Exception::class.java) { LocalWorkspaceCodec.decode(ByteArray(LocalWorkspaceCodec.MAX_BYTES + 1)) }
        val confirmed = ConversationSession.fromText("s", "原文", 1).addSourceAction("a", "할 일", listOf("s-source-1"))
            .reviewAction("a", CandidateStatus.ACCEPTED, CandidateTarget.QUEST).confirmApprovedActions()
        assertThrows(Exception::class.java) {
            LocalWorkspaceCodec.encode(LocalWorkspaceSnapshot(SourceReviewState(session = confirmed, publishedCount = 1)))
        }
    }
}
