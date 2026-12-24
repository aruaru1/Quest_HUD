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

    @Test fun completedTaskCanBeUndoneAndSurvivesRestart() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.quickAdd("우유 사기") {}; first.saved()
        val id = first.localQuests.value.single().identity
        first.completeLocal(id); first.saved()
        disk.failWrite = true
        var result: UiText? = null
        first.undoCompleteLocal(id) { result = it }; first.saved()
        assertEquals(UiText.of(R.string.source_review_error_write_failed), result)
        assertTrue(first.localQuests.value.single().completed)
        disk.failWrite = false
        first.undoCompleteLocal(id) { result = it }; first.saved()
        assertNull(result)
        assertFalse(first.localQuests.value.single().completed)
        assertFalse(disk.read().quests.single().completed)
    }

    @Test fun taskTitleEditIsSavedOrExplained() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.quickAdd("우유 사기") {}; first.quickAdd("빵 사기") {}; first.saved()
        val before = first.localQuests.value
        val results = mutableListOf<UiText?>()
        first.editLocal(before.first().identity, "   ") { results += it }
        first.editLocal(before.first().identity, "가".repeat(201)) { results += it }
        assertEquals(List(2) { UiText.of(R.string.source_review_error_check_input) }, results)
        first.editLocal(before.first().identity, " 통밀빵 사기 ") { results += it }; first.saved()
        assertNull(results.last())
        assertEquals(listOf("통밀빵 사기", "우유 사기"), disk.read().quests.map { it.title })
        assertEquals(before.map { it.id }, disk.read().quests.map { it.id })
    }

    @Test fun deletingATaskKeepsTheOthersAndTheDraft() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("아직 쓰는 중")
        first.quickAdd("우유 사기") {}; first.quickAdd("우유 사기") {}; first.saved()
        val (keep, remove) = first.localQuests.value
        var result: UiText? = UiText.of(R.string.source_review_busy)
        first.deleteLocal(remove.identity) { result = it }; first.saved()
        assertNull(result)
        assertEquals(listOf(keep.id), disk.read().quests.map { it.id })
        assertEquals("아직 쓰는 중", disk.read().review.input)
    }

    @Test fun taskLinkedToTheCurrentReviewIsLockedUntilANewSource() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved(); first.publishConfirmed(); first.saved()
        first.quickAdd("우유 사기") {}; first.saved()
        val linked = first.localQuests.value.single { it.title == "초안 보내기" }.identity
        assertEquals(1, first.localQuests.value.count { first.isLinkedToReview(it.identity) })
        assertTrue(first.isLinkedToReview(linked))
        val writes = disk.writes
        val results = mutableListOf<UiText?>()
        first.editLocal(linked, "변경") { results += it }
        first.deleteLocal(linked) { results += it }; first.saved()
        assertEquals(List(2) { UiText.of(R.string.hud_task_linked) }, results)
        assertEquals(writes, disk.writes)
        assertNull(first.state.value.error)
        // Completion is not part of the published pair, so it stays free in both directions.
        first.completeLocal(linked); first.undoCompleteLocal(linked) { results += it }; first.saved()
        assertNull(results.last())
        first.startNew(); first.saved()
        assertFalse(first.isLinkedToReview(linked))
        first.editLocal(linked, "변경") { results += it }; first.saved()
        assertNull(results.last())
    }

    @Test fun blockedStorageReportsEveryRefusedChange() = run { disk ->
        disk.failRead = true
        val first = SourceReviewWorkspace(disk, this); first.saved()
        val id = com.aruaru.questhud.model.QuestIdentity(com.aruaru.questhud.model.QuestSource.LOCAL, "missing")
        val results = mutableListOf<UiText?>()
        first.undoCompleteLocal(id) { results += it }
        first.editLocal(id, "변경") { results += it }
        first.deleteLocal(id) { results += it }
        first.keepInput("원문") { results += it }
        first.addAction("후보", "e") { results += it }
        assertEquals(5, results.size)
        assertTrue(results.all { it != null })
    }

    @Test fun changingATaskThatIsGoneIsNotReportedAsSaved() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.quickAdd("우유 사기") {}; first.saved()
        val id = first.localQuests.value.single().identity
        first.deleteLocal(id) {}; first.saved()
        val results = mutableListOf<UiText?>()
        first.editLocal(id, "변경") { results += it }
        first.undoCompleteLocal(id) { results += it }; first.saved()
        assertEquals(2, results.size)
        assertTrue(results.all { it != null })
    }

    @Test fun keepingInputReportsFailureAndSavesWithoutTheTypingDelay() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("초안"); disk.failWrite = true
        var result: UiText? = null
        first.keepInput("초안 2") { result = it }; first.saved()
        assertEquals(UiText.of(R.string.source_review_error_write_failed), result)
        disk.failWrite = false
        first.keepInput("초안 2") { result = it }; first.saved()
        assertNull(result)
        assertEquals("초안 2", disk.read().review.input)
        assertFalse(first.state.value.storageError)
    }

    @Test fun reviewEditsReportWhetherTheyWereSaved() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        first.input("원문"); first.saved(); first.reviewText(); first.saved()
        val source = first.state.value.session!!.utterances.single().id
        val results = mutableListOf<UiText?>()
        disk.failWrite = true
        first.addAction("후보", source) { results += it }; first.saved()
        first.editSource(source, "수정") { results += it }; first.saved()
        assertEquals(List(2) { UiText.of(R.string.source_review_error_write_failed) }, results)
        disk.failWrite = false
        first.addAction("후보", source) { results += it }; first.saved()
        val action = first.state.value.session!!.review!!.actionCandidates.single().id
        first.editAction(action, "후보 2") { results += it }; first.saved()
        first.editSource(source, "수정") { results += it }; first.saved()
        assertEquals(List(3) { null }, results.drop(2))
    }

    @Test fun cleanupCountMatchesWhatCleanupRemoves() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); ready(first)
        first.requestConfirmation(); first.saved(); first.publishConfirmed(); first.saved()
        first.quickAdd("우유 사기") {}; first.quickAdd("빵 사기") {}; first.saved()
        first.localQuests.value.filter { it.title != "빵 사기" }.forEach { first.completeLocal(it.identity) }; first.saved()
        assertEquals(1, first.removableCompletedCount())
        first.removeCompletedLocal(); first.saved()
        assertEquals(0, first.removableCompletedCount())
        assertEquals(setOf("초안 보내기", "빵 사기"), disk.read().quests.map { it.title }.toSet())
    }

    @Test fun failedVoiceCaptureOpensForReview() = run { disk ->
        val first = SourceReviewWorkspace(disk, this); first.saved()
        val failed = newScriptedConversation().start(10).appendNextScriptedUtterance(20)
            .fail("stopped", ConversationErrorSeverity.FATAL)
        first.reviewCapture(failed.stopAfterError(5)); first.saved()
        assertEquals(1, disk.read().review.session?.utterances?.size)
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
