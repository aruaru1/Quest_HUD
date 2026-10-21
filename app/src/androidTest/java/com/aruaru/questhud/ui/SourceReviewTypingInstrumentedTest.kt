package com.aruaru.questhud.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import com.aruaru.questhud.data.LocalWorkspaceSnapshot
import com.aruaru.questhud.data.LocalWorkspaceStorage
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SourceReviewTypingInstrumentedTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun loadingBlocksTypingAndDebouncedSavesKeepFocusAndLatestText() {
        val readGate = CountDownLatch(1)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val disk = object : LocalWorkspaceStorage {
            var snapshot = LocalWorkspaceSnapshot()
            override fun read(): LocalWorkspaceSnapshot { check(readGate.await(10, TimeUnit.SECONDS)); return snapshot }
            override fun write(snapshot: LocalWorkspaceSnapshot) { this.snapshot = snapshot }
        }
        val workspace = SourceReviewWorkspace(disk, scope)
        try {
            composeRule.setContent { SourceReviewExperience(workspace, ConversationModeCoordinator(), onClose = {}) }
            composeRule.onNodeWithTag("source_input").assertIsNotEnabled()
            readGate.countDown(); awaitLocalSave(workspace)
            composeRule.onNodeWithTag("source_input").performClick().performTextInput("첫")
            composeRule.onNodeWithTag("source_input").assertIsFocused()
            awaitLocalSave(workspace)
            composeRule.onNodeWithTag("source_input").assertIsFocused().performTextInput(" 원문")
            awaitLocalSave(workspace)
            composeRule.onNodeWithTag("source_input").assertIsFocused().assertTextContains("첫 원문")
            assertEquals("첫 원문", workspace.state.value.input)
            composeRule.onNodeWithTag("source_input").performTextInput("x".repeat(4001))
            composeRule.runOnIdle { assertTrue(workspace.state.value.error!!.contains("4,000")) }
            composeRule.onNodeWithTag("source_input").assertTextContains("첫 원문")
            // The IME may scroll the stable header out of the composed viewport on XR AVD.
            composeRule.onNodeWithTag("source_content").performScrollToNode(hasTestTag("source_error"))
            composeRule.onNodeWithTag("source_error").assertTextContains("4,000", substring = true)
        } finally { readGate.countDown(); scope.cancel() }
    }
}
