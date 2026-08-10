package com.aruaru.questhud.dex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipDraftInboxTest {
    @Test
    fun `take consumes pending draft once`() {
        val draft = ClipDraft(selectedText = "private draft")

        ClipDraftInbox.offer(draft)

        assertEquals(draft, ClipDraftInbox.take())
        assertNull(ClipDraftInbox.take())
    }
}
