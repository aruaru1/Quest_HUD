package com.aruaru.questhud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.ConversationSession
import com.aruaru.questhud.conversation.ConversationSpeechEnvironment
import com.aruaru.questhud.conversation.ProcessingLocation
import com.aruaru.questhud.conversation.RecognitionCapability
import com.aruaru.questhud.conversation.SourceReviewWorkspace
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
    private val liveEnabled = mutableStateOf(true)
    private val sourceWorkspace = mutableStateOf<SourceReviewWorkspace?>(null)
    private var deferPermission = false
    private var pendingPermission: ((Boolean) -> Unit)? = null
    private var grantPermissionRequest = true
    private var showPermissionRationale = false
    private var settingsOpens = 0
    private lateinit var host: TestHost
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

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
                if (deferPermission) {
                    pendingPermission = callback
                } else {
                    permissionGranted = grantPermissionRequest
                    callback(grantPermissionRequest)
                }
            },
            shouldShowMicrophoneRationale = { showPermissionRationale },
            openAppSettings = { settingsOpens += 1 },
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides host) {
                MaterialTheme {
                    val workspace = sourceWorkspace.value
                    if (workspace == null) {
                        ConversationExperience(
                            lifecycleCoordinator = coordinator,
                            speechEnvironment = environment,
                            liveSpeechEnabled = liveEnabled.value,
                            onClose = coordinator::closeConversation,
                        )
                    } else {
                        SourceReviewExperience(workspace, coordinator, environment, liveEnabled.value,
                            onClose = coordinator::closeConversation)
                    }
                }
            }
        }
    }

    @Test
    fun cancellingDraftReplacementKeepsTheDraftAndTheCompletedTranscript() {
        val workspace = SourceReviewWorkspace { _, _ -> 0 }
        composeRule.runOnIdle {
            workspace.input("existing draft")
            sourceWorkspace.value = workspace
        }
        val open = string(R.string.source_review_open_capture)
        composeRule.onNodeWithTag("source_content").performScrollToNode(hasText(open))
        composeRule.onNodeWithText(open).performClick()
        startLiveCapture()
        composeRule.runOnIdle {
            val now = System.currentTimeMillis() + 1_000L
            recognizer.emit(TranscriptEvent.Final("確認します", now, now + 100L))
        }
        clickLiveControl("live_finish")
        composeRule.onAllNodesWithText(string(R.string.conversation_stop_input))[1].performClick()
        clickLiveControl("live_source_review")
        composeRule.onNodeWithText(string(R.string.source_review_cancel)).performClick()
        composeRule.runOnIdle {
            assertEquals("existing draft", workspace.state.value.input)
            assertEquals(null, workspace.state.value.session)
        }
        composeRule.onNodeWithTag("live_conversation_content").performScrollToNode(hasText("確認します"))
        composeRule.onNodeWithText("確認します").assertIsDisplayed()
        clickLiveControl("live_source_review")
        composeRule.onNodeWithText(string(R.string.source_review_replace_draft_confirm)).performClick()
        composeRule.runOnIdle {
            assertEquals("", workspace.state.value.input)
            assertEquals("確認します", workspace.state.value.session?.utterances?.single()?.transcript)
        }
    }

    @Test
    fun disablingLiveSpeechInvalidatesTheSelectionAndOutstandingPermission() {
        composeRule.runOnIdle { deferPermission = true }
        selectLiveInput()
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.runOnIdle { liveEnabled.value = false }
        composeRule.runOnIdle {
            permissionGranted = true
            requireNotNull(pendingPermission).invoke(true)
        }
        composeRule.onNodeWithTag("conversation_content").performScrollToNode(hasTestTag("start_conversation"))
        composeRule.onNodeWithText(string(R.string.conversation_start_scripted)).assertIsDisplayed()
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.runOnIdle {
            assertEquals(1, permissionRequests)
            assertEquals(0, recognizer.startCount)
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

        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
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

        composeRule.onNodeWithText(string(R.string.conversation_mic_paused)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.conversation_live_paused))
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
        composeRule.onNodeWithText(string(R.string.conversation_finish_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.conversation_stop_input))[1].performClick()

        composeRule.onNodeWithText(string(R.string.conversation_mic_complete)).assertIsDisplayed()
        composeRule.onNodeWithText(
            plural(R.plurals.conversation_live_complete_body, 1),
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
        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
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
        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, permissionRequests) }
    }

    @Test
    fun finalResultAndPauseResumeRequireAnExplicitNextSegment() {
        startLiveCapture()
        composeRule.runOnIdle {
            val now = System.currentTimeMillis() + 1_000L
            recognizer.emit(TranscriptEvent.Final("確認します", now, now + 100L))
        }
        composeRule.onNodeWithText(string(R.string.conversation_mic_ready)).assertIsDisplayed()
        clickLiveControl("listen_next_utterance")
        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
        clickLiveControl("live_pause")
        composeRule.onNodeWithText(string(R.string.conversation_mic_paused)).assertIsDisplayed()
        clickLiveControl("live_resume")
        composeRule.onNodeWithText(string(R.string.conversation_mic_ready)).assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(2, recognizer.startCount)
            assertEquals(1, recognizer.cancelCount)
        }
        clickLiveControl("listen_next_utterance")
        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(3, recognizer.startCount) }
    }

    @Test
    fun serviceErrorRetryReturnsToIdleWithoutRestartingTheMicrophone() {
        startLiveCapture()
        composeRule.runOnIdle { recognizer.emit(TranscriptEvent.RecoverableError("service busy")) }
        composeRule.onNodeWithText(string(R.string.conversation_mic_error)).assertIsDisplayed()
        clickLiveControl("live_retry")
        composeRule.onNodeWithText(string(R.string.conversation_mic_ready)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, recognizer.startCount) }
        clickLiveControl("listen_next_utterance")
        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(2, recognizer.startCount) }
    }

    @Test
    fun endingAnUnresponsiveSegmentTimesOutAndRejectsLateResults() {
        startLiveCapture()
        clickLiveControl("live_finish")
        composeRule.onAllNodesWithText(string(R.string.conversation_stop_input))[1].performClick()
        composeRule.onNodeWithText(string(R.string.conversation_mic_finishing)).assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(5_100L)
        composeRule.onNodeWithText(string(R.string.conversation_mic_complete)).assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(1, recognizer.cancelCount)
            val now = System.currentTimeMillis()
            recognizer.emit(TranscriptEvent.Final("遅い結果", now, now + 100L))
        }
        composeRule.onNodeWithText(string(R.string.conversation_mic_complete)).assertIsDisplayed()
        composeRule.onNodeWithText("遅い結果").assertDoesNotExist()
    }

    @Test
    fun fatalSpeechErrorStillOpensTheConfirmedSourceForReview() {
        val workspace = SourceReviewWorkspace { _, actions -> actions.size }
        composeRule.runOnIdle { sourceWorkspace.value = workspace }
        val open = string(R.string.source_review_open_capture)
        composeRule.onNodeWithTag("source_content").performScrollToNode(hasText(open))
        composeRule.onNodeWithText(open).performClick()
        startLiveCapture()
        composeRule.runOnIdle {
            val now = System.currentTimeMillis()
            recognizer.emit(TranscriptEvent.Final("明日確認します", now, now + 1L))
        }
        clickLiveControl("listen_next_utterance")
        composeRule.runOnIdle { recognizer.emit(TranscriptEvent.FatalError("stopped")) }

        clickLiveControl("live_error_review")

        composeRule.runOnIdle {
            assertEquals("明日確認します", workspace.state.value.session?.utterances?.single()?.transcript)
        }
        composeRule.onNodeWithTag("source_content").assertIsDisplayed()
    }

    @Test
    fun utteranceLimitReplacesTheNextButtonWithGuidance() {
        startLiveCapture()
        repeat(ConversationSession.MAX_UTTERANCES) { index ->
            if (index > 0) clickLiveControl("listen_next_utterance")
            composeRule.runOnIdle {
                val now = System.currentTimeMillis()
                recognizer.emit(TranscriptEvent.Final("文$index", now, now))
            }
        }

        composeRule.onNodeWithTag("live_conversation_content").performScrollToNode(hasTestTag("live_limit"))
        composeRule.onNodeWithTag("live_limit").assertIsDisplayed()
        composeRule.onNodeWithTag("listen_next_utterance").assertDoesNotExist()
        clickLiveControl("live_finish")
        composeRule.onNodeWithText(string(R.string.conversation_finish_title)).assertIsDisplayed()
    }

    private fun startLiveCapture() {
        selectLiveInput()
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.onNodeWithText(string(R.string.conversation_mic_listening)).assertIsDisplayed()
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
