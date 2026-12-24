package com.aruaru.questhud.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.platform.SpatialCapabilities
import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import com.aruaru.questhud.conversation.scriptedOnlySpeechEnvironment
import com.aruaru.questhud.data.LocalWorkspaceSnapshot
import com.aruaru.questhud.data.LocalWorkspaceStorage
import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.state.QuestHudStore
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.IOException

/** In-memory storage only: the app's real local data is never touched. */
class InputProtectionInstrumentedTest {
    @get:Rule val composeRule = createComposeRule()

    private class Disk : LocalWorkspaceStorage {
        @Volatile var snapshot = LocalWorkspaceSnapshot()
        @Volatile var fail = false
        override fun read() = snapshot
        override fun write(snapshot: LocalWorkspaceSnapshot) {
            if (fail) throw IOException("test")
            this.snapshot = snapshot
        }
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val disk = Disk()
    private lateinit var workspace: SourceReviewWorkspace
    private lateinit var store: QuestHudStore

    @Before fun setUp() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            workspace = SourceReviewWorkspace(disk, scope)
            store = QuestHudStore(scope, object : WorkspaceQuestGateway {
                override suspend fun fetchQuests(accessToken: String) = WorkspaceQuestSyncResult(emptyList())
                override suspend fun completeQuest(accessToken: String, quest: Quest) = Unit
            })
            store.completeLocal = { workspace.completeLocal(it) }
        }
        awaitLocalSave(workspace)
    }

    @After fun tearDown() = scope.cancel()

    @Test fun completedTaskCanBeBroughtBackFromTheNotice() {
        showHud("우유 사기")
        val id = task().id
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("quest_complete_compact_$id").performClick()
        settle()
        composeRule.onNodeWithTag("hud_complete_notice").assertIsDisplayed()
        assertTrue(disk.snapshot.quests.single().completed)
        disk.fail = true
        composeRule.onNodeWithTag("hud_undo_complete").performClick(); settle()
        composeRule.onNodeWithText(string(R.string.source_review_error_write_failed)).assertIsDisplayed()
        disk.fail = false
        composeRule.onNodeWithTag("hud_undo_complete").performClick(); settle()
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithTag("hud_complete_notice").assertDoesNotExist()
        composeRule.onNodeWithTag("quest_complete_compact_$id").assertIsDisplayed()
        assertFalse(disk.snapshot.quests.single().completed)
    }

    @Test fun taskCanBeEditedAndDeletedAndAFailedSaveKeepsTheText() {
        showHud("우유 사기")
        val id = task().id
        composeRule.onNodeWithContentDescription(string(R.string.hud_rail_expand)).performClick()
        composeRule.onNodeWithTag("quest_edit_$id").performScrollTo().performClick()
        composeRule.onNodeWithTag("hud_edit_task_input").assertTextContains("우유 사기").performTextReplacement("두유 사기")
        disk.fail = true
        composeRule.onNodeWithTag("hud_edit_task_save").performClick(); awaitLocalSave(workspace)
        composeRule.onNodeWithTag("hud_edit_task_input").assertTextContains("두유 사기")
        assertEquals("우유 사기", disk.snapshot.quests.single().title)
        disk.fail = false
        composeRule.onNodeWithTag("hud_edit_task_save").performClick(); awaitLocalSave(workspace)
        composeRule.onNodeWithTag("hud_edit_task_panel").assertDoesNotExist()
        assertEquals("두유 사기", disk.snapshot.quests.single().title)

        composeRule.onNodeWithTag("quest_edit_$id").performScrollTo().performClick()
        composeRule.onNodeWithTag("hud_edit_task_delete").performClick()
        composeRule.onNodeWithTag("hud_edit_task_delete_title").assertIsDisplayed()
        assertEquals(1, disk.snapshot.quests.size)
        composeRule.onNodeWithTag("hud_edit_task_delete_confirm").performClick(); awaitLocalSave(workspace)
        composeRule.onNodeWithTag("hud_edit_task_panel").assertDoesNotExist()
        assertTrue(disk.snapshot.quests.isEmpty())
    }

    @Test fun taskOfTheRegisteredSourceExplainsWhyItIsLocked() {
        listOf<() -> Unit>(
            { workspace.input("금요일까지 초안을 보내겠습니다.") },
            { workspace.reviewText() },
            { workspace.addAction("초안 보내기", workspace.state.value.session!!.utterances.single().id) },
            { workspace.decide(workspace.state.value.session!!.review!!.actionCandidates.single().id, true) },
            { workspace.requestConfirmation() },
            { workspace.publishConfirmed() },
        ).forEach { InstrumentationRegistry.getInstrumentation().runOnMainSync(it); awaitLocalSave(workspace) }
        val linked = workspace.localQuests.value.single().id
        showHud("우유 사기")
        composeRule.onNodeWithContentDescription(string(R.string.hud_rail_expand)).performClick()
        composeRule.onNodeWithTag("quest_edit_$linked").performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.hud_task_linked)).assertIsDisplayed()
        composeRule.onNodeWithTag("hud_edit_task_input").assertDoesNotExist()
        composeRule.onNodeWithTag("hud_edit_task_delete").assertDoesNotExist()
    }

    @Test fun leavingTheEditorWaitsForTheSaveAndKeepsTheTextOnFailure() {
        var closed = 0
        composeRule.setContent { SourceReviewExperience(workspace, ConversationModeCoordinator(), onClose = { closed++ }) }
        composeRule.onNodeWithTag("source_input").performTextInput("보관할 원문")
        awaitLocalSave(workspace)
        disk.fail = true
        composeRule.onNodeWithTag("source_input").performTextInput(" 추가")
        composeRule.onNodeWithTag("source_content").performScrollToNode(hasText(string(R.string.source_review_back)))
        composeRule.onNodeWithText(string(R.string.source_review_back)).performClick()
        composeRule.onNodeWithTag("source_keep").performClick(); awaitLocalSave(workspace)
        composeRule.onNodeWithText(string(R.string.source_review_discard_unsaved)).assertIsDisplayed()
        assertEquals(0, closed)
        disk.fail = false
        composeRule.onNodeWithTag("source_keep").performClick(); awaitLocalSave(workspace)
        composeRule.runOnIdle { assertEquals(1, closed) }
        assertTrue(disk.snapshot.review.input.contains("추가"))
    }

    @Test fun failedCandidateAndSourceEditKeepTheTypedText() {
        composeRule.setContent { SourceReviewExperience(workspace, ConversationModeCoordinator(), onClose = {}) }
        composeRule.onNodeWithTag("source_input").performTextInput("금요일까지 초안을 보내겠습니다.")
        awaitLocalSave(workspace)
        composeRule.onNodeWithTag("source_review").performClick(); awaitLocalSave(workspace)
        scroll("source_action_input")
        composeRule.onNodeWithTag("source_action_input").performTextInput("초안 보내기")
        disk.fail = true
        scroll("source_add_candidate"); composeRule.onNodeWithTag("source_add_candidate").performClick(); awaitLocalSave(workspace)
        scroll("source_action_input")
        composeRule.onNodeWithTag("source_action_input").assertTextContains("초안 보내기")
        disk.fail = false
        scroll("source_add_candidate"); composeRule.onNodeWithTag("source_add_candidate").performClick(); awaitLocalSave(workspace)
        composeRule.runOnIdle { assertEquals("초안 보내기", workspace.state.value.session!!.review!!.actionCandidates.single().text) }

        composeRule.onNodeWithTag("source_content").performScrollToNode(hasText(string(R.string.source_review_edit_source_title)))
        composeRule.onNodeWithText(string(R.string.source_review_edit_source_title)).performClick()
        composeRule.onNodeWithTag("source_edit_field").performTextReplacement("고친 원문")
        disk.fail = true
        composeRule.onNodeWithText(string(R.string.source_review_edit_apply)).performClick(); awaitLocalSave(workspace)
        composeRule.onNodeWithTag("source_edit_field").assertTextContains("고친 원문")
        disk.fail = false
        composeRule.onNodeWithText(string(R.string.source_review_edit_apply)).performClick(); awaitLocalSave(workspace)
        composeRule.onNodeWithTag("source_edit_field").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals("고친 원문", workspace.state.value.session!!.utterances.single().transcript) }
    }

    private fun showHud(title: String) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { workspace.quickAdd(title) { check(it == null) } }
        awaitLocalSave(workspace)
        composeRule.setContent {
            // The same wiring as QuestHudViewModel.
            LaunchedEffect(Unit) {
                var previous = workspace.localQuests.value
                workspace.localQuests.collect { quests ->
                    store.replaceLocalQuests(quests)
                    quests.firstOrNull { quest -> quest.completed && previous.any { it.id == quest.id && !it.completed } }
                        ?.let { store.rewardLocal(it.identity) }
                    previous = quests
                }
            }
            // The flat HUD, also on an XR emulator: Compose tests cannot see into a SpatialPanel.
            CompositionLocalProvider(
                LocalSession provides null,
                LocalSpatialCapabilities provides SpatialCapabilities.NoCapabilities,
            ) { QuestHudApp(
                stateFlow = store.state, onComplete = store::complete, onNavigate = {}, onCancelNavigation = {},
                onConnectGoogle = {}, onEnableLocation = {}, compassSkinPath = null, compassSkinRevision = 0,
                compassSkinMessage = "", onChooseCompassSkin = {}, onResetCompassSkin = {},
                onRewardConsumed = store::consumeReward, experienceCoordinator = ConversationModeCoordinator(),
                speechEnvironment = scriptedOnlySpeechEnvironment(), sourceWorkspace = workspace,
            ) }
        }
        composeRule.onNodeWithText(title).assertIsDisplayed()
    }

    private fun task() = store.state.value.quests.single { it.userCreated }
    private fun string(id: Int) = context.getString(id)
    private fun scroll(tag: String) = composeRule.onNodeWithTag("source_content").performScrollToNode(hasTestTag(tag)).let { }

    /** Lets the save and the short fade finish without running into the notice's own timeout. */
    private fun settle() {
        repeat(5) {
            composeRule.mainClock.advanceTimeBy(100)
            awaitLocalSave(workspace)
        }
    }
}
