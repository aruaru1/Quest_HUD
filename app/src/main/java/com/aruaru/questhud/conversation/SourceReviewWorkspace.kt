package com.aruaru.questhud.conversation

import com.aruaru.questhud.data.LocalWorkspaceSnapshot
import com.aruaru.questhud.data.LocalWorkspaceStorage
import com.aruaru.questhud.data.LocalWorkspaceCodec
import com.aruaru.questhud.data.localQuestCandidates
import com.aruaru.questhud.data.quickLocalQuest
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.R
import com.aruaru.questhud.ui.UiText
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Rejection with a localized, user-visible reason; handled like the former check/require failures. */
private class SourceReviewRejection(val text: UiText) : IllegalStateException()

private fun reject(id: Int): Nothing = throw SourceReviewRejection(UiText.of(id))

data class SourceReviewState(
    val input: String = "",
    val session: ConversationSession? = null,
    val confirmationRevision: Long? = null,
    val publishedCount: Int? = null,
    val error: UiText? = null,
    val busy: Boolean = false,
    val storageBlocked: Boolean = false,
    val storageError: Boolean = false,
    val storageReadFailed: Boolean = false,
)

/** App-owned durable queue; UI/Activity disposal does not cancel an accepted save. */
class SourceReviewWorkspace private constructor(
    private val storage: LocalWorkspaceStorage?,
    private val scope: CoroutineScope?,
    private val publishLocal: (String, List<ApprovedActionExport>) -> Int,
) {
    constructor(publishLocal: (String, List<ApprovedActionExport>) -> Int) : this(null, null, publishLocal)
    constructor(storage: LocalWorkspaceStorage, scope: CoroutineScope) : this(storage, scope, { _, _ -> error("Durable publisher required") })

    private var snapshot = LocalWorkspaceSnapshot()
    private val mutableState = MutableStateFlow(SourceReviewState(busy = storage != null, storageBlocked = storage != null))
    val state = mutableState.asStateFlow()
    private val mutableQuests = MutableStateFlow(snapshot.quests)
    val localQuests = mutableQuests.asStateFlow()
    private val mutex = Mutex()
    private var pending = 0
    private var blocked = storage != null
    private var readFailed = false
    private var lastQueuedInput = ""
    private var inputJob: Job? = null
    private var pendingInput: String? = null
    private var inputError: UiText? = null

    init { if (storage != null) reload() }

    fun reload() {
        val owner = scope ?: return
        pending++
        mutableState.value = state.value.copy(busy = true)
        owner.launch {
            mutex.withLock {
                try {
                    snapshot = withContext(Dispatchers.IO) { requireNotNull(storage).read() }
                    inputError = null
                    lastQueuedInput = snapshot.review.input
                    readFailed = false
                    blocked = false
                } catch (_: Exception) {
                    readFailed = true
                    blocked = true
                    snapshot = snapshot.copy(review = snapshot.review.copy(error = UiText.of(R.string.source_review_error_read_failed), storageError = true))
                } finally {
                    pending--
                    expose()
                }
            }
        }
    }

    fun input(text: String, force: Boolean = false) {
        if (blocked || snapshot.review.session != null) return
        if (text.length > 4000) {
            inputError = UiText.of(R.string.source_review_error_input_too_long)
            expose()
            return
        }
        // String TextField may replay its accepted value after rejecting an oversized edit.
        if (!force && text == (pendingInput ?: lastQueuedInput)) return
        inputError = null
        if (scope == null) {
            lastQueuedInput = text
            update { it.copy(review = SourceReviewState(input = text)) }
            return
        }
        inputJob?.cancel()
        pendingInput = text
        mutableState.value = state.value.copy(busy = true, error = null)
        inputJob = scope.launch { delay(350); flushInput() }
    }

    /** Flush on host stop; the app-owned queue finishes even when the Activity is disposed. */
    fun flushInput() {
        val text = pendingInput ?: return
        inputJob?.cancel(); inputJob = null
        pendingInput = null
        if (blocked) { expose(); return }
        lastQueuedInput = text
        update { if (it.review.session == null) it.copy(review = SourceReviewState(input = text)) else it }
    }

    /** Only the explicitly confirmed recovery action may overwrite an unreadable file. */
    fun resetUnreadableStorage() {
        val owner = scope ?: return
        if (!blocked || !readFailed || pending > 0) return
        pending++
        mutableState.value = state.value.copy(busy = true)
        owner.launch {
            mutex.withLock {
                try {
                    val empty = LocalWorkspaceSnapshot()
                    withContext(NonCancellable + Dispatchers.IO) { requireNotNull(storage).write(empty) }
                    snapshot = empty
                    inputError = null
                    lastQueuedInput = ""
                    readFailed = false
                    blocked = false
                } catch (_: Exception) {
                    fail(UiText.of(R.string.source_review_error_reset_failed), true)
                } finally { pending--; expose() }
            }
        }
    }

    fun reviewText() = review { current ->
        check(current.session == null)
        SourceReviewState(session = ConversationSession.fromText(UUID.randomUUID().toString(), current.input, System.currentTimeMillis()))
    }

    val hasInputDraft: Boolean
        get() = snapshot.review.session == null &&
            (snapshot.review.input.isNotBlank() || lastQueuedInput.isNotBlank() || !pendingInput.isNullOrBlank())

    fun reviewCapture(session: ConversationSession, replaceDraft: Boolean = false) {
        // Queue pending typing first so a rejected or failed transfer keeps the draft.
        flushInput()
        review { current ->
            inputError = null
            if (current.session != null) reject(R.string.source_review_error_review_in_progress)
            if (!replaceDraft && hasInputDraft) reject(R.string.source_review_replace_draft_title)
            if (session.utterances.size > ConversationSession.MAX_UTTERANCES ||
                session.utterances.any { it.transcript.length > ConversationSession.MAX_SOURCE_TEXT_LENGTH }) {
                reject(R.string.source_review_error_capture_too_long)
            }
            SourceReviewState(session = session.openSourceReview())
        }
    }

    fun editSource(id: String, text: String) = change { it.editSourceTranscript(id, text) }
    fun addAction(text: String, evidenceId: String) = change { it.addSourceAction(UUID.randomUUID().toString(), text, listOf(evidenceId)) }
    fun editAction(id: String, text: String) = change { it.editActionCandidateText(id, text) }
    fun decide(id: String, accept: Boolean) = change {
        it.reviewAction(id, if (accept) CandidateStatus.ACCEPTED else CandidateStatus.DISMISSED, if (accept) CandidateTarget.QUEST else null)
    }

    fun requestConfirmation() = review { current ->
        check(current.publishedCount == null)
        val session = requireNotNull(current.session)
        session.confirmApprovedActions()
        current.copy(confirmationRevision = session.sourceRevision, error = null)
    }

    fun cancelConfirmation() = review { it.copy(confirmationRevision = null) }

    /** Publication marker and the complete local quest collection commit in ONE atomic write. */
    fun publishConfirmed() = update { current ->
        val review = current.review
        if (review.publishedCount != null) return@update current
        val session = requireNotNull(review.session)
        if (review.confirmationRevision != session.sourceRevision) reject(R.string.source_review_error_changed)
        val approved = session.confirmApprovedActions()
        val exports = approved.approvedExports()
        check(exports.isNotEmpty() && exports.all { it.target == CandidateTarget.QUEST })
        val candidates = localQuestCandidates(approved.id, exports)
        val additions = candidates.filter { item -> current.quests.none { it.identity == item.identity } }
        if (additions.size + current.quests.size > 1000) reject(R.string.source_review_error_quest_limit)
        val count = if (storage == null) publishLocal(approved.id, exports) else exports.size
        current.copy(review = review.copy(session = approved, confirmationRevision = null, publishedCount = count, error = null),
            quests = additions + current.quests)
    }

    /** Explicitly replaces just the current source/review. Existing quests remain. */
    fun startNew() = review { inputError = null; lastQueuedInput = ""; SourceReviewState() }

    /**
     * Saves one typed task without touching the current source or review. [onResult] gets null once
     * the task is on disk, or the reason it was not saved, so the caller can keep the typed text.
     */
    fun quickAdd(title: String, onResult: (UiText?) -> Unit) {
        if (blocked) {
            onResult(UiText.of(R.string.source_review_error_write_failed))
            return
        }
        val quest = try { quickLocalQuest(UUID.randomUUID().toString(), title.trim()) } catch (_: IllegalArgumentException) {
            onResult(UiText.of(R.string.source_review_error_check_input))
            return
        }
        if (snapshot.quests.size >= LocalWorkspaceCodec.MAX_QUESTS) {
            onResult(UiText.of(R.string.source_review_error_quest_limit))
            return
        }
        update(onDone = {
            onResult(if (snapshot.quests.any { it.id == quest.id }) null
                else snapshot.review.error ?: UiText.of(R.string.source_review_error_write_failed))
        }) { current -> current.copy(quests = listOf(quest) + current.quests) }
    }

    fun completeLocal(identity: QuestIdentity) = update { current ->
        current.copy(quests = current.quests.map { if (it.identity == identity) it.copy(completed = true) else it })
    }

    fun removeCompletedLocal() = update { current ->
        val protectedIds = current.review.session?.takeIf { current.review.publishedCount != null }
            ?.let { localQuestCandidates(it.id, it.approvedExports()).map { quest -> quest.id }.toSet() }.orEmpty()
        current.copy(quests = current.quests.filterNot { it.completed && it.id !in protectedIds })
    }

    /** Explicit device-local deletion, including review and all user-created quests. */
    fun deleteAllLocal() = update { inputError = null; lastQueuedInput = ""; LocalWorkspaceSnapshot() }

    private fun change(transform: (ConversationSession) -> ConversationSession) = review { current ->
        if (current.publishedCount != null) reject(R.string.source_review_error_published_locked)
        current.copy(session = transform(requireNotNull(current.session)), confirmationRevision = null, error = null)
    }

    private fun review(transform: (SourceReviewState) -> SourceReviewState) = update { it.copy(review = transform(it.review)) }

    private fun update(onDone: () -> Unit = {}, transform: (LocalWorkspaceSnapshot) -> LocalWorkspaceSnapshot) {
        if (scope == null) {
            applyMemory(transform)
            onDone()
            return
        }
        if (blocked) return
        pending++
        mutableState.value = state.value.copy(busy = true)
        scope.launch {
            mutex.withLock {
                try {
                    if (blocked) return@withLock
                    val next = transform(snapshot).let { it.copy(review = it.review.copy(error = null, busy = false, storageBlocked = false, storageError = false)) }
                    // A commit cannot be cancelled between disk success and updating authoritative memory.
                    withContext(NonCancellable + Dispatchers.IO) { requireNotNull(storage).write(next) }
                    snapshot = next
                } catch (error: IllegalArgumentException) {
                    fail(error.toUiText(R.string.source_review_error_check_input))
                } catch (error: IllegalStateException) {
                    fail(error.toUiText(R.string.source_review_error_check_review))
                } catch (_: com.aruaru.questhud.data.LocalWorkspaceCommitUnknownException) {
                    blocked = true
                    readFailed = false
                    fail(UiText.of(R.string.source_review_error_commit_unknown), true)
                } catch (_: Exception) {
                    fail(UiText.of(R.string.source_review_error_write_failed), true)
                } finally {
                    pending--
                    expose()
                    onDone()
                }
            }
        }
    }

    private fun applyMemory(transform: (LocalWorkspaceSnapshot) -> LocalWorkspaceSnapshot) {
        try { snapshot = transform(snapshot) } catch (error: IllegalArgumentException) {
            fail(error.toUiText(null))
        } catch (error: IllegalStateException) { fail(error.toUiText(null)) }
        expose()
    }

    /** Localized rejections keep their resource; validation details from conversation-core stay raw. */
    private fun RuntimeException.toUiText(fallback: Int?): UiText? = when {
        this is SourceReviewRejection -> text
        message != null -> UiText.Raw(message!!)
        fallback != null -> UiText.of(fallback)
        else -> null
    }

    private fun fail(message: UiText?, storageError: Boolean = false) {
        snapshot = snapshot.copy(review = snapshot.review.copy(error = message, confirmationRevision = null, storageError = storageError))
    }

    private fun expose() {
        mutableQuests.value = snapshot.quests
        mutableState.value = snapshot.review.copy(
            busy = pending > 0 || pendingInput != null, storageBlocked = blocked, storageReadFailed = readFailed,
            error = if (snapshot.review.storageError) snapshot.review.error else inputError?.takeIf { snapshot.review.session == null } ?: snapshot.review.error,
        )
    }
}
