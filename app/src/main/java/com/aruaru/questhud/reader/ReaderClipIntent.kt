package com.aruaru.questhud.reader

import android.content.Intent

object ReaderClipIntentContract {
    const val EXTRA_CLIP_ID = "com.aruaru.questhud.extra.CLIP_ID"
    const val EXTRA_SOURCE_URL = "com.aruaru.questhud.extra.SOURCE_URL"
    const val EXTRA_CAPTURED_AT = "com.aruaru.questhud.extra.CAPTURED_AT"
    const val EXTRA_SOURCE_APP = "com.aruaru.questhud.extra.SOURCE_APP"
}

fun Intent.toReaderClip(
    sourcePackage: String? = null,
    now: Long = System.currentTimeMillis(),
): ReaderClip? {
    if (action != Intent.ACTION_SEND) return null
    require(type == "text/plain") { "Only plain text can be opened in Reader" }

    val selectedText = getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: ""
    val capturedAt = if (hasExtra(ReaderClipIntentContract.EXTRA_CAPTURED_AT)) {
        getLongExtra(ReaderClipIntentContract.EXTRA_CAPTURED_AT, now)
    } else {
        now
    }

    return ReaderClip.create(
        id = getStringExtra(ReaderClipIntentContract.EXTRA_CLIP_ID),
        title = getStringExtra(Intent.EXTRA_SUBJECT),
        sourceUrl = getStringExtra(ReaderClipIntentContract.EXTRA_SOURCE_URL),
        selectedText = selectedText,
        capturedAt = capturedAt,
        sourceApp = getStringExtra(ReaderClipIntentContract.EXTRA_SOURCE_APP) ?: sourcePackage,
        now = now,
    )
}
