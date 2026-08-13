package com.aruaru.questhud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.ConversationSpeechEnvironment
import com.aruaru.questhud.conversation.ProcessingLocation
import com.aruaru.questhud.conversation.RecognitionCapability
import com.aruaru.questhud.conversation.SpeechRecognitionRequest
import com.aruaru.questhud.conversation.SpeechRecognizerPort
import com.aruaru.questhud.conversation.TranscriptEvent
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ConversationLiveSpeechInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var coordinator: ConversationModeCoordinator
    private lateinit var recognizer: FakeSpeechRecognizer
    private var permissionGranted = false
    private var permissionRequests = 0

    @Before
    fun setUp() {
        coordinator = ConversationModeCoordinator().also { check(it.openConversation()) }
        recognizer = FakeSpeechRecognizer()
        permissionGranted = false
        permissionRequests = 0
        val environment = ConversationSpeechEnvironment(
            capability = recognizer.capability(),
            createRecognizer = { recognizer },
            isMicrophonePermissionGranted = { permissionGranted },
            requestMicrophonePermission = { callback ->
                permissionRequests += 1
                permissionGranted = true
                callback(true)
            },
            shouldShowMicrophoneRationale = { false },
            openAppSettings = {},
        )
        composeRule.setContent {
            MaterialTheme {
                ConversationExperience(
                    lifecycleCoordinator = coordinator,
                    speechEnvironment = environment,
                    liveSpeechEnabled = true,
                    onClose = coordinator::closeConversation,
                )
            }
        }
    }

    @Test
    fun remoteConsentAndExplicitStartGateTheMicrophonePermissionRequest() {
        composeRule.onNodeWithTag("provider_live").performClick()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithTag("start_conversation").assertIsNotEnabled()
        composeRule.runOnIdle {
            assertEquals(0, permissionRequests)
            assertEquals(0, recognizer.startCount)
        }

        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("remote_processing_consent"))
        composeRule.onNodeWithTag("remote_processing_consent").performClick()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithTag("start_conversation").assertIsEnabled().performClick()

        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(1, permissionRequests)
            assertEquals(1, recognizer.startCount)
            assertEquals(listOf("ja-JP"), recognizer.languageTags)
        }
    }

    @Test
    fun hostStopImmediatelyCancelsCaptureAndLeavesTheMicrophoneOff() {
        startLiveCapture()

        composeRule.runOnIdle { coordinator.onHostStopped() }

        composeRule.onNodeWithText("MIC OFF · PAUSED").assertIsDisplayed()
        composeRule.onNodeWithText("입력이 일시정지되었습니다. 마이크는 꺼져 있습니다.")
            .assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, recognizer.cancelCount) }
    }

    @Test
    fun liveCaptureEndsWithOriginalTranscriptWithoutInventingReviewResults() {
        startLiveCapture()
        val now = System.currentTimeMillis() + 1_000L
        composeRule.runOnIdle {
            recognizer.emit(TranscriptEvent.Final("明日の午後に確認します", now, now + 400L))
        }

        composeRule.onNodeWithTag("live_conversation_content")
            .performScrollToNode(hasTestTag("live_finish"))
        composeRule.onNodeWithTag("live_finish").performClick()
        composeRule.onNodeWithText("음성 입력을 종료할까요?").assertIsDisplayed()
        composeRule.onAllNodesWithText("입력 종료")[1].performClick()

        composeRule.onNodeWithText("MIC OFF · COMPLETE").assertIsDisplayed()
        composeRule.onNodeWithText(
            "확정 원문 1개를 확인했습니다. 번역·요약·액션 추출은 아직 실행하지 않았습니다.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("明日の午後に確認します").assertIsDisplayed()
    }

    private fun startLiveCapture() {
        composeRule.onNodeWithTag("provider_live").performClick()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("remote_processing_consent"))
        composeRule.onNodeWithTag("remote_processing_consent").performClick()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
    }

    private class FakeSpeechRecognizer : SpeechRecognizerPort {
        var startCount = 0
        var cancelCount = 0
        val languageTags = mutableListOf<String>()
        private var callback: ((TranscriptEvent) -> Unit)? = null

        override fun capability(): RecognitionCapability = RecognitionCapability(
            available = true,
            processingLocation = ProcessingLocation.MIXED,
            disclosure = "테스트 시스템 인식 서비스에서 원격 처리될 수 있습니다.",
        )

        override fun start(
            request: SpeechRecognitionRequest,
            onEvent: (TranscriptEvent) -> Unit,
        ) {
            startCount += 1
            languageTags += request.languageTag
            callback = onEvent
            onEvent(TranscriptEvent.Ready)
        }

        override fun finishCurrentSegment() = Unit

        override fun cancel() {
            cancelCount += 1
        }

        override fun close() = Unit

        fun emit(event: TranscriptEvent) {
            requireNotNull(callback).invoke(event)
        }
    }
}
