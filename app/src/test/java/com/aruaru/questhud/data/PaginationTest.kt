package com.aruaru.questhud.data

import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.organizeTaskHierarchy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginationTest {
    @Test
    fun collectsEveryPageUntilTokenIsAbsent() {
        val requestedTokens = mutableListOf<String?>()

        val result = collectPaginatedItems(maxItems = 10) { token ->
            requestedTokens += token
            when (token) {
                null -> PaginatedPage(listOf(1, 2), "page-2")
                "page-2" -> PaginatedPage(listOf(3, 4), "page-3")
                else -> PaginatedPage(listOf(5), null)
            }
        }

        assertEquals(listOf(null, "page-2", "page-3"), requestedTokens)
        assertEquals(listOf(1, 2, 3, 4, 5), result.items)
        assertEquals(false, result.truncated)
    }

    @Test
    fun stopsAtSafetyLimitAndReportsTruncation() {
        val result = collectPaginatedItems(maxItems = 4) { token ->
            if (token == null) {
                PaginatedPage(listOf(1, 2, 3), "page-2")
            } else {
                PaginatedPage(listOf(4, 5, 6), "page-3")
            }
        }

        assertEquals(listOf(1, 2, 3, 4), result.items)
        assertEquals(true, result.truncated)
    }

    @Test
    fun repeatedTokenCannotCauseAnInfiniteLoop() {
        var requestCount = 0

        val result = collectPaginatedItems(maxItems = 10) {
            requestCount += 1
            PaginatedPage(listOf(requestCount), "same-token")
        }

        assertEquals(2, requestCount)
        assertEquals(listOf(1, 2), result.items)
        assertEquals(true, result.truncated)
    }

    @Test
    fun fairShareLimitSharesCapacityAcrossGroupsAndKeepsEachGroupTogether() {
        val result = fairShareConcat(
            groups = listOf(
                listOf("work-1", "work-2", "work-3"),
                listOf("personal-1", "personal-2"),
                listOf("empty-later-1"),
            ),
            maxItems = 5,
        )

        assertEquals(
            listOf("work-1", "work-2", "personal-1", "personal-2", "empty-later-1"),
            result,
        )
    }

    @Test
    fun allListsViewNeverNestsASubtaskUnderAnotherListsParent() {
        val work = organizeTaskHierarchy(
            listOf(task("work-parent", "work"), task("work-child", "work", parent = "work-parent")),
        )
        val home = organizeTaskHierarchy(
            listOf(
                task("home-parent", "home"),
                task("home-child", "home", parent = "home-parent"),
                task("home-grandchild", "home", parent = "home-child"),
            ),
        )

        val merged = fairShareConcat(listOf(work, home), maxItems = 10)

        assertEquals(
            listOf("work-parent", "work-child", "home-parent", "home-child", "home-grandchild"),
            merged.map(Quest::id),
        )
        assertSubtasksFollowParentsFromSameList(merged)
        // Capacity cuts keep a prefix of each list, so no subtask loses its parent either.
        assertSubtasksFollowParentsFromSameList(fairShareConcat(listOf(work, home), maxItems = 3))
    }

    private fun assertSubtasksFollowParentsFromSameList(quests: List<Quest>) {
        quests.forEachIndexed { index, quest ->
            if (quest.hierarchyDepth == 0) return@forEachIndexed
            val parent = quests.subList(0, index).last { it.hierarchyDepth == quest.hierarchyDepth - 1 }
            assertTrue(
                "${quest.id} is shown under ${parent.id}",
                parent.remoteListId == quest.remoteListId && parent.id == quest.remoteParentTaskId,
            )
        }
    }

    private fun task(id: String, listId: String, parent: String? = null) = Quest(
        id = id,
        title = id,
        timeLabel = "Any time",
        source = QuestSource.TASKS,
        remoteListId = listId,
        remoteListTitle = listId,
        remoteParentTaskId = parent,
    )
}
