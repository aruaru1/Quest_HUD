package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationSpeechControllerTest {
    private val clock = MutableClock(1_000L)

    @Test
    fun `begin starts Japanese segment and exposes actual microphone state separately`() {
        val recognizer = FakeRecognizer(processingLocation = ProcessingLocation.CLOUD_OPT_IN)
        val controller = controller(recognizer, participantLabel = "사토")

        assertEquals(ConversationCapturePhase.OFF, controller.phase)
        assertFalse(controller.captureState.value.microphoneActive)
        assertEquals("ja", controller.session.sourceLanguage)
        assertEquals("ko", controller.session.targetLanguage)
        assertEquals(ProcessingLocation.CLOUD_OPT_IN, controller.session.processingLocation)
        assertEquals("사토", controller.session.participant.label)

        assertTrue(controller.begin(Speaker.PARTICIPANT))
        assertEquals(listOf("ja-JP"), recognizer.languageTags)
        assertEquals(ConversationStatus.LISTENING, controller.session.status)
        assertEquals(ConversationCapturePhase.STARTING, controller.phase)
        assertTrue(controller.captureState.value.microphoneActive)

        recognizer.emit(TranscriptEvent.Ready)
        assertEquals(ConversationCapturePhase.LISTENING, controller.phase)
        assertTrue(controller.captureState.value.microphoneActive)
    }

    @Test
    fun `partial draft and final result append the user-selected speaker once`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.SELF)

        recognizer.emit(TranscriptEvent.SpeechStarted)
        recognizer.emit(TranscriptEvent.Draft("途中の文"))
        assertEquals(ConversationCapturePhase.SPEAKING, controller.phase)
        assertEquals("途中の文", controller.session.draftTranscript)
        assertTrue(controller.captureState.value.microphoneActive)

        recognizer.emit(TranscriptEvent.SpeechEnded)
        assertEquals(ConversationCapturePhase.PROCESSING_UTTERANCE, controller.phase)
        assertFalse(controller.captureState.value.microphoneActive)
        recognizer.emit(TranscriptEvent.Final("確定した文", 1_010L, 1_100L))

        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        assertEquals(ConversationStatus.LISTENING, controller.session.status)
        assertFalse(controller.captureState.value.microphoneActive)
        val utterance = controller.session.utterances.single()
        assertEquals(Speaker.SELF, utterance.speaker)
        assertEquals("確定した文", utterance.transcript)
        assertEquals("live-test-utterance-1", utterance.id)
        assertEquals("", controller.session.draftTranscript)

        recognizer.emit(TranscriptEvent.Final("duplicate", 1_110L, 1_120L))
        assertEquals(1, controller.session.utterances.size)
    }

    @Test
    fun `only one bounded utterance can be active and the next requires explicit start`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)

        assertTrue(controller.begin(Speaker.PARTICIPANT))
        assertFalse(controller.begin(Speaker.SELF))
        assertFalse(controller.beginNextUtterance(Speaker.SELF))
        assertEquals(1, recognizer.startCount)

        recognizer.emit(TranscriptEvent.NoSpeech)
        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        assertEquals(1, recognizer.startCount)
        assertTrue(controller.beginNextUtterance(Speaker.SELF))
        assertEquals(2, recognizer.startCount)
    }

    @Test
    fun `no speech clears a partial draft and returns between utterances`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.Draft("未確定"))

        recognizer.emit(TranscriptEvent.NoSpeech)

        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        assertEquals("", controller.session.draftTranscript)
        assertTrue(controller.session.utterances.isEmpty())
        assertFalse(controller.captureState.value.microphoneActive)
    }

    @Test
    fun `late non-terminal callbacks cannot reactivate microphone after speech ended`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.SpeechEnded)

        recognizer.emit(TranscriptEvent.Ready)
        recognizer.emit(TranscriptEvent.SpeechStarted)
        recognizer.emit(TranscriptEvent.Draft("遅い下書き"))

        assertEquals(ConversationCapturePhase.PROCESSING_UTTERANCE, controller.phase)
        assertEquals("遅い下書き", controller.session.draftTranscript)
        assertFalse(controller.captureState.value.microphoneActive)
    }

    @Test
    fun `pause cancels immediately and resume never restarts automatically`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        val staleCallback = recognizer.callback
        recognizer.emit(TranscriptEvent.Draft("破棄する下書き"))

        assertTrue(controller.pause())
        assertEquals(1, recognizer.cancelCount)
        assertEquals(ConversationStatus.PAUSED, controller.session.status)
        assertEquals(ConversationCapturePhase.PAUSED, controller.phase)
        assertEquals("", controller.session.draftTranscript)
        staleCallback?.invoke(TranscriptEvent.Final("遅い結果", 1_010L, 1_020L))
        assertTrue(controller.session.utterances.isEmpty())

        assertTrue(controller.resume())
        assertEquals(ConversationStatus.LISTENING, controller.session.status)
        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        assertEquals(1, recognizer.startCount)
        assertTrue(controller.beginNextUtterance(Speaker.SELF))
        assertEquals(2, recognizer.startCount)
    }

    @Test
    fun `host stop has the same immediate non-resuming pause boundary`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.SELF)

        assertTrue(controller.stopForHost())

        assertEquals(1, recognizer.cancelCount)
        assertEquals(ConversationCapturePhase.PAUSED, controller.phase)
        assertEquals(1, recognizer.startCount)
    }

    @Test
    fun `finish during an active segment waits for terminal final then completes capture`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.Draft("最後の下書き"))

        assertTrue(controller.finish())
        assertEquals(1, recognizer.finishCount)
        assertEquals(ConversationCapturePhase.FINISHING_SEGMENT, controller.phase)
        assertEquals(ConversationStatus.LISTENING, controller.session.status)
        assertFalse(controller.captureState.value.microphoneActive)

        recognizer.emit(TranscriptEvent.Final("最後の発話", 1_010L, 1_200L))

        assertEquals(ConversationCapturePhase.COMPLETE, controller.phase)
        assertEquals(ConversationStatus.PROCESSING, controller.session.status)
        assertEquals(1_200L, controller.session.endedAt)
        assertEquals("最後の発話", controller.session.utterances.single().transcript)
    }

    @Test
    fun `finish after speech ended waits for terminal result without stopping platform twice`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.SpeechEnded)

        assertTrue(controller.finish())

        assertEquals(0, recognizer.finishCount)
        assertEquals(ConversationCapturePhase.FINISHING_SEGMENT, controller.phase)
        recognizer.emit(TranscriptEvent.Final("発話終了後の結果", 1_010L, 1_200L))
        assertEquals(ConversationCapturePhase.COMPLETE, controller.phase)
        assertEquals("発話終了後の結果", controller.session.utterances.single().transcript)
    }

    @Test
    fun `finish while between utterances completes immediately with zero utterances`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.NoSpeech)
        clock.now = 1_300L

        assertTrue(controller.finish())

        assertEquals(0, recognizer.finishCount)
        assertEquals(ConversationCapturePhase.COMPLETE, controller.phase)
        assertEquals(ConversationStatus.PROCESSING, controller.session.status)
        assertEquals(1_300L, controller.session.endedAt)
        assertTrue(controller.session.utterances.isEmpty())
    }

    @Test
    fun `force finish timeout cancels and ignores the late terminal event`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        val staleCallback = recognizer.callback
        controller.finish()
        clock.now = 1_400L

        assertTrue(controller.forceFinishAfterTimeout())

        assertEquals(1, recognizer.cancelCount)
        assertEquals(ConversationCapturePhase.COMPLETE, controller.phase)
        assertEquals(1_400L, controller.session.endedAt)
        staleCallback?.invoke(TranscriptEvent.Final("遅すぎる結果", 1_100L, 1_200L))
        assertTrue(controller.session.utterances.isEmpty())
        assertFalse(controller.forceFinishAfterTimeout())
    }

    @Test
    fun `recoverable error retries to idle boundary without auto-start`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.RecoverableError("service busy"))

        assertEquals(ConversationCapturePhase.ERROR, controller.phase)
        assertEquals(ConversationStatus.ERROR, controller.session.status)
        assertEquals(ConversationErrorSeverity.RECOVERABLE, controller.session.error?.severity)
        assertEquals("service busy", controller.session.error?.message)
        assertTrue(controller.retry())
        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        assertEquals(ConversationStatus.LISTENING, controller.session.status)
        assertEquals(1, recognizer.startCount)
        assertTrue(controller.beginNextUtterance(Speaker.SELF))
        assertEquals(2, recognizer.startCount)
    }

    @Test
    fun `fatal error cannot retry`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        recognizer.emit(TranscriptEvent.FatalError("recognizer unavailable"))

        assertEquals(ConversationErrorSeverity.FATAL, controller.session.error?.severity)
        assertFalse(controller.retry())
        assertEquals(ConversationCapturePhase.ERROR, controller.phase)
    }

    @Test
    fun `unavailable capability fails before any microphone segment starts`() {
        val recognizer = FakeRecognizer(available = false, disclosure = "지원되지 않는 기기")
        val controller = controller(recognizer)

        assertFalse(controller.begin(Speaker.PARTICIPANT))

        assertEquals(0, recognizer.startCount)
        assertEquals(ConversationStatus.ERROR, controller.session.status)
        assertEquals(ConversationErrorSeverity.FATAL, controller.session.error?.severity)
        assertEquals("지원되지 않는 기기", controller.session.error?.message)
        assertEquals(ConversationCapturePhase.ERROR, controller.phase)
    }

    @Test
    fun `close is idempotent and invalidates active callbacks`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)
        val staleCallback = recognizer.callback

        controller.close()
        controller.close()

        assertEquals(1, recognizer.closeCount)
        assertEquals(ConversationCapturePhase.CLOSED, controller.phase)
        assertEquals(ConversationStatus.PAUSED, controller.session.status)
        assertNull(controller.captureState.value.selectedSpeaker)
        staleCallback?.invoke(TranscriptEvent.Final("閉じた後", 1_010L, 1_020L))
        assertTrue(controller.session.utterances.isEmpty())
        assertFalse(controller.beginNextUtterance(Speaker.SELF))
    }

    @Test
    fun `a clock that moves backwards keeps the recognized utterance`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        controller.begin(Speaker.PARTICIPANT)

        recognizer.emit(TranscriptEvent.Final("時計が戻った", 400L, 500L))

        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        val utterance = controller.session.utterances.single()
        assertEquals("時計が戻った", utterance.transcript)
        assertEquals(1_000L, utterance.startedAt)
        assertEquals(1_000L, utterance.endedAt)
        clock.now = 300L
        assertTrue(controller.finish())
        assertEquals(1_000L, controller.session.endedAt)
    }

    @Test
    fun `the review limit stops another utterance and still finishes`() {
        val recognizer = FakeRecognizer()
        val controller = controller(recognizer)
        repeat(ConversationSession.MAX_UTTERANCES) { index ->
            assertTrue(if (index == 0) controller.begin(Speaker.SELF) else controller.beginNextUtterance(Speaker.SELF))
            recognizer.emit(TranscriptEvent.Final("文$index", 1_010L, 1_020L))
        }

        assertFalse(controller.beginNextUtterance(Speaker.SELF))
        assertEquals(ConversationSession.MAX_UTTERANCES, recognizer.startCount)
        assertEquals(ConversationCapturePhase.BETWEEN_UTTERANCES, controller.phase)
        assertTrue(controller.finish())
        assertEquals(ConversationSession.MAX_UTTERANCES, controller.session.openSourceReview().utterances.size)
    }

    private fun controller(
        recognizer: FakeRecognizer,
        participantLabel: String = Participant.DEFAULT_PARTICIPANT_LABEL,
    ) = ConversationSpeechController(
        recognizer = recognizer,
        sessionId = "live-test",
        participantLabel = participantLabel,
        clock = clock::read,
    )

    private class MutableClock(var now: Long) {
        fun read(): Long = now
    }

    private class FakeRecognizer(
        available: Boolean = true,
        processingLocation: ProcessingLocation = ProcessingLocation.ON_DEVICE,
        disclosure: String = "테스트 음성 인식",
    ) : SpeechRecognizerPort {
        private val recognitionCapability = RecognitionCapability(
            available = available,
            processingLocation = processingLocation,
            disclosure = disclosure,
        )

        var callback: ((TranscriptEvent) -> Unit)? = null
        val languageTags = mutableListOf<String>()
        var startCount = 0
        var finishCount = 0
        var cancelCount = 0
        var closeCount = 0

        override fun capability(): RecognitionCapability = recognitionCapability

        override fun start(
            request: SpeechRecognitionRequest,
            onEvent: (TranscriptEvent) -> Unit,
        ) {
            startCount += 1
            languageTags += request.languageTag
            callback = onEvent
        }

        override fun finishCurrentSegment() {
            finishCount += 1
        }

        override fun cancel() {
            cancelCount += 1
        }

        override fun close() {
            closeCount += 1
        }

        fun emit(event: TranscriptEvent) {
            callback?.invoke(event)
        }
    }
}
