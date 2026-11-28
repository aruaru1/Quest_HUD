package com.aruaru.questhud.dex

import com.aruaru.questhud.reader.ReaderClip

data class ClipDraft(
    val title: String = "",
    val sourceUrl: String = "",
    val selectedText: String = "",
) {
    fun toReaderClip(
        id: String? = null,
        now: Long = System.currentTimeMillis(),
    ): ReaderClip = ReaderClip.create(
        id = id,
        title = title,
        sourceUrl = sourceUrl,
        selectedText = selectedText,
        capturedAt = now,
        sourceApp = SOURCE_APP,
        now = now,
    )

    companion object {
        const val SOURCE_APP = "PolaPoint XR DeX"

        fun fromShare(
            selectedText: CharSequence?,
            title: String?,
            sourceUrl: String?,
        ): ClipDraft = ClipDraft(
            title = title.orEmpty(),
            sourceUrl = sourceUrl.orEmpty(),
            selectedText = selectedText?.toString().orEmpty(),
        )
    }
}
