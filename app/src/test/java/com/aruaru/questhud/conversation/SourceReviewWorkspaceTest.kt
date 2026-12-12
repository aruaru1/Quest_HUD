package com.aruaru.questhud.conversation

import com.aruaru.questhud.R
import com.aruaru.questhud.ui.UiText
import org.junit.Assert.*
import org.junit.Test

class SourceReviewWorkspaceTest {
    private var calls = 0
    private var exports = emptyList<ApprovedActionExport>()

    @Test fun captureCannotReplaceDraftWithoutExplicitConfirmation() {
        val workspace = workspace()
        val capture = newScriptedConversation().start(0).appendNextScriptedUtterance(1).stop(2)
        workspace.input("draft")
        workspace.reviewCapture(capture)
        assertEquals("draft", workspace.state.value.input)
        assertNull(workspace.state.value.session)
        assertEquals(UiText.of(R.string.source_review_replace_draft_title), workspace.state.value.error)

        workspace.reviewCapture(capture, replaceDraft = true)
        assertEquals("", workspace.state.value.input)
        assertFalse(workspace.hasInputDraft)
        assertEquals(capture.openSourceReview(), workspace.state.value.session)
        assertNull(workspace.state.value.error)
        workspace.reviewCapture(capture, replaceDraft = true)
        assertEquals(UiText.of(R.string.source_review_error_review_in_progress), workspace.state.value.error)
    }

    @Test fun whitespaceAloneDoesNotBlockCapture() {
        val workspace = workspace()
        val capture = newScriptedConversation().start(0).appendNextScriptedUtterance(1).stop(2)
        workspace.input(" \n\t")
        assertFalse(workspace.hasInputDraft)
        workspace.reviewCapture(capture)
        assertEquals(capture.openSourceReview(), workspace.state.value.session)
    }

    @Test fun oversizedPasteKeepsExistingInputAndExplainsLimit() {
        val workspace = workspace()
        workspace.input("기존 입력")
        workspace.input("x".repeat(4001))
        assertEquals("기존 입력", workspace.state.value.input)
        assertEquals(UiText.of(R.string.source_review_error_input_too_long), workspace.state.value.error)
        workspace.input("수정 입력")
        assertNull(workspace.state.value.error)
    }
    private fun workspace() = SourceReviewWorkspace { _, actions -> calls++; exports = actions; actions.size }
    private fun ready(workspace: SourceReviewWorkspace): String {
        workspace.input("금요일까지 초안을 보내겠습니다.")
        workspace.reviewText()
        workspace.addAction("초안 보내기", workspace.state.value.session!!.utterances.single().id)
        return workspace.state.value.session!!.review!!.actionCandidates.single().id
    }

    @Test fun publicationRequiresSeparateCurrentConfirmation() {
        val workspace = workspace()
        val id = ready(workspace)
        workspace.publishConfirmed()
        assertEquals(0, calls)
        workspace.decide(id, true)
        workspace.publishConfirmed()
        assertEquals(0, calls)
        workspace.requestConfirmation()
        assertEquals(0, calls)
        workspace.publishConfirmed()
        assertEquals(1, calls)
        assertEquals("초안 보내기", exports.single().text)
        assertEquals(CandidateTarget.QUEST, exports.single().target)
    }

    @Test fun cancelAndEditsInvalidatePendingConfirmation() {
        val workspace = workspace()
        val id = ready(workspace)
        workspace.decide(id, true)
        workspace.requestConfirmation()
        workspace.cancelConfirmation()
        workspace.publishConfirmed()
        assertEquals(0, calls)
        workspace.requestConfirmation()
        workspace.editSource(workspace.state.value.session!!.utterances.single().id, "초안을 보내지 않겠습니다.")
        workspace.publishConfirmed()
        assertEquals(0, calls)
        assertEquals(CandidateStatus.SUGGESTED, workspace.state.value.session!!.review!!.actionCandidates.single().status)
    }

    @Test fun publishedSessionIsLockedAndRepeatedClickDoesNotCallSink() {
        val workspace = workspace()
        val id = ready(workspace)
        workspace.decide(id, true)
        workspace.requestConfirmation()
        workspace.publishConfirmed()
        workspace.publishConfirmed()
        workspace.editAction(id, "다른 제목")
        workspace.decide(id, false)
        workspace.requestConfirmation()
        workspace.publishConfirmed()
        assertEquals(1, calls)
        assertEquals("초안 보내기", workspace.state.value.session!!.review!!.actionCandidates.single().text)
        assertEquals(1, workspace.state.value.publishedCount)
    }

    @Test fun allCandidatesRequireDecisionAndForeignEvidenceCannotReachSink() {
        val workspace = workspace()
        val id = ready(workspace)
        workspace.decide(id, true)
        workspace.addAction("별도 항목", workspace.state.value.session!!.utterances.single().id)
        workspace.requestConfirmation()
        workspace.publishConfirmed()
        assertEquals(0, calls)
        val count = workspace.state.value.session!!.review!!.actionCandidates.size
        workspace.addAction("외부 근거", "foreign-id")
        assertEquals(count, workspace.state.value.session!!.review!!.actionCandidates.size)
        assertNotNull(workspace.state.value.error)
    }

    @Test fun newInputCreatesIndependentSessionAndNoMicrophoneIsNeeded() {
        val workspace = workspace()
        ready(workspace)
        val first = workspace.state.value.session!!.id
        assertFalse(workspace.state.value.session!!.isMicrophoneAllowed)
        workspace.startNew()
        assertNull(workspace.state.value.session)
        ready(workspace)
        assertNotEquals(first, workspace.state.value.session!!.id)
        assertEquals(0, calls)
    }
}
