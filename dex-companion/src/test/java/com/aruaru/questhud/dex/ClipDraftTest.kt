package com.aruaru.questhud.dex

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipDraftTest {
    @Test
    fun sharedFieldsBecomeReaderClipProvenance() {
        val draft = ClipDraft.fromShare(
            selectedText = "Selected paragraph",
            title = "Source title",
            sourceUrl = "https://example.com/source",
        )

        val clip = draft.toReaderClip(id = "clip-1", now = 42L)

        assertEquals("clip-1", clip.id)
        assertEquals("Source title", clip.title)
        assertEquals("https://example.com/source", clip.sourceUrl)
        assertEquals("Selected paragraph", clip.selectedText)
        assertEquals(42L, clip.capturedAt)
        assertEquals(ClipDraft.SOURCE_APP, clip.sourceApp)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidSourceUrlIsRejectedBeforeHandoff() {
        ClipDraft(
            sourceUrl = "file:///private/page.html",
            selectedText = "Selected paragraph",
        ).toReaderClip()
    }
}
