package com.aruaru.questhud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    private var grantPermissionRequest = true
    private var showPermissionRationale = false
    private var settingsOpens = 0
    private lateinit var host: TestHost

    @Before
    fun setUp() {
        coordinator = ConversationModeCoordinator().also { check(it.openConversation()) }
        recognizer = FakeSpeechRecognizer()
        permissionGranted = false
        permissionRequests = 0
        grantPermissionRequest = true
        showPermissionRationale = false
        settingsOpens = 0
        composeRule.runOnIdle {
            host = TestHost().also { it.registry.currentState = Lifecycle.State.RESUMED }
        }
        val environment = ConversationSpeechEnvironment(
            capability = recognizer.capability(),
            createRecognizer = { recognizer },
            isMicrophonePermissionGranted = { permissionGranted },
            requestMicrophonePermission = { callback ->
                permissionRequests += 1
                permissionGranted = grantPermissionRequest
                callback(grantPermissionRequest)
            },
            shouldShowMicrophoneRationale = { showPermissionRationale },
            openAppSettings = { settingsOpens += 1 },
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides host) {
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

    @Test
    fun deniedPermissionCanBeRetriedWithoutStartingCapture() {
        composeRule.runOnIdle {
            grantPermissionRequest = false
            showPermissionRationale = true
        }
        selectLiveInput()
        composeRule.onNodeWithTag("start_conversation").performClick()

        composeRule.onNodeWithTag("start_conversation").assertIsEnabled()
        composeRule.runOnIdle {
            assertEquals(1, permissionRequests)
            assertEquals(0, recognizer.startCount)
            grantPermissionRequest = true
        }
        // The denial/rationale message increases setup height on a narrow phone viewport.
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithTag("start_conversation").assertIsDisplayed()
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(2, permissionRequests) }
    }

    @Test
    fun returningFromSettingsRefreshesPermissionWithoutStartingCapture() {
        composeRule.runOnIdle { grantPermissionRequest = false }
        selectLiveInput()
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.onNodeWithTag("start_conversation").assertIsNotEnabled()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("open_microphone_settings"))
        composeRule.onNodeWithTag("open_microphone_settings").performClick()

        composeRule.runOnIdle {
            host.registry.currentState = Lifecycle.State.CREATED
            host.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithTag("start_conversation").assertIsNotEnabled()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("open_microphone_settings"))
        composeRule.onNodeWithTag("open_microphone_settings").performClick()

        composeRule.runOnIdle {
            host.registry.currentState = Lifecycle.State.CREATED
            permissionGranted = true
            host.registry.currentState = Lifecycle.State.RESUMED
        }

        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithTag("start_conversation").assertIsEnabled()
        composeRule.runOnIdle {
            assertEquals(2, settingsOpens)
            assertEquals(1, permissionRequests)
            assertEquals(0, recognizer.startCount)
        }
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, permissionRequests) }
    }

    @Test
    fun finalResultAndPauseResumeRequireAnExplicitNextSegment() {
        startLiveCapture()
        composeRule.runOnIdle {
            val now = System.currentTimeMillis() + 1_000L
            recognizer.emit(TranscriptEvent.Final("確認します", now, now + 100L))
        }
        composeRule.onNodeWithText("MIC OFF · READY").assertIsDisplayed()
        clickLiveControl("listen_next_utterance")
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
        clickLiveControl("live_pause")
        composeRule.onNodeWithText("MIC OFF · PAUSED").assertIsDisplayed()
        clickLiveControl("live_resume")
        composeRule.onNodeWithText("MIC OFF · READY").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(2, recognizer.startCount)
            assertEquals(1, recognizer.cancelCount)
        }
        clickLiveControl("listen_next_utterance")
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(3, recognizer.startCount) }
    }

    @Test
    fun serviceErrorRetryReturnsToIdleWithoutRestartingTheMicrophone() {
        startLiveCapture()
        composeRule.runOnIdle { recognizer.emit(TranscriptEvent.RecoverableError("service busy")) }
        composeRule.onNodeWithText("MIC OFF · ERROR").assertIsDisplayed()
        clickLiveControl("live_retry")
        composeRule.onNodeWithText("MIC OFF · READY").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, recognizer.startCount) }
        clickLiveControl("listen_next_utterance")
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(2, recognizer.startCount) }
    }

    @Test
    fun endingAnUnresponsiveSegmentTimesOutAndRejectsLateResults() {
        startLiveCapture()
        clickLiveControl("live_finish")
        composeRule.onAllNodesWithText("입력 종료")[1].performClick()
        composeRule.onNodeWithText("MIC OFF · FINISHING").assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(5_100L)
        composeRule.onNodeWithText("MIC OFF · COMPLETE").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(1, recognizer.cancelCount)
            val now = System.currentTimeMillis()
            recognizer.emit(TranscriptEvent.Final("遅い結果", now, now + 100L))
        }
        composeRule.onNodeWithText("MIC OFF · COMPLETE").assertIsDisplayed()
        composeRule.onNodeWithText("遅い結果").assertDoesNotExist()
    }

    private fun startLiveCapture() {
        selectLiveInput()
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.onNodeWithText("MIC ON · LISTENING").assertIsDisplayed()
    }

    private fun selectLiveInput() {
        composeRule.onNodeWithTag("provider_live").performClick()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("remote_processing_consent"))
        composeRule.onNodeWithTag("remote_processing_consent").performClick()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("start_conversation"))
    }

    private fun clickLiveControl(tag: String) {
        composeRule.onNodeWithTag("live_conversation_content")
            .performScrollToNode(hasTestTag(tag))
        composeRule.onNodeWithTag(tag).performClick()
    }

    private class TestHost : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle = registry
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
