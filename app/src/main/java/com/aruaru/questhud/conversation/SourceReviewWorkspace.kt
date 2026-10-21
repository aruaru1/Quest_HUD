package com.aruaru.questhud.conversation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class SourceReviewState(
    val input: String = "",
    val session: ConversationSession? = null,
    val confirmationRevision: Long? = null,
    val publishedCount: Int? = null,
    val error: String? = null,
)

/** In-memory owner. No microphone, network, saved-state bundle, or background work. */
class SourceReviewWorkspace(
    private val publishLocal: (String, List<ApprovedActionExport>) -> Int,
) {
    private val mutableState = MutableStateFlow(SourceReviewState())
    val state = mutableState.asStateFlow()

    fun input(text: String) {
        if (text.length > ConversationSession.MAX_SOURCE_TEXT_LENGTH) {
            mutableState.value = state.value.copy(error = "원문은 4,000자까지 입력할 수 있습니다. 나누어 붙여넣어 주세요.")
            return
        }
        if (text.length <= 4_000 && state.value.session == null) {
            mutableState.value = state.value.copy(input = text, error = null)
        }
    }

    fun reviewText() = attempt {
        check(state.value.session == null)
        val session = ConversationSession.fromText(UUID.randomUUID().toString(), state.value.input, System.currentTimeMillis())
        mutableState.value = SourceReviewState(session = session)
    }

    fun reviewCapture(session: ConversationSession) = attempt {
        check(state.value.session == null) { "진행 중인 검토를 먼저 마쳐 주세요." }
        require(session.utterances.size <= ConversationSession.MAX_UTTERANCES &&
            session.utterances.all { it.transcript.length <= ConversationSession.MAX_SOURCE_TEXT_LENGTH }) {
            "원문 검토는 최대 50개 발화, 발화당 4,000자까지 지원합니다. 긴 대화는 나누어 입력해 주세요. 원문은 현재 음성 화면에 유지됩니다."
        }
        mutableState.value = SourceReviewState(session = session.openSourceReview())
    }

    fun editSource(id: String, text: String) = change { it.editSourceTranscript(id, text) }
    fun addAction(text: String, evidenceId: String) = change {
        it.addSourceAction(UUID.randomUUID().toString(), text, listOf(evidenceId))
    }
    fun editAction(id: String, text: String) = change { it.editActionCandidateText(id, text) }
    fun decide(id: String, accept: Boolean) = change {
        it.reviewAction(id, if (accept) CandidateStatus.ACCEPTED else CandidateStatus.DISMISSED,
            if (accept) CandidateTarget.QUEST else null)
    }

    fun requestConfirmation() = attempt {
        check(state.value.publishedCount == null)
        val session = requireNotNull(state.value.session)
        session.confirmApprovedActions() // Validate all decisions without granting publication yet.
        mutableState.value = state.value.copy(confirmationRevision = session.sourceRevision, error = null)
    }

    fun cancelConfirmation() {
        mutableState.value = state.value.copy(confirmationRevision = null)
    }

    /** Reads current authoritative state; callers cannot submit an export DTO or stale snapshot. */
    fun publishConfirmed() = attempt {
        if (state.value.publishedCount != null) return@attempt
        val session = requireNotNull(state.value.session)
        check(state.value.confirmationRevision == session.sourceRevision) { "내용이 바뀌었습니다. 다시 확인해 주세요." }
        val approved = session.confirmApprovedActions()
        val exports = approved.approvedExports()
        check(exports.isNotEmpty() && exports.all { it.target == CandidateTarget.QUEST })
        val count = publishLocal(approved.id, exports)
        mutableState.value = state.value.copy(session = approved, confirmationRevision = null, publishedCount = count, error = null)
    }

    fun startNew() { mutableState.value = SourceReviewState() }

    private fun change(transform: (ConversationSession) -> ConversationSession) = attempt {
        check(state.value.publishedCount == null) { "등록한 검토는 수정할 수 없습니다. 새 입력을 시작하세요." }
        val updated = transform(requireNotNull(state.value.session))
        mutableState.value = state.value.copy(session = updated, confirmationRevision = null, error = null)
    }

    private inline fun attempt(block: () -> Unit) {
        try { block() } catch (error: IllegalArgumentException) {
            mutableState.value = state.value.copy(error = error.message, confirmationRevision = null)
        } catch (error: IllegalStateException) {
            mutableState.value = state.value.copy(error = error.message, confirmationRevision = null)
        }
    }
}
