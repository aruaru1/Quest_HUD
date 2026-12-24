package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceReviewSessionTest {
    @Test
    fun `text enters review directly without microphone or invented translations`() {
        val session = ConversationSession.fromText("text-1", "Send the draft", 10L, Speaker.SELF)

        assertEquals(ConversationStatus.REVIEW, session.status)
        assertTrue(session.sourceOnlyReview)
        assertFalse(session.isMicrophoneAllowed)
        assertEquals(10L, session.startedAt)
        assertEquals(10L, session.endedAt)
        assertEquals(Speaker.SELF, session.utterances.single().speaker)
        assertEquals("Send the draft", session.utterances.single().transcript)
        assertNull(session.utterances.single().liveTranslation)
        assertNull(session.utterances.single().finalTranslation)
        assertNull(session.utterances.single().finalTranslationProvenance)
        assertEquals(ConversationReview(emptyList(), emptyList(), emptyList()), session.review)
        assertTrue(session.approvedExports().isEmpty())
        assertThrows(IllegalArgumentException::class.java) { session.start(11L) }
        assertThrows(IllegalArgumentException::class.java) { session.resume() }
        assertFalse(session.close().isMicrophoneAllowed)
    }

    @Test
    fun `only stopped nonempty live originals can enter source review`() {
        val ready = readySession()
        val listening = ready.start(10L)
        val processing = listening.appendUtterance(utterance("u1", 0)).stop(20L)
        val review = processing.openSourceReview()

        assertEquals(processing.utterances, review.utterances)
        assertTrue(review.sourceOnlyReview)
        assertFalse(review.isMicrophoneAllowed)
        assertNull(review.utterances.single().finalTranslation)
        assertThrows(IllegalArgumentException::class.java) { ready.openSourceReview() }
        assertThrows(IllegalArgumentException::class.java) { listening.openSourceReview() }
        assertThrows(IllegalArgumentException::class.java) { listening.stop(20L).openSourceReview() }
        assertThrows(IllegalArgumentException::class.java) { review.openSourceReview() }
    }

    @Test
    fun `manual action requires unique existing evidence and a unique candidate id`() {
        val session = sourceSession()
        val utteranceId = session.utterances.single().id
        for (evidence in listOf(emptyList(), listOf("other"), listOf(utteranceId, utteranceId))) {
            assertThrows(IllegalArgumentException::class.java) {
                session.addSourceAction("a1", "Send the draft", evidence)
            }
        }
        val added = session.addSourceAction("a1", "Send the draft", listOf(utteranceId))
        assertEquals(CandidateStatus.SUGGESTED, added.review?.actionCandidates?.single()?.status)
        assertNull(added.review?.actionCandidates?.single()?.target)
        assertTrue(added.reviewedCandidateIds.isEmpty())
        assertTrue(added.approvedExports().isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            added.addSourceAction("a1", "Duplicate", listOf(utteranceId))
        }
        assertThrows(IllegalArgumentException::class.java) {
            session.copy(
                review = ConversationReview(
                    emptyList(), emptyList(),
                    listOf(ActionCandidate("foreign", "Foreign", evidenceUtteranceIds = listOf("other"))),
                ),
            )
        }
    }

    @Test
    fun `source edit invalidates confirmation and resets only candidates citing changed source`() {
        val confirmed = readySession().start(10L)
            .appendUtterance(utterance("u1", 0).copy(liveTranslation = "Old live translation"))
            .appendUtterance(utterance("u2", 1))
            .stop(20L).openSourceReview()
            .copy(review = ConversationReview(listOf("Old summary"), listOf("Old decision"), emptyList()))
            .editFinalTranslation("u1", "Old user translation")
            .addSourceAction("a1", "Send the draft", listOf("u1"))
            .addSourceAction("a2", "Archive notes", listOf("u2"))
            .reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.QUEST)
            .reviewAction("a2", CandidateStatus.DISMISSED)
            .confirmApprovedActions()

        val edited = confirmed.editSourceTranscript("u1", "Do not send the draft")
        val changed = edited.utterances.first()
        val candidates = requireNotNull(edited.review).actionCandidates
        assertEquals("Do not send the draft", changed.transcript)
        assertEquals(setOf("u1"), edited.sourceEditedUtteranceIds)
        assertNull(changed.liveTranslation)
        assertNull(changed.finalTranslation)
        assertNull(changed.finalTranslationProvenance)
        assertFalse(changed.userEdited)
        assertEquals(confirmed.utterances[1], edited.utterances[1])
        assertTrue(edited.review.summary.isEmpty())
        assertTrue(edited.review.decisions.isEmpty())
        assertEquals(CandidateStatus.SUGGESTED, candidates[0].status)
        assertNull(candidates[0].target)
        assertEquals(CandidateStatus.DISMISSED, candidates[1].status)
        assertEquals(setOf("a2"), edited.reviewedCandidateIds)
        assertFalse(edited.approvedActionsConfirmed)
        assertTrue(edited.approvedExports().isEmpty())
        assertEquals(confirmed.sourceRevision + 1, edited.sourceRevision)
        assertThrows(IllegalArgumentException::class.java) { edited.confirmApprovedActions() }
    }

    @Test
    fun `editing accepted source action requires another explicit decision`() {
        val confirmed = withAction()
            .reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.QUEST)
            .confirmApprovedActions()
        val edited = confirmed.editActionCandidateText("a1", "Send the corrected draft")

        assertEquals(CandidateStatus.SUGGESTED, edited.review?.actionCandidates?.single()?.status)
        assertNull(edited.review?.actionCandidates?.single()?.target)
        assertTrue(edited.reviewedCandidateIds.isEmpty())
        assertFalse(edited.approvedActionsConfirmed)
        assertTrue(edited.approvedExports().isEmpty())
        assertEquals(confirmed.sourceRevision + 1, edited.sourceRevision)
        assertThrows(IllegalArgumentException::class.java) { edited.confirmApprovedActions() }
    }

    @Test
    fun `all source review edits advance revision but confirmation does not`() {
        val source = sourceSession()
        val added = source.addSourceAction("a1", "Send draft", listOf(source.utterances.single().id))
        val accepted = added.reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.QUEST)
        val confirmed = accepted.confirmApprovedActions()
        val reset = confirmed.resetActionReview("a1")
        val dismissed = reset.reviewAction("a1", CandidateStatus.DISMISSED)
        val actionEdited = dismissed.editActionCandidateText("a1", "Revised draft")
        val translationEdited = actionEdited.editFinalTranslation(source.utterances.single().id, "User translation")
        val withReviewLines = translationEdited.copy(
            review = requireNotNull(translationEdited.review).copy(summary = listOf("Summary"), decisions = listOf("Decision")),
        )
        val summaryEdited = withReviewLines.editSummary(0, "Updated summary")
        val decisionEdited = summaryEdited.editDecision(0, "Updated decision")
        val sourceEdited = decisionEdited.editSourceTranscript(source.utterances.single().id, "Updated source")

        assertEquals(0L, source.sourceRevision)
        assertEquals(1L, added.sourceRevision)
        assertEquals(2L, accepted.sourceRevision)
        assertEquals(accepted.sourceRevision, confirmed.sourceRevision)
        assertEquals(3L, reset.sourceRevision)
        assertEquals(4L, dismissed.sourceRevision)
        assertEquals(5L, actionEdited.sourceRevision)
        assertEquals(6L, translationEdited.sourceRevision)
        assertEquals(7L, summaryEdited.sourceRevision)
        assertEquals(8L, decisionEdited.sourceRevision)
        assertEquals(9L, sourceEdited.sourceRevision)
    }

    @Test
    fun `source bounds reject blank oversized input and too many actions`() {
        for (text in listOf(" ", "x".repeat(ConversationSession.MAX_SOURCE_TEXT_LENGTH + 1))) {
            assertThrows(IllegalArgumentException::class.java) {
                ConversationSession.fromText("text", text, 10L)
            }
            assertThrows(IllegalArgumentException::class.java) {
                sourceSession().editSourceTranscript("text-source-1", text)
            }
        }
        assertEquals(4_000, ConversationSession.fromText("max", "x".repeat(4_000), 0L).utterances.single().transcript.length)
        val source = sourceSession()
        val evidence = listOf(source.utterances.single().id)
        for (text in listOf(" ", "x".repeat(ConversationSession.MAX_ACTION_TEXT_LENGTH + 1))) {
            assertThrows(IllegalArgumentException::class.java) { source.addSourceAction("a1", text, evidence) }
            assertThrows(IllegalArgumentException::class.java) { withAction().editActionCandidateText("a1", text) }
        }
        var bounded = source
        repeat(ConversationSession.MAX_ACTION_CANDIDATES) { index ->
            bounded = bounded.addSourceAction("a$index", "x".repeat(200), evidence)
        }
        assertEquals(20, bounded.review?.actionCandidates?.size)
        assertThrows(IllegalArgumentException::class.java) { bounded.addSourceAction("overflow", "Extra", evidence) }
    }

    @Test
    fun `source review rejects oversized live originals without altering capture`() {
        val listening = readySession().start(10L)
        assertThrows(IllegalArgumentException::class.java) {
            listening.appendUtterance(utterance("long", 0).copy(transcript = "x".repeat(4_001))).stop(20L).openSourceReview()
        }
        var bounded = listening
        repeat(ConversationSession.MAX_UTTERANCES) { index ->
            bounded = bounded.appendUtterance(utterance("u$index", index))
        }
        assertEquals(50, bounded.utterances.size)
        assertThrows(IllegalArgumentException::class.java) { bounded.appendUtterance(utterance("extra", 50)).stop(20L).openSourceReview() }
    }

    @Test
    fun `source exception cannot relax default scripted translation invariant`() {
        val source = sourceSession()
        assertThrows(IllegalArgumentException::class.java) { source.copy(sourceOnlyReview = false) }
        assertThrows(IllegalArgumentException::class.java) { readySession().copy(sourceOnlyReview = true) }
        val processing = readySession().start(10L).appendUtterance(utterance("u1", 0)).stop(20L)
        assertThrows(IllegalArgumentException::class.java) {
            processing.completeProcessing(
                ConversationPostProcessingResult(emptyList(), ConversationReview(emptyList(), emptyList(), emptyList())),
            )
        }
        val strict = processing.completeProcessing(
            ConversationPostProcessingResult(
                listOf(CorrectedTranslation("u1", "Corrected translation")),
                ConversationReview(emptyList(), emptyList(), emptyList()),
            ),
        )
        assertFalse(strict.sourceOnlyReview)
        assertEquals(FinalTranslationProvenance.FULL_CONTEXT, strict.utterances.single().finalTranslationProvenance)
        assertThrows(IllegalArgumentException::class.java) { strict.editSourceTranscript("u1", "New source") }
        assertThrows(IllegalArgumentException::class.java) { strict.addSourceAction("a1", "Manual", listOf("u1")) }
    }

    private fun readySession() = ConversationSession(id = "live", sourceLanguage = "ja", targetLanguage = "ko")

    private fun sourceSession() = ConversationSession.fromText("text", "Send the draft", 10L)

    private fun withAction(): ConversationSession {
        val source = sourceSession()
        return source.addSourceAction("a1", "Send the draft", listOf(source.utterances.single().id))
    }

    private fun utterance(id: String, sequence: Int) = Utterance(
        id = id,
        sequence = sequence,
        startedAt = 11L,
        endedAt = 12L,
        transcript = "Send the draft",
    )

    @Test
    fun failedCaptureKeepsItsConfirmedSourceReviewable() {
        val captured = ConversationSession(id = "s", sourceLanguage = "ja", targetLanguage = "ko")
            .start(100L)
            .appendUtterance(Utterance("u1", 0, 110L, 200L, Speaker.SELF, "確定した文"))
        listOf(ConversationErrorSeverity.FATAL, ConversationErrorSeverity.RECOVERABLE).forEach { severity ->
            val review = captured.fail("stopped", severity).stopAfterError(now = 50L).openSourceReview()

            assertEquals("確定した文", review.utterances.single().transcript)
            assertEquals(200L, review.endedAt)
            assertNull(review.error)
        }
    }

    @Test
    fun onlyAStartedFailedCaptureCanBeStoppedAfterAnError() {
        val ready = ConversationSession(id = "s", sourceLanguage = "ja", targetLanguage = "ko")
        assertThrows(IllegalArgumentException::class.java) { ready.start(1L).stopAfterError(2L) }
        assertThrows(IllegalArgumentException::class.java) {
            ready.fail("unsupported", ConversationErrorSeverity.FATAL).stopAfterError(2L)
        }
    }

    @Test
    fun captureCanStopWhenTheClockMovedBackwards() {
        val captured = ConversationSession(id = "s", sourceLanguage = "ja", targetLanguage = "ko")
            .start(100L)
            .appendUtterance(Utterance("u1", 0, 110L, 200L, Speaker.SELF, "文"))

        assertEquals(200L, captured.stopCapture(now = 50L).endedAt)
        assertEquals(300L, captured.stopCapture(now = 300L).endedAt)
    }
}
