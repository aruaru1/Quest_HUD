package com.aruaru.questhud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.state.QuestHudStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class SourceReviewInstrumentedTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun textReviewExplicitApprovalCreatesActualCompletableQuest() {
        val store = QuestHudStore(CoroutineScope(Dispatchers.Main), object : WorkspaceQuestGateway {
            override suspend fun fetchQuests(accessToken: String) = WorkspaceQuestSyncResult(emptyList())
            override suspend fun completeQuest(accessToken: String, quest: Quest) = Unit
        })
        val workspace = SourceReviewWorkspace(store::addLocalQuests)
        val coordinator = ConversationModeCoordinator().also { it.openConversation() }
        composeRule.setContent { MaterialTheme { SourceReviewExperience(workspace, coordinator, onClose = {}) } }
        capture("01-input")
        composeRule.onNodeWithTag("source_input").performTextInput("금요일까지 제안서 초안을 보내겠습니다.")
        composeRule.onNodeWithTag("source_review").performClick()
        capture("02-source")
        scroll("source_evidence_0"); composeRule.onNodeWithTag("source_evidence_0").performClick()
        scroll("source_action_input"); composeRule.onNodeWithTag("source_action_input").performTextInput("제안서 초안 보내기")
        scroll("source_add_candidate"); composeRule.onNodeWithTag("source_add_candidate").performClick()
        val acceptTag = "source_accept_${workspace.state.value.session!!.review!!.actionCandidates.single().id}"
        scroll(acceptTag); composeRule.onNodeWithTag(acceptTag).performClick()
        capture("03-candidate")
        composeRule.runOnIdle { assertTrue(store.state.value.quests.none { it.userCreated }) }
        scroll("source_confirm"); composeRule.onNodeWithTag("source_confirm").performClick()
        capture("04-confirm")
        composeRule.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(com.aruaru.questhud.R.string.source_review_review_again)).performClick()
        composeRule.runOnIdle { assertTrue(store.state.value.quests.none { it.userCreated }) }
        scroll("source_confirm"); composeRule.onNodeWithTag("source_confirm").performClick()
        composeRule.onNodeWithTag("source_publish").performClick()
        scroll("source_published"); composeRule.onNodeWithTag("source_published").assertIsDisplayed()
        capture("05-result")
        composeRule.runOnIdle {
            workspace.publishConfirmed()
            val quest = store.state.value.quests.single { it.userCreated }
            assertEquals("제안서 초안 보내기", quest.title)
            store.complete(com.aruaru.questhud.model.QuestIdentity(quest.source, quest.id))
            assertTrue(store.state.value.quests.single { it.userCreated }.completed)
        }
    }

    private fun scroll(tag: String) {
        composeRule.onNodeWithTag("source_content").performScrollToNode(hasTestTag(tag))
    }
    private fun capture(name: String) {
        composeRule.waitForIdle()
        val node = if (name == "04-confirm") composeRule.onNode(isDialog()) else composeRule.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "review-screens").also { it.mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { path ->
            val output = File(path, "review-screens").also { it.mkdirs() }
            File(output, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
