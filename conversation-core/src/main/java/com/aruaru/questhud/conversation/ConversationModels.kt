package com.aruaru.questhud.conversation

enum class ConversationStatus {
    READY,
    LISTENING,
    PAUSED,
    PROCESSING,
    REVIEW,
    CLOSED,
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
    val userEdited: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "Utterance id cannot be blank" }
        require(sequence >= 0) { "Utterance sequence cannot be negative" }
        require(endedAt >= startedAt) { "Utterance cannot end before it starts" }
        require(transcript.isNotBlank()) { "Transcript cannot be blank" }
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
        require(status != CandidateStatus.ACCEPTED || target != null) {
            "Accepted action candidates require an explicit target"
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
    val dueAt: Long?,
    val evidenceUtteranceIds: List<String>,
)
