package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptedConversationTest {
    @Test
    fun `script drives complete capture and review flow without microphone`() {
        var session = newScriptedConversation().start(1L)
        while (session.hasMoreScriptedUtterances()) {
            session = session.appendNextScriptedUtterance(10L + session.utterances.size)
        }

        session = session.stop(100L)
        session = session.completeProcessing(scriptedPostProcessing(session))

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
}
