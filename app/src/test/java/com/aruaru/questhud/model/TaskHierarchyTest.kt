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
    fun splitRebasesVisibleSubtreesAndCountsOnlyDirectActiveChildrenInTheSection() {
        val tasks = organizeTaskHierarchy(listOf(
            task("parent").copy(scheduledEpochDay = 100),
            task("child", parent = "parent").copy(scheduledEpochDay = 101),
            task("grandchild", parent = "child").copy(scheduledEpochDay = 101),
            task("great-grandchild", parent = "grandchild"),
            task("done", parent = "parent").copy(scheduledEpochDay = 100, completed = true),
            task("orphan", parent = "done").copy(scheduledEpochDay = 100),
        ))
        val sections = questSections(tasks, todayEpochDay = 100)
        assertEquals(listOf("parent", "orphan"), sections.today.map(Quest::id))
        assertEquals(listOf(0, 0), sections.today.map(Quest::hierarchyDepth))
        assertEquals(listOf(0, 0), sections.today.map(Quest::directSubtaskCount))
        assertEquals(listOf("child", "grandchild", "great-grandchild"), sections.next.map(Quest::id))
        assertEquals(listOf(0, 1, 2), sections.next.map(Quest::hierarchyDepth))
        assertEquals(listOf(1, 1, 0), sections.next.map(Quest::directSubtaskCount))
        assertEquals("parent", sections.next.first().remoteParentTaskId)
    }

    @Test
    fun sectionUsesTheActualListParentAndPreservesOtherRootOrder() {
        val local = Quest("parent", "Local", "", QuestSource.LOCAL)
        val event = Quest("event", "Event", "", QuestSource.CALENDAR)
        val other = task("parent", position = "0001").copy(remoteListId = "other")
        val parent = task("parent", position = "0002")
        val child = task("child", parent = "parent")
        val quests = listOf(local, parent, event, other, child)
        val section = questSections(quests, todayEpochDay = 100).next
        assertEquals(listOf(local, parent, child, event, other).map(Quest::identity), section.map(Quest::identity))
        assertEquals(listOf(0, 0, 1, 0, 0), section.map(Quest::hierarchyDepth))
        assertEquals(listOf(0, 1, 0, 0, 0), section.map(Quest::directSubtaskCount))

        val noParent = quests - parent
        assertEquals(0, questSections(noParent, 100).next.last().hierarchyDepth)
        val filtered = filterQuestsByTaskList(noParent, "list")
        assertEquals(listOf(local, event, child), questSections(filtered, 100).next)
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
