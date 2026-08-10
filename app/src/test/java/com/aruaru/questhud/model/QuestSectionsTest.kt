package com.aruaru.questhud.model

import org.junit.Assert.assertEquals
import org.junit.Test

class QuestSectionsTest {
    @Test
    fun overdueAndTodayItemsStayInTodayWhileFutureAndUndatedItemsMoveToNext() {
        val quests = listOf(
            quest("overdue", scheduledEpochDay = 99),
            quest("today", scheduledEpochDay = 100),
            quest("future", scheduledEpochDay = 101),
            quest("undated", scheduledEpochDay = null),
            quest("completed", scheduledEpochDay = 100, completed = true),
        )

        val sections = questSections(quests, todayEpochDay = 100)

        assertEquals(listOf("overdue", "today"), sections.today.map(Quest::id))
        assertEquals(listOf("future", "undated"), sections.next.map(Quest::id))
    }

    private fun quest(id: String, scheduledEpochDay: Long?, completed: Boolean = false) = Quest(
        id = id,
        title = id,
        timeLabel = "Now",
        source = QuestSource.LOCAL,
        completed = completed,
        scheduledEpochDay = scheduledEpochDay,
    )
}
