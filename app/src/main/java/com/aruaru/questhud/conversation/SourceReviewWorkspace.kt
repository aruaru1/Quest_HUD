package com.aruaru.questhud.conversation

import com.aruaru.questhud.data.LocalWorkspaceSnapshot
import com.aruaru.questhud.data.LocalWorkspaceStorage
import com.aruaru.questhud.data.LocalWorkspaceCodec
import com.aruaru.questhud.data.localQuestCandidates
import com.aruaru.questhud.data.quickLocalQuest
import com.aruaru.questhud.model.Quest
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

    /** Saves [text] now, so the caller can leave the editor once [onResult] gets null. */
    fun keepInput(text: String, onResult: (UiText?) -> Unit) {
        if (!blocked && text.length <= 4000) {
            inputJob?.cancel(); inputJob = null
            pendingInput = null
            lastQueuedInput = text
            inputError = null
        }
        update(onResult) {
            require(text.length <= 4000)
            if (it.review.session == null) it.copy(review = SourceReviewState(input = text)) else it
        }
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

    // [onResult] gets null once the change is saved, so the caller can keep the typed text until then.
    fun editSource(id: String, text: String, onResult: (UiText?) -> Unit = {}) =
        change(onResult) { it.editSourceTranscript(id, text) }
    fun addAction(text: String, evidenceId: String, onResult: (UiText?) -> Unit = {}) =
        change(onResult) { it.addSourceAction(UUID.randomUUID().toString(), text, listOf(evidenceId)) }
    fun editAction(id: String, text: String, onResult: (UiText?) -> Unit = {}) =
        change(onResult) { it.editActionCandidateText(id, text) }
    fun decide(id: String, accept: Boolean) = change({}) {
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
        val quest = try { quickLocalQuest(UUID.randomUUID().toString(), title.trim()) } catch (_: IllegalArgumentException) {
            onResult(UiText.of(R.string.source_review_error_check_input))
            return
        }
        if (snapshot.quests.size >= LocalWorkspaceCodec.MAX_QUESTS) {
            onResult(UiText.of(R.string.source_review_error_quest_limit))
            return
        }
        update(onResult) { current -> current.copy(quests = listOf(quest) + current.quests) }
    }

    fun completeLocal(identity: QuestIdentity) = changeQuest(identity) { it.copy(completed = true) }

    fun undoCompleteLocal(identity: QuestIdentity, onResult: (UiText?) -> Unit) =
        changeQuest(identity, onResult) { it.copy(completed = false) }

    fun editLocal(identity: QuestIdentity, title: String, onResult: (UiText?) -> Unit) {
        val text = title.trim()
        when {
            text.isEmpty() || text.length > ConversationSession.MAX_ACTION_TEXT_LENGTH ->
                onResult(UiText.of(R.string.source_review_error_check_input))
            isLinkedToReview(identity) -> onResult(UiText.of(R.string.hud_task_linked))
            else -> changeQuest(identity, onResult) { it.copy(title = text) }
        }
    }

    fun deleteLocal(identity: QuestIdentity, onResult: (UiText?) -> Unit) {
        if (isLinkedToReview(identity)) onResult(UiText.of(R.string.hud_task_linked))
        else changeQuest(identity, onResult) { null }
    }

    /**
     * The registered review and its quests are stored as one consistent pair, so those quests keep
     * their title and stay present until the user starts a new source.
     */
    fun isLinkedToReview(identity: QuestIdentity): Boolean = identity.id in linkedQuestIds(snapshot)

    /** How many quests [removeCompletedLocal] would delete now. */
    fun removableCompletedCount(): Int = snapshot.quests.size - withoutRemovableCompleted(snapshot).size

    fun removeCompletedLocal() = update { it.copy(quests = withoutRemovableCompleted(it)) }

    private fun withoutRemovableCompleted(current: LocalWorkspaceSnapshot): List<Quest> {
        val linkedIds = linkedQuestIds(current)
        return current.quests.filterNot { it.completed && it.id !in linkedIds }
    }

    private fun linkedQuestIds(current: LocalWorkspaceSnapshot): Set<String> =
        current.review.session?.takeIf { current.review.publishedCount != null }
            ?.let { localQuestCandidates(it.id, it.approvedExports()).map { quest -> quest.id }.toSet() }.orEmpty()

    /** [transform] returns null to delete the quest. */
    private fun changeQuest(identity: QuestIdentity, onResult: (UiText?) -> Unit = {}, transform: (Quest) -> Quest?) =
        update(onResult) { current ->
            if (current.quests.none { it.identity == identity }) reject(R.string.hud_task_missing)
            current.copy(quests = current.quests.mapNotNull { if (it.identity == identity) transform(it) else it })
        }

    /** Explicit device-local deletion, including review and all user-created quests. */
    fun deleteAllLocal() = update { inputError = null; lastQueuedInput = ""; LocalWorkspaceSnapshot() }

    private fun change(onResult: (UiText?) -> Unit, transform: (ConversationSession) -> ConversationSession) = review(onResult) { current ->
        if (current.publishedCount != null) reject(R.string.source_review_error_published_locked)
        current.copy(session = transform(requireNotNull(current.session)), confirmationRevision = null, error = null)
    }

    private fun review(onResult: (UiText?) -> Unit = {}, transform: (SourceReviewState) -> SourceReviewState) =
        update(onResult) { it.copy(review = transform(it.review)) }

    /** [onResult] is always called once: null after a commit, otherwise the reason nothing was saved. */
    private fun update(onResult: (UiText?) -> Unit = {}, transform: (LocalWorkspaceSnapshot) -> LocalWorkspaceSnapshot) {
        val notSaved = UiText.of(R.string.source_review_error_write_failed)
        if (scope == null) {
            onResult(if (applyMemory(transform)) null else snapshot.review.error ?: notSaved)
            return
        }
        if (blocked) {
            onResult(notSaved)
            return
        }
        pending++
        mutableState.value = state.value.copy(busy = true)
        scope.launch {
            mutex.withLock {
                var committed = false
                try {
                    if (blocked) return@withLock
                    val next = transform(snapshot).let { it.copy(review = it.review.copy(error = null, busy = false, storageBlocked = false, storageError = false)) }
                    // A commit cannot be cancelled between disk success and updating authoritative memory.
                    withContext(NonCancellable + Dispatchers.IO) { requireNotNull(storage).write(next) }
                    snapshot = next
                    committed = true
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
                    onResult(if (committed) null else snapshot.review.error ?: notSaved)
                }
            }
        }
    }

    private fun applyMemory(transform: (LocalWorkspaceSnapshot) -> LocalWorkspaceSnapshot): Boolean {
        var applied = false
        try { snapshot = transform(snapshot); applied = true } catch (error: IllegalArgumentException) {
            fail(error.toUiText(null))
        } catch (error: IllegalStateException) { fail(error.toUiText(null)) }
        expose()
        return applied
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
