package com.aruaru.questhud.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskListFilterTest {
    private val quests = listOf(
        Quest("calendar", "Calendar", "Now", QuestSource.CALENDAR),
        Quest(
            "work",
            "Work task",
            "Now",
            QuestSource.TASKS,
            remoteListId = "list-work",
            remoteListTitle = "Work",
        ),
        Quest(
            "personal",
            "Personal task",
            "Now",
            QuestSource.TASKS,
            remoteListId = "list-personal",
            remoteListTitle = "Personal",
        ),
    )

    @Test
    fun optionsAreDistinctAndPreserveTaskListOrder() {
        assertEquals(
            listOf(
                TaskListFilterOption("list-work", "Work"),
                TaskListFilterOption("list-personal", "Personal"),
            ),
            taskListFilterOptions(quests + quests[1]),
        )
    }

    @Test
    fun filterOnlyHidesTasksFromOtherLists() {
        assertEquals(
            listOf("calendar", "personal"),
            filterQuestsByTaskList(quests, "list-personal").map(Quest::id),
        )
    }

    @Test
    fun filterCyclesThroughAllAndEachList() {
        val options = taskListFilterOptions(quests)

        assertEquals("list-work", nextTaskListFilter(null, options))
        assertEquals("list-personal", nextTaskListFilter("list-work", options))
        assertEquals(null, nextTaskListFilter("list-personal", options))
        assertEquals(null, nextTaskListFilter("missing", options))
    }
}
