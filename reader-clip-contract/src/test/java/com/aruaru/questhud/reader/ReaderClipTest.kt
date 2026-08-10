package com.aruaru.questhud.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderClipTest {
    @Test
    fun createsValidatedClipAndPreservesProvenance() {
        val clip = ReaderClip.create(
            id = "clip-1",
            title = "  XR article  ",
            sourceUrl = "https://example.com/article",
            selectedText = "  First paragraph.\n\nSecond paragraph.  ",
            capturedAt = 1_000L,
            sourceApp = "browser",
            now = 2_000L,
        )

        assertEquals("clip-1", clip.id)
        assertEquals("XR article", clip.title)
        assertEquals("https://example.com/article", clip.sourceUrl)
        assertEquals(listOf("First paragraph.", "Second paragraph."), clip.toReaderParagraphs())
        assertEquals(1_000L, clip.capturedAt)
        assertEquals("browser", clip.sourceApp)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyText() {
        ReaderClip.create(selectedText = "   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedText() {
        ReaderClip.create(selectedText = "x".repeat(ReaderClip.MAX_TEXT_LENGTH + 1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonWebSourceUrl() {
        ReaderClip.create(
            sourceUrl = "file:///private/data.txt",
            selectedText = "Selected text",
        )
    }

    @Test
    fun breaksLongSelectionsIntoBoundedReaderSegments() {
        val text = List(180) { "reader" }.joinToString(" ")
        val segments = ReaderClip.create(selectedText = text).toReaderParagraphs()

        assertTrue(segments.size > 1)
        assertTrue(segments.all { it.length <= 220 })
        assertEquals(text, segments.joinToString(" "))
    }

    @Test
    fun replacesImplausibleCaptureTimeWithReceiptTime() {
        val clip = ReaderClip.create(
            selectedText = "Selected text",
            capturedAt = Long.MAX_VALUE,
            now = 50_000L,
        )

        assertEquals(50_000L, clip.capturedAt)
    }
}
