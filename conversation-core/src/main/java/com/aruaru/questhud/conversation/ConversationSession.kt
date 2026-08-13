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
    val reviewedCandidateIds: Set<String> = emptySet(),
    val approvedActionsConfirmed: Boolean = false,
    val error: ConversationError? = null,
) {
    init {
        require(id.isNotBlank()) { "Conversation id cannot be blank" }
        require(sourceLanguage.isNotBlank()) { "Source language cannot be blank" }
        require(targetLanguage.isNotBlank()) { "Target language cannot be blank" }
        require(sourceLanguage != targetLanguage) { "Source and target languages must differ" }
        require(startedAt == null || startedAt >= 0L) { "Conversation start timestamp cannot be negative" }
        require(endedAt == null || endedAt >= 0L) { "Conversation end timestamp cannot be negative" }
        require(endedAt == null || startedAt != null) { "Conversation cannot end before it starts" }
        require(endedAt == null || endedAt >= requireNotNull(startedAt)) {
            "Conversation cannot end before it starts"
        }
        require((status == ConversationStatus.ERROR) == (error != null)) {
            "Conversation error details must be present only in the error state"
        }
        val timelineStatus = error?.retryStatus ?: status
        when (timelineStatus) {
            ConversationStatus.READY -> require(startedAt == null && endedAt == null) {
                "A ready conversation cannot have capture timestamps"
            }
            ConversationStatus.LISTENING,
            ConversationStatus.PAUSED,
            -> require(startedAt != null && endedAt == null) {
                "An active conversation requires only a start timestamp"
            }
            ConversationStatus.PROCESSING,
            ConversationStatus.REVIEW,
            -> require(startedAt != null && endedAt != null) {
                "A stopped conversation requires start and end timestamps"
            }
            ConversationStatus.ERROR -> Unit // ConversationError rejects ERROR as a retry state.
            ConversationStatus.CLOSED -> Unit
        }
        require(status != ConversationStatus.REVIEW || review != null) {
            "A conversation in review requires review content"
        }
        require(review == null || status == ConversationStatus.REVIEW || status == ConversationStatus.CLOSED) {
            "Review content is valid only in review or after review is closed"
        }
        require(!approvedActionsConfirmed || status == ConversationStatus.REVIEW) {
            "Approved actions can only be confirmed during review"
        }
        require(utterances.map { it.id }.distinct().size == utterances.size) {
            "Utterance ids must be unique"
        }
        require(utterances.map { it.sequence } == utterances.indices.toList()) {
            "Utterance sequence must be contiguous"
        }
        require(utterances.isEmpty() || startedAt != null) {
            "Captured utterances require a conversation start timestamp"
        }
        require(startedAt == null || utterances.all { it.startedAt >= startedAt }) {
            "Utterances cannot begin before the conversation starts"
        }
        require(endedAt == null || utterances.all { it.endedAt <= endedAt }) {
            "Utterances cannot end after the conversation stops"
        }
        if (review == null) {
            require(utterances.all { it.finalTranslation == null }) {
                "Final translations require completed review content"
            }
        } else {
            require(utterances.all { it.finalTranslation != null }) {
                "Every reviewed utterance requires a final translation"
            }
        }
        val reviewCandidateIds = review?.actionCandidates?.mapTo(mutableSetOf()) { it.id }.orEmpty()
        require(reviewCandidateIds.size == review?.actionCandidates.orEmpty().size) {
            "Review action candidate ids must be unique"
        }
        require(reviewedCandidateIds.all(reviewCandidateIds::contains)) {
            "Reviewed candidate ids must belong to this conversation review"
        }
        val decidedCandidateIds = review?.actionCandidates.orEmpty()
            .filter { it.status != CandidateStatus.SUGGESTED }
            .mapTo(mutableSetOf()) { it.id }
        require(reviewedCandidateIds == decidedCandidateIds) {
            "Reviewed candidate tracking must match explicit candidate decisions"
        }
        if (approvedActionsConfirmed) {
            val candidates = requireNotNull(review).actionCandidates
            require(candidates.any { it.status == CandidateStatus.ACCEPTED }) {
                "Final confirmation requires at least one accepted action"
            }
            require(candidates.all { it.status != CandidateStatus.SUGGESTED }) {
                "Every action candidate must be accepted or dismissed before final confirmation"
            }
        }
    }

    val isMicrophoneAllowed: Boolean
        get() = status == ConversationStatus.LISTENING

    fun start(now: Long): ConversationSession {
        require(status == ConversationStatus.READY) { "Only a ready conversation can start" }
        require(now >= 0L) { "Conversation start timestamp cannot be negative" }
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
        require(utterance.startedAt >= requireNotNull(startedAt)) {
            "Utterance cannot begin before the conversation starts"
        }
        return copy(utterances = utterances + utterance, draftTranscript = "")
    }

    fun stop(now: Long): ConversationSession {
        require(status == ConversationStatus.LISTENING || status == ConversationStatus.PAUSED) {
            "Only an active conversation can stop"
        }
        require(now >= requireNotNull(startedAt)) { "Conversation cannot end before it starts" }
        require(utterances.all { it.endedAt <= now }) {
            "Conversation cannot stop before a captured utterance ends"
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
        require(correctedIds.toSet() == utteranceIds) {
            "Post-processing requires one corrected translation for every utterance"
        }
        val candidateIds = result.review.actionCandidates.map { it.id }
        require(candidateIds.distinct().size == candidateIds.size) {
            "Action candidate ids must be unique"
        }
        require(result.review.actionCandidates.all { candidate ->
            candidate.status == CandidateStatus.SUGGESTED && candidate.target == null
        }) { "Post-processing action candidates must await explicit user review" }
        require(result.review.actionCandidates.all { candidate ->
            candidate.evidenceUtteranceIds.isNotEmpty() &&
                candidate.evidenceUtteranceIds.all(utteranceIds::contains)
        }) { "Action evidence must be non-empty and reference this conversation" }
        val corrections = result.correctedTranslations.associate { it.utteranceId to it.text }
        val correctedUtterances = utterances.map { utterance ->
            utterance.copy(
                finalTranslation = requireNotNull(corrections[utterance.id]),
                finalTranslationProvenance = FinalTranslationProvenance.FULL_CONTEXT,
            )
        }
        return copy(
            status = ConversationStatus.REVIEW,
            utterances = correctedUtterances,
            review = result.review,
            reviewedCandidateIds = emptySet(),
            approvedActionsConfirmed = false,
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
        require(decision != CandidateStatus.DISMISSED || target == null) {
            "Dismissing an action cannot retain a publication target"
        }
        val currentReview = requireNotNull(review)
        val selectedCandidate = currentReview.actionCandidates.find { it.id == candidateId }
        require(selectedCandidate != null) { "Unknown action candidate" }
        require(
            decision != CandidateStatus.ACCEPTED ||
                target != CandidateTarget.CALENDAR ||
                selectedCandidate.dueAt != null,
        ) { "Calendar actions require a due date and time before acceptance" }
        val updated = currentReview.actionCandidates.map { candidate ->
            if (candidate.id == candidateId) candidate.copy(status = decision, target = target) else candidate
        }
        return copy(
            review = currentReview.copy(actionCandidates = updated),
            reviewedCandidateIds = reviewedCandidateIds + candidateId,
            approvedActionsConfirmed = false,
        )
    }

    fun resetActionReview(candidateId: String): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Actions can only be reset during review" }
        val currentReview = requireNotNull(review)
        require(currentReview.actionCandidates.any { it.id == candidateId }) { "Unknown action candidate" }
        val updated = currentReview.actionCandidates.map { candidate ->
            if (candidate.id == candidateId) {
                candidate.copy(status = CandidateStatus.SUGGESTED, target = null)
            } else {
                candidate
            }
        }
        return copy(
            review = currentReview.copy(actionCandidates = updated),
            reviewedCandidateIds = reviewedCandidateIds - candidateId,
            approvedActionsConfirmed = false,
        )
    }

    fun editFinalTranslation(utteranceId: String, text: String): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Translations can only be edited during review" }
        require(text.isNotBlank()) { "Final translation cannot be blank" }
        require(utterances.any { it.id == utteranceId }) { "Unknown utterance" }
        return copy(
            utterances = utterances.map { utterance ->
                if (utterance.id == utteranceId) {
                    utterance.copy(
                        finalTranslation = text,
                        finalTranslationProvenance = FinalTranslationProvenance.USER_EDITED,
                        userEdited = true,
                    )
                } else {
                    utterance
                }
            },
            approvedActionsConfirmed = false,
        )
    }

    fun editSummary(index: Int, text: String): ConversationSession = editReviewLine(
        index = index,
        text = text,
        lineName = "summary",
        select = ConversationReview::summary,
        update = { currentReview, lines -> currentReview.copy(summary = lines) },
    )

    fun editDecision(index: Int, text: String): ConversationSession = editReviewLine(
        index = index,
        text = text,
        lineName = "decision",
        select = ConversationReview::decisions,
        update = { currentReview, lines -> currentReview.copy(decisions = lines) },
    )

    fun editActionCandidateText(candidateId: String, text: String): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Actions can only be edited during review" }
        require(text.isNotBlank()) { "Action candidate text cannot be blank" }
        val currentReview = requireNotNull(review)
        require(currentReview.actionCandidates.any { it.id == candidateId }) { "Unknown action candidate" }
        return copy(
            review = currentReview.copy(
                actionCandidates = currentReview.actionCandidates.map { candidate ->
                    if (candidate.id == candidateId) candidate.copy(text = text) else candidate
                },
            ),
            approvedActionsConfirmed = false,
        )
    }

    fun confirmApprovedActions(): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Actions can only be confirmed during review" }
        val candidates = requireNotNull(review).actionCandidates
        require(candidates.any { it.status == CandidateStatus.ACCEPTED }) {
            "Final confirmation requires at least one accepted action"
        }
        require(candidates.all { it.status != CandidateStatus.SUGGESTED }) {
            "Every action candidate must be accepted or dismissed before final confirmation"
        }
        val candidateIds = candidates.mapTo(mutableSetOf()) { it.id }
        require(reviewedCandidateIds == candidateIds) {
            "Every action candidate requires an explicit user decision before confirmation"
        }
        val acceptedIds = candidates
            .filter { it.status == CandidateStatus.ACCEPTED }
            .mapTo(mutableSetOf()) { it.id }
        require(reviewedCandidateIds.containsAll(acceptedIds)) {
            "Accepted actions require explicit user review before confirmation"
        }
        return copy(approvedActionsConfirmed = true)
    }

    fun approvedExports(): List<ApprovedActionExport> {
        if (status != ConversationStatus.REVIEW || !approvedActionsConfirmed) return emptyList()
        return requireNotNull(review).actionCandidates
            .filter { it.status == CandidateStatus.ACCEPTED }
            .filter { it.id in reviewedCandidateIds }
            .map { candidate ->
                ApprovedActionExport(
                    candidateId = candidate.id,
                    text = candidate.text,
                    target = requireNotNull(candidate.target),
                    assignee = candidate.assignee,
                    dueAt = candidate.dueAt,
                    evidenceUtteranceIds = candidate.evidenceUtteranceIds,
                )
            }
    }

    fun fail(
        message: String,
        severity: ConversationErrorSeverity,
    ): ConversationSession {
        require(
            status == ConversationStatus.READY ||
                status == ConversationStatus.LISTENING ||
                status == ConversationStatus.PAUSED ||
                status == ConversationStatus.PROCESSING,
        ) { "Only an active conversation can fail" }
        return copy(
            status = ConversationStatus.ERROR,
            draftTranscript = "",
            error = ConversationError(message, severity, retryStatus = status),
            approvedActionsConfirmed = false,
        )
    }

    fun retryAfterError(): ConversationSession {
        require(status == ConversationStatus.ERROR) { "Conversation is not in an error state" }
        val currentError = requireNotNull(error)
        require(currentError.severity == ConversationErrorSeverity.RECOVERABLE) {
            "Fatal conversation errors cannot be retried"
        }
        return copy(status = currentError.retryStatus, error = null)
    }

    fun renameParticipant(label: String): ConversationSession =
        copy(participant = participant.copy(label = label))

    fun linkContact(lookupKey: String?): ConversationSession =
        copy(participant = participant.copy(contactLookupKey = lookupKey))

    fun close(): ConversationSession {
        require(status == ConversationStatus.REVIEW || status == ConversationStatus.ERROR) {
            "Only a reviewed or failed conversation can close"
        }
        return copy(
            status = ConversationStatus.CLOSED,
            approvedActionsConfirmed = false,
            error = null,
        )
    }

    private fun editReviewLine(
        index: Int,
        text: String,
        lineName: String,
        select: (ConversationReview) -> List<String>,
        update: (ConversationReview, List<String>) -> ConversationReview,
    ): ConversationSession {
        require(status == ConversationStatus.REVIEW) { "Review content can only be edited during review" }
        require(text.isNotBlank()) { "Review $lineName cannot be blank" }
        val currentReview = requireNotNull(review)
        val lines = select(currentReview)
        require(index in lines.indices) { "Unknown $lineName index" }
        return copy(
            review = update(currentReview, lines.toMutableList().also { it[index] = text }),
            approvedActionsConfirmed = false,
        )
    }
}
