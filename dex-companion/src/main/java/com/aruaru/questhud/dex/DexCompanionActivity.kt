package com.aruaru.questhud.dex

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aruaru.questhud.reader.ReaderClipHandoff

class DexCompanionActivity : ComponentActivity() {
    private var incomingDraft by mutableStateOf(ClipDraft())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receiveShare(intent)
        setContent {
            DexCompanionApp(
                incomingDraft = incomingDraft,
                onSend = ::sendToQuestHud,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShare(intent)
    }

    private fun receiveShare(incomingIntent: Intent) {
        if (incomingIntent.action != Intent.ACTION_SEND || incomingIntent.type != ReaderClipHandoff.MIME_TYPE) return
        incomingDraft = ClipDraft.fromShare(
            selectedText = incomingIntent.getCharSequenceExtra(Intent.EXTRA_TEXT),
            title = incomingIntent.getStringExtra(Intent.EXTRA_SUBJECT),
            sourceUrl = incomingIntent.getStringExtra(ReaderClipHandoff.EXTRA_SOURCE_URL),
        )
    }

    private fun sendToQuestHud(draft: ClipDraft): String? = runCatching {
        val clip = draft.toReaderClip()
        val handoff = Intent(Intent.ACTION_SEND).apply {
            type = ReaderClipHandoff.MIME_TYPE
            setPackage(ReaderClipHandoff.QUEST_HUD_PACKAGE)
            putExtra(Intent.EXTRA_TEXT, clip.selectedText)
            putExtra(Intent.EXTRA_SUBJECT, clip.title)
            putExtra(ReaderClipHandoff.EXTRA_CLIP_ID, clip.id)
            clip.sourceUrl?.let { putExtra(ReaderClipHandoff.EXTRA_SOURCE_URL, it) }
            putExtra(ReaderClipHandoff.EXTRA_CAPTURED_AT, clip.capturedAt)
            putExtra(ReaderClipHandoff.EXTRA_SOURCE_APP, clip.sourceApp)
        }
        startActivity(handoff)
    }.exceptionOrNull()?.let { error ->
        when (error) {
            is ActivityNotFoundException -> "Quest HUD is not installed on this device."
            else -> error.message ?: "The clip could not be sent."
        }
    }
}
