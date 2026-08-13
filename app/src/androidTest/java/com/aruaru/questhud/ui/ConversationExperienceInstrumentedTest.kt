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
        composeRule.onNodeWithContentDescription("TODAY Quest 패널 축소됨").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("NEXT Quest 패널 축소됨").assertIsDisplayed()
        composeRule.onNodeWithTag("start_conversation").performClick()

        composeRule.onNodeWithTag("end_and_review").assertIsNotEnabled()
        composeRule.onNodeWithText("검토하려면 발화를 하나 이상 추가하세요.").assertIsDisplayed()

        composeRule.onNodeWithTag("next_utterance").performClick()
        composeRule.onNodeWithTag("end_and_review").assertIsEnabled()
    }

    @Test
    fun emptyConversationBackExitsWithoutEnteringReview() {
        composeRule.onNodeWithTag("start_conversation").performClick()

        Espresso.pressBack()
        composeRule.onNodeWithText(
            "검토할 발화가 없습니다. 입력을 끄고 검토 없이 Quest로 돌아갑니다.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("검토 없이 종료").performClick()

        composeRule.runOnIdle {
            assertEquals(ExperienceMode.QUEST, coordinator.state.value.mode)
        }
        assertTrue(
            composeRule.onAllNodesWithText("문맥 반영 번역").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun hostStopPausesVisibleConversation() {
        composeRule.onNodeWithTag("start_conversation").performClick()
        composeRule.runOnIdle { coordinator.onHostStopped() }

        composeRule.onNodeWithText("입력이 일시정지되었습니다. 새 발화를 받지 않습니다.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("next_utterance").assertIsNotEnabled()
    }

    @Test
    fun actionSelectionRequiresFinalConfirmation() {
        composeRule.onNodeWithTag("start_conversation").performClick()
        repeat(3) { composeRule.onNodeWithTag("next_utterance").performClick() }
        composeRule.onNodeWithTag("end_and_review").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("문맥 반영 번역").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("conversation_content")
            .performScrollToNode(hasTestTag("action_action-review-proposal_quest"))
        composeRule.onNodeWithContentDescription(
            "액션 후보 1, 내일 오후 3시까지 기획서 검토 의견 보내기: Quest 후보로 선택",
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("action_action-review-proposal_quest").performClick()

        composeRule.onNodeWithText("Quest 후보로 선택됨 · 아직 등록되지 않음")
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
        composeRule.onNodeWithText("승인 항목을 확정할까요?").assertIsDisplayed()
        composeRule.onNodeWithText("확정").performClick()

        composeRule.onNodeWithTag("conversation_content").performScrollToNode(
            hasText("1개 항목이 검토 완료되었습니다. 이 프로토타입은 실제로 등록하지 않습니다."),
        )
        composeRule.onNodeWithText(
            "1개 항목이 검토 완료되었습니다. 이 프로토타입은 실제로 등록하지 않습니다.",
        ).assertIsDisplayed()
    }
}
