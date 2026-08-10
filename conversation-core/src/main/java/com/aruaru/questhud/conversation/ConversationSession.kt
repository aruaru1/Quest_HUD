package com.aruaru.questhud.conversation

data class ConversationSession(
    val id: String,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val status: ConversationStatus = ConversationStatus.READY,
    val participant: Participant = Participant(),
    val sourceLanguage: String,
    val targetLanguage: String,
    val processingLocation: ProcessingLocation = ProcessingLocation.ON_DEVICE,
    val draftTranscript: String = "",
    val utterances: List<Utterance> = emptyList(),
    val review: ConversationReview? = null,
) {
    init {
        require(id.isNotBlank()) { "Conversation id cannot be blank" }
        require(sourceLanguage.isNotBlank()) { "Source language cannot be blank" }
        require(targetLanguage.isNotBlank()) { "Target language cannot be blank" }
        require(sourceLanguage != targetLanguage) { "Source and target languages must differ" }
    }

    val isMicrophoneAllowed: Boolean
        get() = status == ConversationStatus.LISTENING

    fun start(now: Long): ConversationSession {
        require(status == ConversationStatus.READY) { "Only a ready conversation can start" }
        return copy(startedAt = now, status = ConversationStatus.LISTENING)
    }

    fun pause(): ConversationSession {
        require(status == ConversationStatus.LISTENING) { "Only a listening conversation can pause" }
        return copy(status = ConversationStatus.PAUSED, draftTranscript = "")
    }

    fun resume(): ConversationSession {
        require(status == ConversationStatus.PAUSED) { "Only a paused conversation can resume" }
        return copy(status = ConversationStatus.LISTENING)
    }

    fun updateDraft(transcript: String): ConversationSession {
        require(status == ConversationStatus.LISTENING) { "Drafts require active listening" }
        return copy(draftTranscript = transcript)
    }

    fun appendUtterance(utterance: Utterance): ConversationSession {
        require(status == ConversationStatus.LISTENING) { "Utterances require active listening" }
        require(utterances.none { it.id == utterance.id }) { "Utterance id already exists" }
        require(utterance.sequence == utterances.size) { "Utterance sequence must be contiguous" }
        return copy(utterances = utterances + utterance, draftTranscript = "")
    }

    fun stop(now: Long): ConversationSession {
        require(status == ConversationStatus.LISTENING || status == ConversationStatus.PAUSED) {
            "Only an active conversation can stop"
        }
        return copy(
            endedAt = now,
            status = ConversationStatus.PROCESSING,
            draftTranscript = "",
        )
    }

    fun completeProcessing(result: ConversationPostProcessingResult): ConversationSession {
        require(status == ConversationStatus.PROCESSING) { "Post-processing is not active" }
        val utteranceIds = utterances.mapTo(mutableSetOf()) { it.id }
        val correctedIds = result.correctedTranslations.map { it.utteranceId }
        require(correctedIds.distinct().size == correctedIds.size) {
            "Each utterance can have only one corrected translation"
        }
        require(correctedIds.all(utteranceIds::contains)) {
            "Corrected translations must reference this conversation"
        }
        require(result.review.actionCandidates.all { candidate ->
            candidate.evidenceUtteranceIds.all(utteranceIds::contains)
        }) { "Action evidence must reference this conversation" }
        val corrections = result.correctedTranslations.associate { it.utteranceId to it.text }
        val correctedUtterances = utterances.map { utterance ->
            corrections[utterance.id]?.let { utterance.copy(finalTranslation = it) } ?: utterance
        }
        return copy(
            status = ConversationStatus.REVIEW,
            utterances = correctedUtterances,
            review = result.review,
        )
    }

    fun reviewAction(
        candidateId: String,
        decision: CandidateStatus,
        target: CandidateTarget? = null,
    ): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Actions can only be reviewed after processing" }
        require(decision != CandidateStatus.SUGGESTED) { "Review must accept or dismiss the candidate" }
        require(decision != CandidateStatus.ACCEPTED || target != null) {
            "Accepting an action requires an explicit Quest, Calendar, or Tasks target"
        }
        val currentReview = requireNotNull(review)
        require(currentReview.actionCandidates.any { it.id == candidateId }) { "Unknown action candidate" }
        val updated = currentReview.actionCandidates.map { candidate ->
            if (candidate.id == candidateId) candidate.copy(status = decision, target = target) else candidate
        }
        return copy(review = currentReview.copy(actionCandidates = updated))
    }

    fun approvedExports(): List<ApprovedActionExport> = review?.actionCandidates.orEmpty()
        .filter { it.status == CandidateStatus.ACCEPTED }
        .map { candidate ->
            ApprovedActionExport(
                candidateId = candidate.id,
                text = candidate.text,
                target = requireNotNull(candidate.target),
                dueAt = candidate.dueAt,
                evidenceUtteranceIds = candidate.evidenceUtteranceIds,
            )
        }

    fun renameParticipant(label: String): ConversationSession =
        copy(participant = participant.copy(label = label))

    fun linkContact(lookupKey: String?): ConversationSession =
        copy(participant = participant.copy(contactLookupKey = lookupKey))

    fun close(): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Only a reviewed conversation can close" }
        return copy(status = ConversationStatus.CLOSED)
    }
}
