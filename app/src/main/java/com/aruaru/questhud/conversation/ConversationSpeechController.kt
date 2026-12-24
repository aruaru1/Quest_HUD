package com.aruaru.questhud.conversation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The concrete capture phase, kept separate from [ConversationStatus]. A session intentionally remains in
 * [ConversationStatus.LISTENING] between bounded utterances even though the microphone is no longer active.
 */
enum class ConversationCapturePhase {
    OFF,
    STARTING,
    LISTENING,
    SPEAKING,
    PROCESSING_UTTERANCE,
    BETWEEN_UTTERANCES,
    PAUSED,
    FINISHING_SEGMENT,
    COMPLETE,
    ERROR,
    CLOSED,
}

/** UI-facing name retained for the live Conversation surface. */
typealias ConversationSpeechPhase = ConversationCapturePhase

data class ConversationSpeechState(
    val session: ConversationSession,
    val phase: ConversationCapturePhase,
    val capability: RecognitionCapability,
    val selectedSpeaker: Speaker? = null,
) {
    /** True only while the recognizer may still be consuming microphone input. */
    val microphoneActive: Boolean
        get() = phase == ConversationCapturePhase.STARTING ||
            phase == ConversationCapturePhase.LISTENING ||
            phase == ConversationCapturePhase.SPEAKING

    /** Source review cannot take more; the user finishes here and reviews what was captured. */
    val utteranceLimitReached: Boolean
        get() = session.utterances.size >= ConversationSession.MAX_UTTERANCES
}

/**
 * Owns one live Japanese-to-Korean Conversation session and drives one bounded recognition segment at a time.
 *
 * Recognition does not restart itself. An ordinary final/no-speech result, recoverable retry, or explicit
 * resume returns to [ConversationCapturePhase.BETWEEN_UTTERANCES] and requires another user action. A terminal
 * result received after [finish] instead completes capture.
 */
class ConversationSpeechController(
    private val recognizer: SpeechRecognizerPort,
    sessionId: String = "live-conversation-${System.currentTimeMillis()}",
    participantLabel: String = Participant.DEFAULT_PARTICIPANT_LABEL,
    private val clock: () -> Long = System::currentTimeMillis,
) : AutoCloseable {
    private val lock = Any()
    private val recognitionCapability = runCatching(recognizer::capability).getOrElse {
        RecognitionCapability(
            available = false,
            processingLocation = ProcessingLocation.ON_DEVICE,
            disclosure = CAPABILITY_UNKNOWN_MESSAGE,
        )
    }
    private val mutableCaptureState = MutableStateFlow(
        ConversationSpeechState(
            session = ConversationSession(
                id = sessionId,
                participant = Participant(label = participantLabel),
                sourceLanguage = SOURCE_LANGUAGE,
                targetLanguage = TARGET_LANGUAGE,
                processingLocation = recognitionCapability.processingLocation,
            ),
            phase = ConversationCapturePhase.OFF,
            capability = recognitionCapability,
        ),
    )

    private var segmentGeneration = 0L
    private var segmentOpen = false
    private var closed = false

    val captureState: StateFlow<ConversationSpeechState> = mutableCaptureState.asStateFlow()

    val session: ConversationSession
        get() = mutableCaptureState.value.session

    val phase: ConversationCapturePhase
        get() = mutableCaptureState.value.phase

    /** Starts both the Conversation session and its first bounded utterance. */
    fun begin(speaker: Speaker): Boolean = beginSegment(speaker = speaker, firstSegment = true)

    /** Starts another bounded utterance after the previous segment has reached a terminal event. */
    fun beginNextUtterance(speaker: Speaker): Boolean =
        beginSegment(speaker = speaker, firstSegment = false)

    /** Immediately discards the active segment and never resumes recognition automatically. */
    fun pause(): Boolean {
        val shouldCancel = synchronized(lock) {
            if (closed) return false
            val current = mutableCaptureState.value
            if (current.session.status != ConversationStatus.LISTENING) return false

            val hadOpenSegment = segmentOpen
            invalidateSegmentLocked()
            mutableCaptureState.value = current.copy(
                session = current.session.pause(),
                phase = ConversationCapturePhase.PAUSED,
            )
            hadOpenSegment
        }
        if (shouldCancel) runCatching(recognizer::cancel)
        return true
    }

    /** Returns to an idle boundary. The user must explicitly start the next utterance. */
    fun resume(): Boolean = synchronized(lock) {
        if (closed) return false
        val current = mutableCaptureState.value
        if (current.phase != ConversationCapturePhase.PAUSED ||
            current.session.status != ConversationStatus.PAUSED
        ) {
            return false
        }
        mutableCaptureState.value = current.copy(
            session = current.session.resume(),
            phase = ConversationCapturePhase.BETWEEN_UTTERANCES,
        )
        true
    }

    /**
     * Finishes capture. An open segment is allowed to deliver its Final or NoSpeech terminal event first;
     * an idle or paused session advances to processing immediately, including when it contains no utterances.
     */
    fun finish(): Boolean {
        var generationToFinish: Long? = null
        var shouldRequestPlatformFinish = false
        val completedImmediately = synchronized(lock) {
            if (closed) return false
            val current = mutableCaptureState.value
            when (current.phase) {
                ConversationCapturePhase.STARTING,
                ConversationCapturePhase.LISTENING,
                ConversationCapturePhase.SPEAKING,
                -> {
                    if (!segmentOpen) return false
                    generationToFinish = segmentGeneration
                    shouldRequestPlatformFinish = true
                    mutableCaptureState.value = current.copy(
                        phase = ConversationCapturePhase.FINISHING_SEGMENT,
                    )
                    false
                }

                ConversationCapturePhase.PROCESSING_UTTERANCE -> {
                    if (!segmentOpen) return false
                    generationToFinish = segmentGeneration
                    mutableCaptureState.value = current.copy(
                        phase = ConversationCapturePhase.FINISHING_SEGMENT,
                    )
                    false
                }

                ConversationCapturePhase.FINISHING_SEGMENT -> return true
                ConversationCapturePhase.BETWEEN_UTTERANCES,
                ConversationCapturePhase.PAUSED,
                -> {
                    invalidateSegmentLocked()
                    mutableCaptureState.value = current.copy(
                        session = current.session.stop(completionTime(current.session)),
                        phase = ConversationCapturePhase.COMPLETE,
                    )
                    true
                }

                else -> return false
            }
        }

        val generation = generationToFinish ?: return completedImmediately
        if (shouldRequestPlatformFinish) {
            runCatching(recognizer::finishCurrentSegment).onFailure { throwable ->
                handlePortFailure(generation, throwable)
            }
        }
        return true
    }

    /**
     * Timeout hook for the owner of the UI timer. It force-cancels a segment only after [finish] has requested
     * graceful completion, then advances the captured session without inventing a final utterance.
     */
    fun forceFinishAfterTimeout(): Boolean {
        val shouldCancel = synchronized(lock) {
            if (closed || mutableCaptureState.value.phase != ConversationCapturePhase.FINISHING_SEGMENT) {
                return false
            }
            val current = mutableCaptureState.value
            invalidateSegmentLocked()
            val clearedSession = current.session.updateDraft("")
            mutableCaptureState.value = current.copy(
                session = clearedSession.stop(completionTime(clearedSession)),
                phase = ConversationCapturePhase.COMPLETE,
            )
            true
        }
        if (shouldCancel) runCatching(recognizer::cancel)
        return true
    }

    /** Clears a recoverable error to the idle boundary without opening the microphone. */
    fun retry(): Boolean = synchronized(lock) {
        if (closed) return false
        val current = mutableCaptureState.value
        val error = current.session.error ?: return false
        if (current.phase != ConversationCapturePhase.ERROR ||
            error.severity != ConversationErrorSeverity.RECOVERABLE
        ) {
            return false
        }
        val retried = current.session.retryAfterError()
        mutableCaptureState.value = current.copy(
            session = retried,
            phase = if (retried.status == ConversationStatus.LISTENING) {
                ConversationCapturePhase.BETWEEN_UTTERANCES
            } else {
                ConversationCapturePhase.OFF
            },
        )
        true
    }

    /** Lifecycle boundary: active input is cancelled and remains paused until an explicit user resume. */
    fun stopForHost(): Boolean = pause()

    override fun close() {
        val closeRecognizer = synchronized(lock) {
            if (closed) return
            closed = true
            val current = mutableCaptureState.value
            invalidateSegmentLocked()
            val safeSession = if (current.session.status == ConversationStatus.LISTENING) {
                current.session.pause()
            } else {
                current.session
            }
            mutableCaptureState.value = current.copy(
                session = safeSession,
                phase = ConversationCapturePhase.CLOSED,
                selectedSpeaker = null,
            )
            true
        }
        if (closeRecognizer) runCatching(recognizer::close)
    }

    private fun beginSegment(speaker: Speaker, firstSegment: Boolean): Boolean {
        val generation = synchronized(lock) {
            if (closed) return false
            val current = mutableCaptureState.value
            val validBoundary = if (firstSegment) {
                current.phase == ConversationCapturePhase.OFF &&
                    current.session.status == ConversationStatus.READY
            } else {
                current.phase == ConversationCapturePhase.BETWEEN_UTTERANCES &&
                    current.session.status == ConversationStatus.LISTENING
            }
            if (!validBoundary || segmentOpen || current.utteranceLimitReached) return false

            if (!recognitionCapability.available) {
                mutableCaptureState.value = current.copy(
                    session = current.session.fail(
                        message = recognitionCapability.disclosure.ifBlank {
                            RECOGNITION_UNSUPPORTED_MESSAGE
                        },
                        severity = ConversationErrorSeverity.FATAL,
                    ),
                    phase = ConversationCapturePhase.ERROR,
                    selectedSpeaker = speaker,
                )
                return false
            }

            val startedSession = if (firstSegment) current.session.start(nonNegativeNow()) else current.session
            segmentOpen = true
            segmentGeneration += 1L
            mutableCaptureState.value = current.copy(
                session = startedSession,
                phase = ConversationCapturePhase.STARTING,
                selectedSpeaker = speaker,
            )
            segmentGeneration
        }

        runCatching {
            recognizer.start(SpeechRecognitionRequest(RECOGNITION_LANGUAGE_TAG)) { event ->
                handleTranscriptEvent(generation, event)
            }
        }.onFailure { throwable ->
            handlePortFailure(generation, throwable)
        }
        return true
    }

    private fun handleTranscriptEvent(generation: Long, event: TranscriptEvent) {
        synchronized(lock) {
            if (closed || !segmentOpen || generation != segmentGeneration) return
            val current = mutableCaptureState.value
            when (event) {
                TranscriptEvent.Ready -> if (current.phase == ConversationCapturePhase.STARTING) {
                    mutableCaptureState.value = current.copy(phase = ConversationCapturePhase.LISTENING)
                }

                TranscriptEvent.SpeechStarted ->
                    if (current.phase == ConversationCapturePhase.STARTING ||
                        current.phase == ConversationCapturePhase.LISTENING
                    ) {
                        mutableCaptureState.value = current.copy(phase = ConversationCapturePhase.SPEAKING)
                    }

                TranscriptEvent.SpeechEnded ->
                    if (current.phase == ConversationCapturePhase.STARTING ||
                        current.phase == ConversationCapturePhase.LISTENING ||
                        current.phase == ConversationCapturePhase.SPEAKING
                    ) {
                        mutableCaptureState.value = current.copy(
                            phase = ConversationCapturePhase.PROCESSING_UTTERANCE,
                        )
                    }

                is TranscriptEvent.Draft -> {
                    val updated = current.session.updateDraft(event.text)
                    mutableCaptureState.value = current.copy(
                        session = updated,
                        phase = when (current.phase) {
                            ConversationCapturePhase.STARTING,
                            ConversationCapturePhase.LISTENING,
                            ConversationCapturePhase.SPEAKING,
                            -> ConversationCapturePhase.SPEAKING

                            else -> current.phase
                        },
                    )
                }

                is TranscriptEvent.Final -> completeFinalLocked(current, event)
                TranscriptEvent.NoSpeech -> completeNoSpeechLocked(current)
                is TranscriptEvent.RecoverableError -> failLocked(
                    current = current,
                    message = event.message,
                    severity = ConversationErrorSeverity.RECOVERABLE,
                )

                is TranscriptEvent.FatalError -> failLocked(
                    current = current,
                    message = event.message,
                    severity = ConversationErrorSeverity.FATAL,
                )
            }
        }
    }

    private fun completeFinalLocked(
        current: ConversationSpeechState,
        event: TranscriptEvent.Final,
    ) {
        val text = event.text.trim()
        if (text.isEmpty()) {
            completeNoSpeechLocked(current)
            return
        }
        // The device clock can move backwards during a segment. The words matter more than the times.
        val startedAt = maxOf(event.startedAt, requireNotNull(current.session.startedAt))
        val endedAt = maxOf(event.endedAt, startedAt)

        val utterance = Utterance(
            id = "${current.session.id}-utterance-${current.session.utterances.size + 1}",
            sequence = current.session.utterances.size,
            startedAt = startedAt,
            endedAt = endedAt,
            speaker = requireNotNull(current.selectedSpeaker),
            transcript = text,
        )
        val appended = current.session.appendUtterance(utterance)
        completeTerminalLocked(current.copy(session = appended), endedAt)
    }

    private fun completeNoSpeechLocked(current: ConversationSpeechState) {
        completeTerminalLocked(current.copy(session = current.session.updateDraft("")))
    }

    private fun completeTerminalLocked(current: ConversationSpeechState, terminalAt: Long? = null) {
        val finishing = current.phase == ConversationCapturePhase.FINISHING_SEGMENT
        segmentOpen = false
        mutableCaptureState.value = if (finishing) {
            current.copy(
                session = current.session.stop(completionTime(current.session, terminalAt)),
                phase = ConversationCapturePhase.COMPLETE,
            )
        } else {
            current.copy(phase = ConversationCapturePhase.BETWEEN_UTTERANCES)
        }
    }

    private fun handlePortFailure(generation: Long, throwable: Throwable) {
        synchronized(lock) {
            if (closed || !segmentOpen || generation != segmentGeneration) return
            failLocked(
                current = mutableCaptureState.value,
                message = throwable.message.orEmpty(),
                severity = ConversationErrorSeverity.RECOVERABLE,
            )
        }
    }

    private fun failLocked(
        current: ConversationSpeechState,
        message: String,
        severity: ConversationErrorSeverity,
    ) {
        segmentOpen = false
        mutableCaptureState.value = current.copy(
            session = current.session.fail(
                message = message.ifBlank { RECOGNITION_FAILED_MESSAGE },
                severity = severity,
            ),
            phase = ConversationCapturePhase.ERROR,
        )
    }

    private fun invalidateSegmentLocked() {
        segmentOpen = false
        segmentGeneration += 1L
    }

    private fun completionTime(session: ConversationSession, terminalAt: Long? = null): Long = maxOf(
        maxOf(nonNegativeNow(), requireNotNull(session.startedAt)),
        maxOf(
            terminalAt ?: 0L,
            session.utterances.maxOfOrNull(Utterance::endedAt) ?: 0L,
        ),
    )

    private fun nonNegativeNow(): Long = clock().coerceAtLeast(0L)

    companion object {
        const val SOURCE_LANGUAGE = "ja"
        const val TARGET_LANGUAGE = "ko"
        const val RECOGNITION_LANGUAGE_TAG = "ja-JP"

        // Stable message identifiers; the Conversation UI maps them to localized string resources.
        internal const val CAPABILITY_UNKNOWN_MESSAGE = "음성 인식 기능을 확인할 수 없습니다."
        internal const val RECOGNITION_UNSUPPORTED_MESSAGE = "이 기기에서는 음성 인식을 사용할 수 없습니다."
        internal const val RECOGNITION_FAILED_MESSAGE = "음성 인식 중 오류가 발생했습니다."
    }
}
