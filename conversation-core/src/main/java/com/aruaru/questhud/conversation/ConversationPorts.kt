package com.aruaru.questhud.conversation

data class RecognitionCapability(
    val available: Boolean,
    val processingLocation: ProcessingLocation,
    val disclosure: String,
) {
    init {
        require(disclosure.isNotBlank()) { "Recognition disclosure must not be blank" }
    }
}

data class SpeechRecognitionRequest(
    val languageTag: String,
) {
    init {
        require(languageTag.isNotBlank()) { "Recognition language tag must not be blank" }
    }
}

sealed interface TranscriptEvent {
    data object Ready : TranscriptEvent
    data object SpeechStarted : TranscriptEvent
    data object SpeechEnded : TranscriptEvent
    data object NoSpeech : TranscriptEvent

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

    fun start(request: SpeechRecognitionRequest, onEvent: (TranscriptEvent) -> Unit)

    fun finishCurrentSegment()

    fun cancel()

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
