package com.aruaru.questhud.reader

import java.net.URI
import java.util.UUID

data class ReaderClip(
    val id: String,
    val title: String,
    val sourceUrl: String?,
    val selectedText: String,
    val capturedAt: Long,
    val sourceApp: String?,
) {
    fun toReaderParagraphs(): List<String> = selectedText
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .split(Regex("\\n\\s*\\n|\\n"))
        .map(String::trim)
        .filter(String::isNotEmpty)
        .flatMap { it.chunkForReader(MAX_READER_SEGMENT_LENGTH) }

    companion object {
        const val MAX_TITLE_LENGTH = 200
        const val MAX_URL_LENGTH = 2_048
        const val MAX_TEXT_LENGTH = 6_000
        const val MAX_SOURCE_APP_LENGTH = 200
        private const val MAX_ID_LENGTH = 200
        private const val MAX_READER_SEGMENT_LENGTH = 220
        private const val MAX_FUTURE_SKEW_MILLIS = 5 * 60 * 1_000L

        fun create(
            id: String? = null,
            title: String? = null,
            sourceUrl: String? = null,
            selectedText: String,
            capturedAt: Long? = null,
            sourceApp: String? = null,
            now: Long = System.currentTimeMillis(),
        ): ReaderClip {
            val cleanText = selectedText.trim()
            require(cleanText.isNotEmpty()) { "Shared text is empty" }
            require(cleanText.length <= MAX_TEXT_LENGTH) {
                "Shared text must be $MAX_TEXT_LENGTH characters or fewer"
            }

            val cleanTitle = title.cleanOptional(MAX_TITLE_LENGTH) ?: "Shared clip"
            val cleanUrl = sourceUrl.cleanOptional(MAX_URL_LENGTH)?.also(::requireWebUrl)
            val cleanSourceApp = sourceApp.cleanOptional(MAX_SOURCE_APP_LENGTH)
            val cleanId = id.cleanOptional(MAX_ID_LENGTH) ?: UUID.randomUUID().toString()
            val cleanCapturedAt = capturedAt
                ?.takeIf { it in 1..(now + MAX_FUTURE_SKEW_MILLIS) }
                ?: now

            return ReaderClip(
                id = cleanId,
                title = cleanTitle,
                sourceUrl = cleanUrl,
                selectedText = cleanText,
                capturedAt = cleanCapturedAt,
                sourceApp = cleanSourceApp,
            )
        }

        private fun requireWebUrl(value: String) {
            val uri = runCatching { URI(value) }.getOrNull()
            require(uri != null && uri.isAbsolute && uri.host != null && uri.scheme.lowercase() in setOf("http", "https")) {
                "Source URL must use http or https"
            }
        }
    }
}

private fun String?.cleanOptional(maxLength: Int): String? = this
    ?.trim()
    ?.takeIf(String::isNotEmpty)
    ?.also { require(it.length <= maxLength) { "Shared field is too long" } }

private fun String.chunkForReader(maxLength: Int): List<String> {
    if (length <= maxLength) return listOf(this)
    val chunks = mutableListOf<String>()
    var remaining = this
    while (remaining.length > maxLength) {
        val splitAt = remaining.lastIndexOf(' ', startIndex = maxLength).takeIf { it > maxLength / 2 }
            ?: maxLength
        chunks += remaining.substring(0, splitAt).trim()
        remaining = remaining.substring(splitAt).trimStart()
    }
    if (remaining.isNotEmpty()) chunks += remaining
    return chunks
}
