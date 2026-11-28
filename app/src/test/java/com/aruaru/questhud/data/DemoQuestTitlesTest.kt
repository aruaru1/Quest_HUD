package com.aruaru.questhud.data

import com.aruaru.questhud.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DemoQuestTitlesTest {
    @Test
    fun everyBundledSampleQuestHasALocalizedTitle() {
        demoQuests().forEach { quest ->
            val title = demoQuestTitleRes(quest)
            assert(title != null) { "Missing localized title for ${quest.id}" }
        }
        assertEquals(R.string.demo_quest_1, demoQuestTitleRes(demoQuests().first { it.id == "demo-1" }))
    }

    @Test
    fun realQuestsReusingADemoIdKeepTheirTitle() {
        val sample = demoQuests().first { it.id == "demo-2" }
        assertNull(demoQuestTitleRes(sample.copy(title = "Pay rent")))
        assertNull(demoQuestTitleRes(sample.copy(userCreated = true)))
    }

    @Test
    fun onlyBundledTaskListsAreLocalized() {
        assertEquals(R.string.demo_list_work, demoTaskListTitleRes("demo-work", "Work"))
        assertEquals(R.string.demo_list_personal, demoTaskListTitleRes("demo-personal", "Personal"))
        assertNull(demoTaskListTitleRes("demo-work", "Errands"))
        assertNull(demoTaskListTitleRes(null, "Work"))
    }
}
