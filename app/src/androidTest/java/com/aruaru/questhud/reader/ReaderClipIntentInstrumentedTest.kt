package com.aruaru.questhud.reader

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderClipIntentInstrumentedTest {
    @Test
    fun plainTextShareResolvesToTransientReceiver() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = ReaderClipHandoff.MIME_TYPE
            setPackage(context.packageName)
        }

        val resolved = context.packageManager.resolveActivity(intent, 0)

        assertEquals(ReaderClipShareActivity::class.java.name, resolved?.activityInfo?.name)
    }

    @Test
    fun standardHandoffMapsEveryField() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = ReaderClipHandoff.MIME_TYPE
            putExtra(Intent.EXTRA_TEXT, "Selected paragraph")
            putExtra(Intent.EXTRA_SUBJECT, "Source title")
            putExtra(ReaderClipHandoff.EXTRA_CLIP_ID, "clip-1")
            putExtra(ReaderClipHandoff.EXTRA_SOURCE_URL, "https://example.com/source")
            putExtra(ReaderClipHandoff.EXTRA_CAPTURED_AT, 1_000L)
            putExtra(ReaderClipHandoff.EXTRA_SOURCE_APP, "PolaPoint XR DeX")
        }

        val clip = intent.toReaderClip(now = 2_000L)

        requireNotNull(clip)
        assertEquals("clip-1", clip.id)
        assertEquals("Source title", clip.title)
        assertEquals("https://example.com/source", clip.sourceUrl)
        assertEquals("Selected paragraph", clip.selectedText)
        assertEquals(1_000L, clip.capturedAt)
        assertEquals("PolaPoint XR DeX", clip.sourceApp)
    }

    @Test
    fun rejectsNonPlainTextIntent() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_TEXT, "Selected paragraph")
        }

        assertThrows(IllegalArgumentException::class.java) {
            intent.toReaderClip(now = 2_000L)
        }
    }
}
