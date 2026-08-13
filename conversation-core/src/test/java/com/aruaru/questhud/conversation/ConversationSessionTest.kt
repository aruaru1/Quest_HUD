package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationSessionTest {
    @Test
    fun `microphone is allowed only while user-started session is listening`() {
        val ready = session()
        val listening = ready.start(now = 10L)
        val paused = listening.pause()
        val resumed = paused.resume()
        val processing = resumed.stop(now = 20L)

        assertFalse(ready.isMicrophoneAllowed)
        assertTrue(listening.isMicrophoneAllowed)
        assertFalse(paused.isMicrophoneAllowed)
        assertTrue(resumed.isMicrophoneAllowed)
        assertFalse(processing.isMicrophoneAllowed)
    }

    @Test
    fun `live and final translations remain separate`() {
        val utterance = Utterance(
            id = "u1",
            sequence = 0,
            startedAt = 11L,
            endedAt = 12L,
            transcript = "회의는 내일입니다",
            liveTranslation = "The meeting is tomorrow",
        )

        val processing = session().start(10L).appendUtterance(utterance).stop(20L)
        val updated = processing.completeProcessing(
            ConversationPostProcessingResult(
                correctedTranslations = listOf(
                    CorrectedTranslation("u1", "Our meeting is scheduled for tomorrow"),
                ),
                review = ConversationReview(emptyList(), emptyList(), emptyList()),
            ),
        )

        assertEquals("The meeting is tomorrow", updated.utterances.single().liveTranslation)
        assertEquals("Our meeting is scheduled for tomorrow", updated.utterances.single().finalTranslation)
        assertEquals(
            FinalTranslationProvenance.FULL_CONTEXT,
            updated.utterances.single().finalTranslationProvenance,
        )
    }

    @Test
    fun `target selection cannot export before explicit final confirmation`() {
        val utterance = utterance()
        val review = ConversationReview(
            summary = listOf("Follow-up agreed"),
            decisions = listOf("Send the draft tomorrow"),
            actionCandidates = listOf(
                ActionCandidate(
                    id = "a1",
                    text = "Send the draft",
                    assignee = Speaker.SELF,
                    evidenceUtteranceIds = listOf("u1"),
                ),
            ),
        )
        val reviewing = session().start(10L).appendUtterance(utterance).stop(20L).completeProcessing(
            ConversationPostProcessingResult(
                correctedTranslations = listOf(CorrectedTranslation("u1", "Send the draft tomorrow")),
                review = review,
            ),
        )

        assertTrue(reviewing.approvedExports().isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            reviewing.reviewAction("a1", CandidateStatus.ACCEPTED)
        }

        val accepted = reviewing.reviewAction(
            candidateId = "a1",
            decision = CandidateStatus.ACCEPTED,
            target = CandidateTarget.TASKS,
        )
        assertTrue(accepted.approvedExports().isEmpty())

        val confirmed = accepted.confirmApprovedActions()
        assertEquals(CandidateTarget.TASKS, confirmed.approvedExports().single().target)
        assertEquals(Speaker.SELF, confirmed.approvedExports().single().assignee)

        val closed = confirmed.close()
        assertFalse(closed.approvedActionsConfirmed)
        assertTrue(closed.approvedExports().isEmpty())
    }

    @Test
    fun `final confirmation requires an explicit decision for every candidate and an acceptance`() {
        val reviewing = processingSession().completeProcessing(
            validResult(
                candidates = listOf(
                    actionCandidate(),
                    actionCandidate().copy(id = "a2", text = "Archive the notes"),
                ),
            ),
        )
        val partiallyReviewed = reviewing.reviewAction(
            "a1",
            CandidateStatus.ACCEPTED,
            CandidateTarget.QUEST,
        )

        assertThrows(IllegalArgumentException::class.java) {
            partiallyReviewed.confirmApprovedActions()
        }

        val allDismissed = reviewing
            .reviewAction("a1", CandidateStatus.DISMISSED)
            .reviewAction("a2", CandidateStatus.DISMISSED)
        assertThrows(IllegalArgumentException::class.java) {
            allDismissed.confirmApprovedActions()
        }

        val confirmed = partiallyReviewed
            .reviewAction("a2", CandidateStatus.DISMISSED)
            .confirmApprovedActions()
        assertEquals(listOf("a1"), confirmed.approvedExports().map { it.candidateId })
    }

    @Test
    fun `calendar acceptance requires a due date and preserves it in export`() {
        val withoutDueAt = processingSession().completeProcessing(validResult())
        assertThrows(IllegalArgumentException::class.java) {
            withoutDueAt.reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.CALENDAR)
        }

        val reviewing = processingSession().completeProcessing(
            validResult(candidates = listOf(actionCandidate().copy(dueAt = 30L))),
        )
        val exported = reviewing
            .reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.CALENDAR)
            .confirmApprovedActions()
            .approvedExports()
            .single()

        assertEquals(CandidateTarget.CALENDAR, exported.target)
        assertEquals(30L, exported.dueAt)
        assertEquals(Speaker.SELF, exported.assignee)
    }

    @Test
    fun `post-processing rejects pre-approved action candidates`() {
        val processing = processingSession()
        val invalid = validResult(
            candidates = listOf(
                actionCandidate().copy(
                    status = CandidateStatus.ACCEPTED,
                    target = CandidateTarget.QUEST,
                ),
            ),
        )

        assertThrows(IllegalArgumentException::class.java) {
            processing.completeProcessing(invalid)
        }
    }

    @Test
    fun `post-processing requires unique action candidate ids`() {
        val processing = processingSession()
        val invalid = validResult(candidates = listOf(actionCandidate(), actionCandidate()))

        assertThrows(IllegalArgumentException::class.java) {
            processing.completeProcessing(invalid)
        }
    }

    @Test
    fun `action candidates require non-empty unique evidence`() {
        assertThrows(IllegalArgumentException::class.java) {
            ActionCandidate(id = "a1", text = "No evidence")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ActionCandidate(
                id = "a1",
                text = "Duplicate evidence",
                evidenceUtteranceIds = listOf("u1", "u1"),
            )
        }
    }

    @Test
    fun `post-processing requires one corrected translation per utterance`() {
        val processing = processingSession()

        assertThrows(IllegalArgumentException::class.java) {
            processing.completeProcessing(
                validResult(corrections = emptyList()),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            processing.completeProcessing(
                validResult(
                    corrections = listOf(
                        CorrectedTranslation("u1", "Corrected"),
                        CorrectedTranslation("u1", "Duplicate"),
                    ),
                ),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            processing.completeProcessing(
                validResult(corrections = listOf(CorrectedTranslation("other", "Foreign"))),
            )
        }
    }

    @Test
    fun `empty conversation accepts an exactly empty post-processing result`() {
        val processing = session().start(10L).stop(20L)
        val reviewing = processing.completeProcessing(
            ConversationPostProcessingResult(
                correctedTranslations = emptyList(),
                review = ConversationReview(emptyList(), emptyList(), emptyList()),
            ),
        )

        assertEquals(ConversationStatus.REVIEW, reviewing.status)
        assertTrue(reviewing.utterances.isEmpty())
        assertTrue(reviewing.approvedExports().isEmpty())
    }

    @Test
    fun `constructor rejects inconsistent status timestamps review and final translation state`() {
        val listening = session().start(10L)
        assertThrows(IllegalArgumentException::class.java) {
            listening.copy(startedAt = null)
        }

        val processing = processingSession()
        assertThrows(IllegalArgumentException::class.java) {
            processing.copy(endedAt = null)
        }

        val reviewing = processing.completeProcessing(validResult())
        assertThrows(IllegalArgumentException::class.java) {
            reviewing.copy(review = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            reviewing.copy(
                utterances = reviewing.utterances.map {
                    it.copy(finalTranslation = null, finalTranslationProvenance = null)
                },
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            utterance().copy(
                finalTranslation = "Edited",
                finalTranslationProvenance = FinalTranslationProvenance.USER_EDITED,
                userEdited = false,
            )
        }
    }

    @Test
    fun `participant defaults to passerby and contact linking is manual`() {
        val initial = session()

        assertEquals("행인1", initial.participant.label)
        assertEquals(null, initial.participant.contactLookupKey)

        val linked = initial.renameParticipant("민지").linkContact("user-selected-lookup-key")
        assertEquals("민지", linked.participant.label)
        assertEquals("user-selected-lookup-key", linked.participant.contactLookupKey)
    }

    @Test
    fun `post-processing rejects evidence from another conversation`() {
        val reviewing = session().start(10L).appendUtterance(utterance()).stop(20L)
        val invalid = ConversationReview(
            summary = emptyList(),
            decisions = emptyList(),
            actionCandidates = listOf(
                ActionCandidate("a1", "Unknown evidence", evidenceUtteranceIds = listOf("other")),
            ),
        )

        assertThrows(IllegalArgumentException::class.java) {
            reviewing.completeProcessing(
                ConversationPostProcessingResult(
                    correctedTranslations = listOf(CorrectedTranslation("u1", "Corrected")),
                    review = invalid,
                ),
            )
        }
    }

    @Test
    fun `review edits preserve provenance and invalidate prior confirmation`() {
        val reviewing = processingSession().completeProcessing(validResult())
        val accepted = reviewing
            .editFinalTranslation("u1", "User-corrected translation")
            .editSummary(0, "Edited summary")
            .editDecision(0, "Edited decision")
            .editActionCandidateText("a1", "Edited action")
            .reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.TASKS)
            .confirmApprovedActions()

        assertEquals("User-corrected translation", accepted.utterances.single().finalTranslation)
        assertEquals(
            FinalTranslationProvenance.USER_EDITED,
            accepted.utterances.single().finalTranslationProvenance,
        )
        assertTrue(accepted.utterances.single().userEdited)
        assertEquals("Edited summary", accepted.review?.summary?.single())
        assertEquals("Edited decision", accepted.review?.decisions?.single())
        assertEquals("Edited action", accepted.approvedExports().single().text)

        val editedAfterConfirmation = accepted.editActionCandidateText("a1", "Needs reconfirmation")
        assertFalse(editedAfterConfirmation.approvedActionsConfirmed)
        assertTrue(editedAfterConfirmation.approvedExports().isEmpty())
    }

    @Test
    fun `undo resets target review tracking and confirmation`() {
        val confirmed = processingSession().completeProcessing(validResult())
            .reviewAction("a1", CandidateStatus.ACCEPTED, CandidateTarget.TASKS)
            .confirmApprovedActions()

        val reset = confirmed.resetActionReview("a1")

        val candidate = reset.review?.actionCandidates?.single()
        assertEquals(CandidateStatus.SUGGESTED, candidate?.status)
        assertEquals(null, candidate?.target)
        assertFalse("a1" in reset.reviewedCandidateIds)
        assertFalse(reset.approvedActionsConfirmed)
        assertTrue(reset.approvedExports().isEmpty())
    }

    @Test
    fun `recoverable error disables microphone and retries prior state`() {
        val listening = session().start(10L).updateDraft("partial")
        val failed = listening.fail("Recognizer disconnected", ConversationErrorSeverity.RECOVERABLE)

        assertEquals(ConversationStatus.ERROR, failed.status)
        assertFalse(failed.isMicrophoneAllowed)
        assertEquals("", failed.draftTranscript)
        assertEquals(ConversationStatus.LISTENING, failed.error?.retryStatus)

        val retried = failed.retryAfterError()
        assertEquals(ConversationStatus.LISTENING, retried.status)
        assertTrue(retried.isMicrophoneAllowed)
        assertEquals(null, retried.error)
    }

    @Test
    fun `fatal error cannot retry but can close`() {
        val failed = processingSession().fail("Unsupported recognizer", ConversationErrorSeverity.FATAL)

        assertFalse(failed.isMicrophoneAllowed)
        assertThrows(IllegalArgumentException::class.java) { failed.retryAfterError() }
        assertEquals(ConversationStatus.CLOSED, failed.close().status)
    }

    private fun session() = ConversationSession(
        id = "session-1",
        sourceLanguage = "ko",
        targetLanguage = "ja",
    )

    private fun utterance() = Utterance(
        id = "u1",
        sequence = 0,
        startedAt = 11L,
        endedAt = 12L,
        transcript = "내일까지 초안을 보내겠습니다",
    )

    private fun processingSession() = session().start(10L).appendUtterance(utterance()).stop(20L)

    private fun actionCandidate() = ActionCandidate(
        id = "a1",
        text = "Send the draft",
        assignee = Speaker.SELF,
        evidenceUtteranceIds = listOf("u1"),
    )

    private fun validResult(
        corrections: List<CorrectedTranslation> = listOf(CorrectedTranslation("u1", "Send the draft tomorrow")),
        candidates: List<ActionCandidate> = listOf(actionCandidate()),
    ) = ConversationPostProcessingResult(
        correctedTranslations = corrections,
        review = ConversationReview(
            summary = listOf("Follow-up agreed"),
            decisions = listOf("Send the draft tomorrow"),
            actionCandidates = candidates,
        ),
    )
}
