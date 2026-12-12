package com.aruaru.questhud.ui

import android.content.pm.ActivityInfo
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.MainActivity
import com.aruaru.questhud.R
import com.aruaru.questhud.state.QuestHudViewModel
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real MainActivity/flat-HUD wiring; phone AVD only, never a physical microphone test. */
class QuestHudMainFlowInstrumentedTest {
    @get:Rule val composeRule = createEmptyComposeRule()

    @Test fun sourceToVisibleQuestAndHudCompletionSurvivesRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeFalse("XR full-space launch requires its separate launcher/UAT",
            context.packageManager.hasSystemFeature("android.software.xr.immersive") ||
                context.packageManager.hasSystemFeature("android.software.xr.api.spatial"))
        requirePersistenceTestEmulator()
        awaitLocalSave(); localMutation { it.deleteAllLocal() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var owner: QuestHudViewModel
            scenario.onActivity { owner = ViewModelProvider(it)[QuestHudViewModel::class.java] }
            composeRule.onNodeWithTag("open_source_review").performClick()
            composeRule.onNodeWithTag("source_input").performTextInput("금요일까지 제안서 초안을 보내겠습니다.")
            awaitLocalSave()
            composeRule.onNodeWithTag("source_review").performClick(); awaitLocalSave()
            scrollSource("source_action_input")
            composeRule.onNodeWithTag("source_action_input").performTextInput("제안서 초안 보내기")
            scrollSource("source_add_candidate"); composeRule.onNodeWithTag("source_add_candidate").performClick(); awaitLocalSave()
            val candidate = owner.sourceReview.state.value.session!!.review!!.actionCandidates.single()
            val acceptTag = "source_accept_${candidate.id}"
            scrollSource(acceptTag); composeRule.onNodeWithTag(acceptTag).performClick(); awaitLocalSave()
            scrollSource("source_confirm"); composeRule.onNodeWithTag("source_confirm").performClick(); awaitLocalSave()
            composeRule.onNodeWithTag("source_publish").performClick(); awaitLocalSave()
            scrollSource("source_published")
            composeRule.onNodeWithText(context.getString(R.string.source_review_view_in_quests)).performClick()
            val quest = owner.store.state.value.quests.single { it.userCreated }
            composeRule.onNodeWithText(quest.title).assertIsDisplayed()
            scenario.recreate()
            composeRule.onNodeWithText(quest.title).assertIsDisplayed()
            capture("06-hud-phone-compact")
            composeRule.onNodeWithContentDescription("Expand quest rail").performClick()
            composeRule.onNodeWithTag("quest_complete_${quest.id}").performScrollTo().performClick(); awaitLocalSave()
            composeRule.runOnIdle { assertTrue(owner.store.state.value.quests.single { it.userCreated }.completed) }
            capture("07-hud-phone-completed")
            composeRule.onNodeWithContentDescription("Collapse quest rail").performClick()
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            composeRule.waitUntil(15_000) {
                val bounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
                bounds.width > bounds.height
            }
            val button = composeRule.onNodeWithTag("open_source_review").fetchSemanticsNode().boundsInRoot
            val schedule = composeRule.onNodeWithTag("hud_schedule_panel").fetchSemanticsNode().boundsInRoot
            assertFalse("Source CTA must not cover the schedule panel", button.overlaps(schedule))
            capture("08-hud-phone-landscape")
        }
        // A finished Activity is a new owner even while the instrumentation process stays alive.
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val fresh = ViewModelProvider(activity)[QuestHudViewModel::class.java]
                assertNotNull(fresh.sourceReview.state.value.session)
                assertTrue(fresh.store.state.value.quests.single { it.userCreated }.completed)
            }
        }
        localMutation { it.deleteAllLocal() }
    }

    @Test fun hudAddsTaskAndOpensReaderDirectly() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeFalse("XR full-space launch requires its separate launcher/UAT",
            context.packageManager.hasSystemFeature("android.software.xr.immersive") ||
                context.packageManager.hasSystemFeature("android.software.xr.api.spatial"))
        requirePersistenceTestEmulator()
        awaitLocalSave(); localMutation { it.deleteAllLocal() }
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.onNodeWithTag("hud_add_task").performClick()
            composeRule.onNodeWithTag("hud_add_task_save").assertIsNotEnabled()
            composeRule.onNodeWithTag("hud_add_task_input").performTextInput("우유 사기")
            composeRule.onNodeWithTag("hud_add_task_save").performClick(); awaitLocalSave()
            composeRule.onNodeWithTag("hud_add_task_panel").assertDoesNotExist()
            composeRule.onNodeWithText("우유 사기").assertIsDisplayed()
            composeRule.onNodeWithTag("hud_open_reader").performClick()
            composeRule.onNodeWithText(context.getString(R.string.reader_back_to_quests)).performClick()
            composeRule.onNodeWithText("우유 사기").assertIsDisplayed()
        }
        localMutation { it.deleteAllLocal() }
    }

    private fun scrollSource(tag: String) {
        composeRule.onNodeWithTag("source_content").performScrollToNode(hasTestTag(tag))
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        val path = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?: InstrumentationRegistry.getInstrumentation().targetContext.filesDir.path
        val folder = File(path, "review-screens").also { it.mkdirs() }
        File(folder, "$name.png").outputStream().use {
            composeRule.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
