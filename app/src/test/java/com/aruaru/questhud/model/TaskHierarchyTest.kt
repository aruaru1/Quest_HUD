package com.aruaru.questhud.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskHierarchyTest {
    @Test
    fun ordersParentsBeforeChildrenAndUsesSiblingPositions() {
        val result = organizeTaskHierarchy(
            listOf(
                task("child-b", parent = "parent", position = "0002"),
                task("root-b", position = "0002"),
                task("grandchild", parent = "child-a", position = "0001"),
                task("parent", position = "0001"),
                task("child-a", parent = "parent", position = "0001"),
            ),
        )

        assertEquals(
            listOf("parent", "child-a", "grandchild", "child-b", "root-b"),
            result.map(Quest::id),
        )
        assertEquals(listOf(0, 1, 2, 1, 0), result.map(Quest::hierarchyDepth))
        assertEquals(listOf(2, 1, 0, 0, 0), result.map(Quest::directSubtaskCount))
    }

    @Test
    fun missingParentKeepsOrphanVisibleAsASubtask() {
        val result = organizeTaskHierarchy(
            listOf(task("orphan", parent = "outside-page", position = "0001")),
        )

        assertEquals(listOf("orphan"), result.map(Quest::id))
        assertEquals(1, result.single().hierarchyDepth)
    }

    @Test
    fun malformedCycleDoesNotDropTasksOrRecurseForever() {
        val result = organizeTaskHierarchy(
            listOf(
                task("a", parent = "b", position = "0001"),
                task("b", parent = "a", position = "0002"),
            ),
        )

        assertEquals(setOf("a", "b"), result.map(Quest::id).toSet())
        assertEquals(2, result.size)
    }

    private fun task(
        id: String,
        parent: String? = null,
        position: String? = null,
    ) = Quest(
        id = id,
        title = id,
        timeLabel = "Any time",
        source = QuestSource.TASKS,
        remoteListId = "list",
        remoteListTitle = "List",
        remoteParentTaskId = parent,
        remotePosition = position,
    )
}
