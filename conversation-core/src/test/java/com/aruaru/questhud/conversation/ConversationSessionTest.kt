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
    }

    @Test
    fun `suggested action cannot export before explicit approval and target selection`() {
        val utterance = utterance()
        val review = ConversationReview(
            summary = listOf("Follow-up agreed"),
            decisions = listOf("Send the draft tomorrow"),
            actionCandidates = listOf(
                ActionCandidate(
                    id = "a1",
                    text = "Send the draft",
                    evidenceUtteranceIds = listOf("u1"),
                ),
            ),
        )
        val reviewing = session().start(10L).appendUtterance(utterance).stop(20L).completeProcessing(
            ConversationPostProcessingResult(emptyList(), review),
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
        assertEquals(CandidateTarget.TASKS, accepted.approvedExports().single().target)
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
            reviewing.completeProcessing(ConversationPostProcessingResult(emptyList(), invalid))
        }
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
}
