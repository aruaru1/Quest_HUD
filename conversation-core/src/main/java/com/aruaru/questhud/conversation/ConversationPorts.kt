package com.aruaru.questhud.conversation

data class RecognitionCapability(
    val available: Boolean,
    val processingLocation: ProcessingLocation,
    val disclosure: String,
)

sealed interface TranscriptEvent {
    data class Draft(val text: String) : TranscriptEvent
    data class Final(
        val text: String,
        val startedAt: Long,
        val endedAt: Long,
    ) : TranscriptEvent

    data class RecoverableError(val message: String) : TranscriptEvent
    data class FatalError(val message: String) : TranscriptEvent
}

interface SpeechRecognizerPort {
    fun capability(): RecognitionCapability

    suspend fun start(onEvent: (TranscriptEvent) -> Unit)

    suspend fun stop()

    fun close()
}

interface LiveTranslationPort {
    suspend fun ensureModel(sourceLanguage: String, targetLanguage: String): Boolean

    suspend fun translate(text: String, sourceLanguage: String, targetLanguage: String): String

    fun close()
}

interface ConversationPostProcessor {
    suspend fun process(session: ConversationSession): ConversationPostProcessingResult
}

interface ApprovedActionPublisher {
    suspend fun publish(action: ApprovedActionExport): String
}
