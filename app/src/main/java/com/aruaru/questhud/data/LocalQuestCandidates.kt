package com.aruaru.questhud.data

import com.aruaru.questhud.conversation.ApprovedActionExport
import com.aruaru.questhud.conversation.CandidateTarget
import com.aruaru.questhud.conversation.ConversationSession.Companion.MAX_ACTION_TEXT_LENGTH
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import java.security.MessageDigest
import java.time.LocalDate

internal fun localQuestCandidates(sessionId: String, actions: List<ApprovedActionExport>): List<Quest> {
    require(sessionId.isNotBlank()) { "A local quest requires a session id" }
    require(actions.map { it.candidateId }.distinct().size == actions.size) {
        "Local quest candidate ids must be unique within a batch"
    }
    // Validate and construct the entire batch before changing either collection.
    val today = LocalDate.now().toEpochDay()
    return actions.map { action ->
        require(action.candidateId.isNotBlank()) { "A local quest requires a candidate id" }
        require(action.target == CandidateTarget.QUEST) { "Only Quest exports can become local quests" }
        require(action.text.isNotBlank() && action.text.length <= MAX_ACTION_TEXT_LENGTH) {
            "Local quest text must contain between 1 and $MAX_ACTION_TEXT_LENGTH characters"
        }
        require(action.evidenceUtteranceIds.isNotEmpty() &&
            action.evidenceUtteranceIds.all(String::isNotBlank) &&
            action.evidenceUtteranceIds.distinct().size == action.evidenceUtteranceIds.size) {
            "Local quests require nonblank, unique evidence ids"
        }
        val key = "${sessionId.length}:$sessionId${action.candidateId.length}:${action.candidateId}"
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        Quest(
            id = "conversation-local-" + digest.joinToString("") { "%02x".format(it) },
            title = action.text,
            timeLabel = LOCAL_QUEST_LABEL,
            source = QuestSource.LOCAL,
            scheduledEpochDay = today,
            userCreated = true,
        )
    }
}
