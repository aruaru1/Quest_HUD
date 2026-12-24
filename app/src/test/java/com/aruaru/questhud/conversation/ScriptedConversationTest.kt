package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptedConversationTest {
    private fun capturedSession(utteranceCount: Int): ConversationSession {
        var session = newScriptedConversation().start(1L)
        repeat(utteranceCount) {
            session = session.appendNextScriptedUtterance(10L + it)
        }
        return session.stop(100L)
    }

    @Test
    fun `zero utterances return an explicit safe result without fabricated outcomes`() {
        val processing = capturedSession(utteranceCount = 0)
        val result = scriptedPostProcessing(processing)

        assertTrue(result.correctedTranslations.isEmpty())
        assertEquals(
            listOf("인식된 발화가 없어 요약이나 액션을 생성하지 않았습니다."),
            result.review.summary,
        )
        assertTrue(result.review.decisions.isEmpty())
        assertTrue(result.review.actionCandidates.isEmpty())

        val reviewed = processing.completeProcessing(result)
        assertTrue(reviewed.utterances.isEmpty())
        assertTrue(reviewed.approvedExports().isEmpty())
    }

    @Test
    fun `one utterance reports only the captured request`() {
        val processing = capturedSession(utteranceCount = 1)
        val result = scriptedPostProcessing(processing)

        assertEquals(listOf("script-1"), result.correctedTranslations.map { it.utteranceId })
        assertEquals(
            listOf("내일 오후 기획서 검토 가능 여부를 묻는 요청이 있었습니다."),
            result.review.summary,
        )
        assertTrue(result.review.decisions.isEmpty())
        assertTrue(result.review.actionCandidates.isEmpty())

        val reviewed = processing.completeProcessing(result)
        assertEquals(
            "내일 오후에 기획서를 검토해 주실 수 있나요?",
            reviewed.utterances.single().finalTranslation,
        )
    }

    @Test
    fun `two utterances produce only the supported commitment and action`() {
        val processing = capturedSession(utteranceCount = 2)
        val result = scriptedPostProcessing(processing)

        assertEquals(
            listOf("script-1", "script-2"),
            result.correctedTranslations.map { it.utteranceId },
        )
        assertEquals(
            listOf("기획서 검토 요청에 답해 내일 오후 3시까지 의견을 보내겠다고 했습니다."),
            result.review.summary,
        )
        assertEquals(
            listOf("내일 오후 3시까지 기획서 검토 의견을 보냅니다."),
            result.review.decisions,
        )
        val action = result.review.actionCandidates.single()
        assertEquals("action-review-proposal", action.id)
        assertEquals(listOf("script-1", "script-2"), action.evidenceUtteranceIds)
        assertEquals(CandidateStatus.SUGGESTED, action.status)
        assertNull(action.target)

        val reviewed = processing.completeProcessing(result)
        assertTrue(reviewed.utterances.all { !it.finalTranslation.isNullOrBlank() })
        assertTrue(reviewed.approvedExports().isEmpty())
    }

    @Test
    fun `post-processing rejects utterances outside the scripted fixture`() {
        val processing = newScriptedConversation()
            .start(1L)
            .appendUtterance(
                Utterance(
                    id = "unexpected-1",
                    sequence = 0,
                    startedAt = 10L,
                    endedAt = 20L,
                    speaker = Speaker.PARTICIPANT,
                    transcript = "스크립트에 없는 발화",
                    liveTranslation = "지원되지 않는 입력",
                ),
            )
            .stop(100L)

        val error = assertThrows(IllegalArgumentException::class.java) {
            scriptedPostProcessing(processing)
        }
        assertEquals(
            "Scripted post-processing only supports the bundled scripted utterances",
            error.message,
        )
    }

    @Test
    fun `script drives complete capture and review flow without microphone`() {
        var session = capturedSession(utteranceCount = 3)
        val result = scriptedPostProcessing(session)

        assertEquals(
            listOf(
                "내일 오후에 기획서를 검토하고 의견을 전달하기로 했습니다.",
                "금요일에 최종본을 공유하기로 합의했습니다.",
            ),
            result.review.summary,
        )
        assertEquals(listOf("최종 기획서는 금요일에 공유합니다."), result.review.decisions)
        assertEquals(
            listOf("action-review-proposal", "action-share-final"),
            result.review.actionCandidates.map { it.id },
        )
        assertEquals(
            listOf("script-1", "script-2"),
            result.review.actionCandidates.first().evidenceUtteranceIds,
        )
        assertEquals(
            listOf("script-3"),
            result.review.actionCandidates.last().evidenceUtteranceIds,
        )

        session = session.completeProcessing(result)

        assertFalse(session.isMicrophoneAllowed)
        assertEquals(3, session.utterances.size)
        assertTrue(session.utterances.all { !it.liveTranslation.isNullOrBlank() })
        assertTrue(session.utterances.all { !it.finalTranslation.isNullOrBlank() })
        assertEquals(2, session.review?.actionCandidates?.size)
        assertTrue(session.approvedExports().isEmpty())
    }

    @Test
    fun `script stops adding lines when fixture is exhausted`() {
        var session = newScriptedConversation().start(1L)
        repeat(4) { session = session.appendNextScriptedUtterance(10L + it) }

        assertEquals(3, session.utterances.size)
        assertFalse(session.hasMoreScriptedUtterances())
    }

    @Test
    fun `scripted utterance timestamps never extend into the future`() {
        val capturedAt = 2_000L
        val session = newScriptedConversation()
            .start(1_000L)
            .appendNextScriptedUtterance(capturedAt)
        val utterance = session.utterances.single()

        assertEquals(capturedAt, utterance.endedAt)
        assertTrue(utterance.startedAt >= requireNotNull(session.startedAt))
        assertTrue(utterance.startedAt <= utterance.endedAt)
    }

    @Test
    fun `a clock that moves backwards keeps capture valid`() {
        val session = newScriptedConversation()
            .start(10_000L)
            .appendNextScriptedUtterance(12_000L)
            .appendNextScriptedUtterance(5_000L)

        assertEquals(2, session.utterances.size)
        assertEquals(12_000L, session.utterances.last().endedAt)
    }
}
