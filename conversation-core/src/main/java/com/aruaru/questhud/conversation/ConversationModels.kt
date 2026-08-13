package com.aruaru.questhud.conversation

enum class ConversationStatus {
    READY,
    LISTENING,
    PAUSED,
    PROCESSING,
    REVIEW,
    ERROR,
    CLOSED,
}

enum class ConversationErrorSeverity {
    RECOVERABLE,
    FATAL,
}

data class ConversationError(
    val message: String,
    val severity: ConversationErrorSeverity,
    val retryStatus: ConversationStatus,
) {
    init {
        require(message.isNotBlank()) { "Conversation error message cannot be blank" }
        require(
            retryStatus == ConversationStatus.READY ||
                retryStatus == ConversationStatus.LISTENING ||
                retryStatus == ConversationStatus.PAUSED ||
                retryStatus == ConversationStatus.PROCESSING,
        ) { "Conversation error retry status must be an active workflow state" }
    }
}

enum class Speaker {
    SELF,
    PARTICIPANT,
    UNKNOWN,
}

enum class ProcessingLocation {
    ON_DEVICE,
    CLOUD_OPT_IN,
    MIXED,
}

enum class CandidateStatus {
    SUGGESTED,
    ACCEPTED,
    DISMISSED,
}

enum class CandidateTarget {
    QUEST,
    CALENDAR,
    TASKS,
}

enum class FinalTranslationProvenance {
    FULL_CONTEXT,
    USER_EDITED,
}

data class Participant(
    val label: String = DEFAULT_PARTICIPANT_LABEL,
    val contactLookupKey: String? = null,
) {
    init {
        require(label.isNotBlank()) { "Participant label cannot be blank" }
        require(contactLookupKey == null || contactLookupKey.isNotBlank()) {
            "Contact lookup key cannot be blank"
        }
    }

    companion object {
        const val DEFAULT_PARTICIPANT_LABEL = "행인1"
    }
}

data class Utterance(
    val id: String,
    val sequence: Int,
    val startedAt: Long,
    val endedAt: Long,
    val speaker: Speaker = Speaker.UNKNOWN,
    val transcript: String,
    val liveTranslation: String? = null,
    val finalTranslation: String? = null,
    val finalTranslationProvenance: FinalTranslationProvenance? = null,
    val userEdited: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "Utterance id cannot be blank" }
        require(sequence >= 0) { "Utterance sequence cannot be negative" }
        require(startedAt >= 0L && endedAt >= 0L) { "Utterance timestamps cannot be negative" }
        require(endedAt >= startedAt) { "Utterance cannot end before it starts" }
        require(transcript.isNotBlank()) { "Transcript cannot be blank" }
        require((finalTranslation == null) == (finalTranslationProvenance == null)) {
            "Final translation and its provenance must be set together"
        }
        require(finalTranslation == null || finalTranslation.isNotBlank()) {
            "Final translation cannot be blank"
        }
        require(userEdited == (finalTranslationProvenance == FinalTranslationProvenance.USER_EDITED)) {
            "User-edited state must match final translation provenance"
        }
    }
}

data class ActionCandidate(
    val id: String,
    val text: String,
    val assignee: Speaker = Speaker.UNKNOWN,
    val dueAt: Long? = null,
    val evidenceUtteranceIds: List<String> = emptyList(),
    val status: CandidateStatus = CandidateStatus.SUGGESTED,
    val target: CandidateTarget? = null,
) {
    init {
        require(id.isNotBlank()) { "Action candidate id cannot be blank" }
        require(text.isNotBlank()) { "Action candidate text cannot be blank" }
        require(evidenceUtteranceIds.isNotEmpty()) {
            "Action candidates require at least one evidence utterance"
        }
        require(evidenceUtteranceIds.all(String::isNotBlank)) {
            "Action evidence ids cannot be blank"
        }
        require(evidenceUtteranceIds.distinct().size == evidenceUtteranceIds.size) {
            "Action evidence ids must be unique"
        }
        require(status != CandidateStatus.ACCEPTED || target != null) {
            "Accepted action candidates require an explicit target"
        }
        require(status == CandidateStatus.ACCEPTED || target == null) {
            "Only accepted action candidates can have a target"
        }
        require(target != CandidateTarget.CALENDAR || dueAt != null) {
            "Calendar action candidates require a due date and time"
        }
    }
}

data class ConversationReview(
    val summary: List<String>,
    val decisions: List<String>,
    val actionCandidates: List<ActionCandidate>,
)

data class CorrectedTranslation(
    val utteranceId: String,
    val text: String,
) {
    init {
        require(utteranceId.isNotBlank()) { "Corrected translation requires an utterance id" }
        require(text.isNotBlank()) { "Corrected translation cannot be blank" }
    }
}

data class ConversationPostProcessingResult(
    val correctedTranslations: List<CorrectedTranslation>,
    val review: ConversationReview,
)

data class ApprovedActionExport(
    val candidateId: String,
    val text: String,
    val target: CandidateTarget,
    val assignee: Speaker,
    val dueAt: Long?,
    val evidenceUtteranceIds: List<String>,
)
