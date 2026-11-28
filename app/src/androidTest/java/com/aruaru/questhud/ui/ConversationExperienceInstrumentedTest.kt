package com.aruaru.questhud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.ExperienceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ConversationExperienceInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var coordinator: ConversationModeCoordinator

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    @Before
    fun setUp() {
        coordinator = ConversationModeCoordinator().also { check(it.openConversation()) }
        composeRule.setContent {
            MaterialTheme {
                ConversationExperience(
                    lifecycleCoordinator = coordinator,
                    onClose = coordinator::closeConversation,
                )
            }
        }
    }

    @Test
    fun emptyConversationCannotEnterReview() {
        composeRule.onNodeWithContentDescription(
            string(R.string.conversation_handle_collapsed_description, string(R.string.conversation_handle_today)),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            string(R.string.conversation_handle_collapsed_description, string(R.string.conversation_handle_next)),
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("start_conversation").performClick()

        composeRule.onNodeWithTag("end_and_review").assertIsNotEnabled()
        composeRule.onNodeWithText(string(R.string.conversation_add_one_to_review)).assertIsDisplayed()

        composeRule.onNodeWithTag("next_utterance").performClick()
        composeRule.onNodeWithTag("end_and_review").assertIsEnabled()
    }

    @Test
    fun emptyConversationBackExitsWithoutEnteringReview() {
        composeRule.onNodeWithTag("start_conversation").performClick()

        Espresso.pressBack()
        composeRule.onNodeWithText(
            string(R.string.conversation_end_without_utterances),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.conversation_end_without_review)).performClick()

        composeRule.runOnIdle {
            assertEquals(ExperienceMode.QUEST, coordinator.state.value.mode)
        }
        assertTrue(
            composeRule.onAllNodesWithText(string(R.string.conversation_translation_heading)).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun hostStopPausesVisibleConversation() {
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.runOnIdle { coordinator.onHostStopped() }

        composeRule.onNodeWithText(string(R.string.conversation_paused_notice))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("next_utterance").assertIsNotEnabled()
    }

    @Test
    fun actionSelectionRequiresFinalConfirmation() {
        composeRule.onNodeWithTag("start_conversation").performClick()
        repeat(3) { composeRule.onNodeWithTag("next_utterance").performClick() }
        composeRule.onNodeWithTag("end_and_review").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(string(R.string.conversation_translation_heading)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("action_action-review-proposal_quest"))
        composeRule.onNodeWithContentDescription(
            // The scripted action text is demo data and is not localized.
            string(R.string.conversation_candidate_accessible, 1, "내일 오후 3시까지 기획서 검토 의견 보내기") +
                ": " + string(R.string.conversation_select_quest),
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("action_action-review-proposal_quest").performClick()

        composeRule.onNodeWithText(string(R.string.conversation_selected_not_registered, "Quest"))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("confirm_actions"))
        composeRule.onNodeWithTag("confirm_actions").assertIsNotEnabled()

        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("action_action-share-final_dismiss"))
        composeRule.onNodeWithTag("action_action-share-final_dismiss").performClick()

        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("confirm_actions"))
        composeRule.onNodeWithTag("confirm_actions").assertIsEnabled().performClick()
        composeRule.onNodeWithText(string(R.string.conversation_confirm_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.conversation_confirm)).performClick()

        composeRule.onNodeWithTag("conversation_content").performScrollToNode(
            hasText(plural(R.plurals.conversation_reviewed_count, 1)),
        )
        composeRule.onNodeWithText(
            plural(R.plurals.conversation_reviewed_count, 1),
        ).assertIsDisplayed()
    }
}
