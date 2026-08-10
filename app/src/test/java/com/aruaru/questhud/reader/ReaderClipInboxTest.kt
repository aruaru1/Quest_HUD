package com.aruaru.questhud.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderClipInboxTest {
    @Test
    fun `take consumes pending clip once`() {
        val clip = ReaderClip.create(selectedText = "private draft", now = 1L)

        ReaderClipInbox.offer(clip)

        assertEquals(clip, ReaderClipInbox.take())
        assertNull(ReaderClipInbox.take())
    }
}
