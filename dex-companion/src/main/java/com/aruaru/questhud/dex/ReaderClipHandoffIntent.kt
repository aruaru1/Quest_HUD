package com.aruaru.questhud.dex

import android.content.Intent
import com.aruaru.questhud.reader.ReaderClip
import com.aruaru.questhud.reader.ReaderClipHandoff

fun ReaderClip.toQuestHudHandoffIntent(): Intent = Intent(Intent.ACTION_SEND).apply {
    type = ReaderClipHandoff.MIME_TYPE
    setPackage(ReaderClipHandoff.QUEST_HUD_PACKAGE)
    putExtra(Intent.EXTRA_TEXT, selectedText)
    putExtra(Intent.EXTRA_SUBJECT, title)
    putExtra(ReaderClipHandoff.EXTRA_CLIP_ID, id)
    sourceUrl?.let { putExtra(ReaderClipHandoff.EXTRA_SOURCE_URL, it) }
    putExtra(ReaderClipHandoff.EXTRA_CAPTURED_AT, capturedAt)
    putExtra(ReaderClipHandoff.EXTRA_SOURCE_APP, sourceApp)
}
