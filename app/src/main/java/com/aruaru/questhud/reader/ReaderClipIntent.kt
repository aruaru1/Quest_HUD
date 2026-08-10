package com.aruaru.questhud.reader

import android.content.Intent

fun Intent.toReaderClip(
    sourcePackage: String? = null,
    now: Long = System.currentTimeMillis(),
): ReaderClip? {
    if (action != Intent.ACTION_SEND) return null
    require(type == ReaderClipHandoff.MIME_TYPE) { "Only plain text can be opened in Reader" }

    val selectedText = getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: ""
    val capturedAt = if (hasExtra(ReaderClipHandoff.EXTRA_CAPTURED_AT)) {
        getLongExtra(ReaderClipHandoff.EXTRA_CAPTURED_AT, now)
    } else {
        now
    }

    return ReaderClip.create(
        id = getStringExtra(ReaderClipHandoff.EXTRA_CLIP_ID),
        title = getStringExtra(Intent.EXTRA_SUBJECT),
        sourceUrl = getStringExtra(ReaderClipHandoff.EXTRA_SOURCE_URL),
        selectedText = selectedText,
        capturedAt = capturedAt,
        sourceApp = getStringExtra(ReaderClipHandoff.EXTRA_SOURCE_APP) ?: sourcePackage,
        now = now,
    )
}
