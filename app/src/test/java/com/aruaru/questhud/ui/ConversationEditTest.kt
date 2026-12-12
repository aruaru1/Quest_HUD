package com.aruaru.questhud.ui

import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.ConversationSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationEditTest {
    @Test
    fun blankEditsAreRejectedAndOnlyActionTextHasTheActionLimit() {
        val limit = ConversationSession.MAX_ACTION_TEXT_LENGTH
        val blank = UiText.of(R.string.conversation_edit_blank)
        assertEquals(blank, reviewEditError(" \n\t"))
        assertEquals(blank, reviewEditError("　", limit))
        assertNull(reviewEditError("a".repeat(200), limit))
        val longText = "a".repeat(201)
        assertEquals(UiText.of(R.string.conversation_edit_too_long, 200), reviewEditError(longText, limit))
        assertNull(reviewEditError(longText))
        assertNull(reviewEditError(longText, ConversationSession.MAX_SOURCE_TEXT_LENGTH))
    }
}
