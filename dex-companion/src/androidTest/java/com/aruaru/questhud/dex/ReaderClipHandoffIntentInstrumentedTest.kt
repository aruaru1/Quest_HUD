package com.aruaru.questhud.dex

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aruaru.questhud.reader.ReaderClipHandoff
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderClipHandoffIntentInstrumentedTest {
    @Test
    fun plainTextShareResolvesToTransientReceiver() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = ReaderClipHandoff.MIME_TYPE
            setPackage(context.packageName)
        }

        val resolved = context.packageManager.resolveActivity(intent, 0)

        assertEquals(ClipShareActivity::class.java.name, resolved?.activityInfo?.name)
    }

    @Test
    fun handoffTargetsQuestHudAndPreservesEveryField() {
        val clip = ClipDraft(
            title = "Source title",
            sourceUrl = "https://example.com/source",
            selectedText = "Selected paragraph",
        ).toReaderClip(id = "clip-1", now = 1_000L)

        val intent = clip.toQuestHudHandoffIntent()

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals(ReaderClipHandoff.MIME_TYPE, intent.type)
        assertEquals(ReaderClipHandoff.QUEST_HUD_PACKAGE, intent.`package`)
        assertEquals("Selected paragraph", intent.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("Source title", intent.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals("clip-1", intent.getStringExtra(ReaderClipHandoff.EXTRA_CLIP_ID))
        assertEquals("https://example.com/source", intent.getStringExtra(ReaderClipHandoff.EXTRA_SOURCE_URL))
        assertEquals(1_000L, intent.getLongExtra(ReaderClipHandoff.EXTRA_CAPTURED_AT, -1L))
        assertEquals(ClipDraft.SOURCE_APP, intent.getStringExtra(ReaderClipHandoff.EXTRA_SOURCE_APP))
    }
}
