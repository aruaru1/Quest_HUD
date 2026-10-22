package com.aruaru.questhud.conversation

import com.aruaru.questhud.data.LocalWorkspaceSnapshot
import com.aruaru.questhud.data.LocalWorkspaceStorage
import com.aruaru.questhud.data.localQuestCandidates
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.identity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class SourceReviewState(
    val input: String = "",
    val session: ConversationSession? = null,
    val confirmationRevision: Long? = null,
    val publishedCount: Int? = null,
    val error: String? = null,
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
    private var inputError: String? = null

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
                    snapshot = snapshot.copy(review = snapshot.review.copy(error = "기기 저장 내용을 읽지 못했습니다. 기존 파일은 보존됩니다. 다시 불러오거나 앱 업데이트를 확인하세요.", storageError = true))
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
            inputError = "원문은 4,000자까지 입력할 수 있습니다. 나누어 붙여넣어 주세요."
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
                    fail("저장 초기화에 실패했습니다. 기존 파일을 다시 불러오거나 기기 저장 공간을 확인하세요.", true)
                } finally { pending--; expose() }
            }
        }
    }

    fun reviewText() = review { current ->
        check(current.session == null)
        SourceReviewState(session = ConversationSession.fromText(UUID.randomUUID().toString(), current.input, System.currentTimeMillis()))
    }

    fun reviewCapture(session: ConversationSession) = review { current ->
        check(current.session == null) { "진행 중인 검토를 먼저 마쳐 주세요." }
        require(session.utterances.size <= 50 && session.utterances.all { it.transcript.length <= 4000 }) {
            "원문 검토는 최대 50개 발화, 발화당 4,000자까지 지원합니다. 긴 대화는 나누어 입력해 주세요. 원문은 현재 음성 화면에 유지됩니다."
        }
        SourceReviewState(session = session.openSourceReview())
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
        check(review.confirmationRevision == session.sourceRevision) { "내용이 바뀌었습니다. 다시 확인해 주세요." }
        val approved = session.confirmApprovedActions()
        val exports = approved.approvedExports()
        check(exports.isNotEmpty() && exports.all { it.target == CandidateTarget.QUEST })
        val candidates = localQuestCandidates(approved.id, exports)
        val additions = candidates.filter { item -> current.quests.none { it.identity == item.identity } }
        require(additions.size + current.quests.size <= 1000) { "로컬 Quest는 1,000개까지 보관합니다. 저장 내용을 정리한 뒤 다시 등록해 주세요." }
        val count = if (storage == null) publishLocal(approved.id, exports) else exports.size
        current.copy(review = review.copy(session = approved, confirmationRevision = null, publishedCount = count, error = null),
            quests = additions + current.quests)
    }

    /** Explicitly replaces just the current source/review. Existing quests remain. */
    fun startNew() = review { inputError = null; lastQueuedInput = ""; SourceReviewState() }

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
        check(current.publishedCount == null) { "등록한 검토는 수정할 수 없습니다. 새 입력을 시작하세요." }
        current.copy(session = transform(requireNotNull(current.session)), confirmationRevision = null, error = null)
    }

    private fun review(transform: (SourceReviewState) -> SourceReviewState) = update { it.copy(review = transform(it.review)) }

    private fun update(transform: (LocalWorkspaceSnapshot) -> LocalWorkspaceSnapshot) {
        if (scope == null) {
            applyMemory(transform)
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
                    fail(error.message ?: "입력 내용을 확인해 주세요.")
                } catch (error: IllegalStateException) {
                    fail(error.message ?: "검토 내용을 다시 확인해 주세요.")
                } catch (_: com.aruaru.questhud.data.LocalWorkspaceCommitUnknownException) {
                    blocked = true
                    readFailed = false
                    fail("저장 결과를 확인하지 못했습니다. 덮어쓰지 않고 차단했습니다. 기기 저장 다시 불러오기를 선택하세요.", true)
                } catch (_: Exception) {
                    fail("기기에 저장하지 못했습니다. 저장된 이전 내용은 유지됩니다. 공간을 확인한 뒤 다시 시도하세요.", true)
                } finally {
                    pending--
                    expose()
                }
            }
        }
    }

    private fun applyMemory(transform: (LocalWorkspaceSnapshot) -> LocalWorkspaceSnapshot) {
        try { snapshot = transform(snapshot) } catch (error: IllegalArgumentException) {
            fail(error.message)
        } catch (error: IllegalStateException) { fail(error.message) }
        expose()
    }

    private fun fail(message: String?, storageError: Boolean = false) {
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
