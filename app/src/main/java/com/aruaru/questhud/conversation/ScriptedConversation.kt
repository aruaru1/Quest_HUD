package com.aruaru.questhud.conversation

private data class ScriptedLine(
    val speaker: Speaker,
    val transcript: String,
    val liveTranslation: String,
    val finalTranslation: String,
)

private val scriptedLines = listOf(
    ScriptedLine(
        speaker = Speaker.PARTICIPANT,
        transcript = "明日の午後、企画書を確認できますか？",
        liveTranslation = "내일 오후에 기획서를 확인할 수 있나요?",
        finalTranslation = "내일 오후에 기획서를 검토해 주실 수 있나요?",
    ),
    ScriptedLine(
        speaker = Speaker.SELF,
        transcript = "はい、三時までにコメントを送ります。",
        liveTranslation = "네, 3시까지 코멘트를 보냅니다.",
        finalTranslation = "네, 오후 3시까지 검토 의견을 보내겠습니다.",
    ),
    ScriptedLine(
        speaker = Speaker.PARTICIPANT,
        transcript = "では、金曜日に最終版を共有しましょう。",
        liveTranslation = "그러면 금요일에 최종판을 공유합시다.",
        finalTranslation = "그럼 금요일에 최종본을 공유하기로 하죠.",
    ),
)

fun newScriptedConversation(id: String = "scripted-conversation"): ConversationSession =
    ConversationSession(
        id = id,
        sourceLanguage = "ja",
        targetLanguage = "ko",
        processingLocation = ProcessingLocation.ON_DEVICE,
    )

fun ConversationSession.appendNextScriptedUtterance(now: Long): ConversationSession {
    require(status == ConversationStatus.LISTENING) { "Scripted input requires listening" }
    val line = scriptedLines.getOrNull(utterances.size) ?: return this
    return appendUtterance(
        Utterance(
            id = "script-${utterances.size + 1}",
            sequence = utterances.size,
            startedAt = now,
            endedAt = now + 1_200L,
            speaker = line.speaker,
            transcript = line.transcript,
            liveTranslation = line.liveTranslation,
        ),
    )
}

fun ConversationSession.hasMoreScriptedUtterances(): Boolean = utterances.size < scriptedLines.size

fun scriptedPostProcessing(session: ConversationSession): ConversationPostProcessingResult {
    require(session.status == ConversationStatus.PROCESSING) { "Conversation must be processing" }
    val correctedTranslations = session.utterances.mapNotNull { utterance ->
        scriptedLines.getOrNull(utterance.sequence)?.let { line ->
            CorrectedTranslation(utterance.id, line.finalTranslation)
        }
    }
    val evidence = session.utterances.map { it.id }
    return ConversationPostProcessingResult(
        correctedTranslations = correctedTranslations,
        review = ConversationReview(
            summary = listOf(
                "내일 오후에 기획서를 검토하고 의견을 전달하기로 했습니다.",
                "금요일에 최종본을 공유하기로 합의했습니다.",
            ),
            decisions = listOf("최종 기획서는 금요일에 공유합니다."),
            actionCandidates = listOf(
                ActionCandidate(
                    id = "action-review-proposal",
                    text = "내일 오후 3시까지 기획서 검토 의견 보내기",
                    assignee = Speaker.SELF,
                    evidenceUtteranceIds = evidence.take(2),
                ),
                ActionCandidate(
                    id = "action-share-final",
                    text = "금요일에 최종 기획서 공유하기",
                    assignee = Speaker.SELF,
                    evidenceUtteranceIds = evidence,
                ),
            ),
        ),
    )
}
