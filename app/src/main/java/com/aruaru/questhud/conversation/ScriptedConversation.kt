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

private const val NO_UTTERANCES_SUMMARY =
    "인식된 발화가 없어 요약이나 액션을 생성하지 않았습니다."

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
    val capturedAt = captureTime(now)
    val captureStartedAt = maxOf(requireNotNull(startedAt), capturedAt - 1_200L)
    return appendUtterance(
        Utterance(
            id = "script-${utterances.size + 1}",
            sequence = utterances.size,
            startedAt = captureStartedAt,
            endedAt = capturedAt,
            speaker = line.speaker,
            transcript = line.transcript,
            liveTranslation = line.liveTranslation,
        ),
    )
}

fun ConversationSession.hasMoreScriptedUtterances(): Boolean = utterances.size < scriptedLines.size

fun scriptedPostProcessing(session: ConversationSession): ConversationPostProcessingResult {
    require(session.status == ConversationStatus.PROCESSING) { "Conversation must be processing" }

    val supportedUtterances = session.utterances.withIndex()
        .takeWhile { (index, utterance) ->
            val line = scriptedLines.getOrNull(index)
            line != null &&
                utterance.sequence == index &&
                utterance.speaker == line.speaker &&
                utterance.transcript == line.transcript
        }
        .map { (index, utterance) -> utterance to scriptedLines[index] }
    require(supportedUtterances.size == session.utterances.size) {
        "Scripted post-processing only supports the bundled scripted utterances"
    }
    val correctedTranslations = supportedUtterances.map { (utterance, line) ->
        CorrectedTranslation(utterance.id, line.finalTranslation)
    }
    val review = when (supportedUtterances.size) {
        0 -> ConversationReview(
            summary = listOf(NO_UTTERANCES_SUMMARY),
            decisions = emptyList(),
            actionCandidates = emptyList(),
        )

        1 -> ConversationReview(
            summary = listOf("내일 오후 기획서 검토 가능 여부를 묻는 요청이 있었습니다."),
            decisions = emptyList(),
            actionCandidates = emptyList(),
        )

        2 -> {
            val evidence = supportedUtterances.map { (utterance, _) -> utterance.id }
            ConversationReview(
                summary = listOf(
                    "기획서 검토 요청에 답해 내일 오후 3시까지 의견을 보내겠다고 했습니다.",
                ),
                decisions = listOf("내일 오후 3시까지 기획서 검토 의견을 보냅니다."),
                actionCandidates = listOf(
                    ActionCandidate(
                        id = "action-review-proposal",
                        text = "내일 오후 3시까지 기획서 검토 의견 보내기",
                        assignee = Speaker.SELF,
                        evidenceUtteranceIds = evidence,
                    ),
                ),
            )
        }

        else -> {
            val evidence = supportedUtterances.map { (utterance, _) -> utterance.id }
            ConversationReview(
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
                        evidenceUtteranceIds = listOf(evidence.last()),
                    ),
                ),
            )
        }
    }
    return ConversationPostProcessingResult(
        correctedTranslations = correctedTranslations,
        review = review,
    )
}
