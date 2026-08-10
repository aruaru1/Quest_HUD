package com.aruaru.questhud.state

import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.TaskListFilterOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class QuestHudStoreTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun completeMarksQuestAndCreatesReward() {
        val store = QuestHudStore(scope, FakeGateway())
        val quest = store.state.value.quests.first()

        store.complete(quest.id)

        assertEquals(true, store.state.value.quests.first { it.id == quest.id }.completed)
        assertEquals(quest.id, store.state.value.rewardQuest?.id)
    }

    @Test
    fun syncReplacesDemoItems() {
        val store = QuestHudStore(scope, FakeGateway())

        store.sync("token")

        assertEquals(SyncStatus.CONNECTED, store.state.value.syncStatus)
        assertNotNull(store.state.value.quests.singleOrNull { it.id == "remote" })
    }

    @Test
    fun partialRefreshReplacesSuccessfulSourceAndRetainsFailedSource() {
        val gateway = FakeGateway(
            WorkspaceQuestSyncResult(
                quests = listOf(
                    Quest("calendar-old", "Old calendar", "Now", QuestSource.CALENDAR),
                    Quest("task-old", "Old task", "Now", QuestSource.TASKS),
                ),
            ),
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        gateway.result = WorkspaceQuestSyncResult(
            quests = listOf(Quest("calendar-new", "New calendar", "Now", QuestSource.CALENDAR)),
            failedSources = setOf(QuestSource.TASKS),
        )

        store.sync("token")

        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)
        assertEquals("Partial · Tasks unavailable", store.state.value.syncMessage)
        assertEquals(
            setOf("calendar-new", "task-old"),
            store.state.value.quests.map(Quest::id).toSet(),
        )
    }

    @Test
    fun firstPartialSyncDoesNotMixDemoItemsIntoLiveData() {
        val gateway = FakeGateway(
            WorkspaceQuestSyncResult(
                quests = emptyList(),
                failedSources = setOf(QuestSource.CALENDAR),
            ),
        )
        val store = QuestHudStore(scope, gateway)

        store.sync("token")

        assertEquals(emptyList<Quest>(), store.state.value.quests)
        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)
    }

    @Test
    fun truncatedSourceUsesPartialStatus() {
        val gateway = FakeGateway(
            WorkspaceQuestSyncResult(
                quests = listOf(Quest("remote", "Remote task", "Now", QuestSource.TASKS)),
                truncatedSources = setOf(QuestSource.TASKS),
            ),
        )
        val store = QuestHudStore(scope, gateway)

        store.sync("token")

        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)
        assertEquals("Partial · Tasks limited", store.state.value.syncMessage)
    }

    @Test
    fun failedTaskListRetainsOnlyThatListsPreviousTasks() {
        val taskLists = listOf(
            TaskListFilterOption("work", "Work"),
            TaskListFilterOption("personal", "Personal"),
        )
        val gateway = FakeGateway(
            WorkspaceQuestSyncResult(
                quests = listOf(
                    task("work-old", "work"),
                    task("personal-old", "personal"),
                ),
                taskLists = taskLists,
            ),
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        gateway.result = WorkspaceQuestSyncResult(
            quests = listOf(task("work-new", "work")),
            failedTaskListIds = setOf("personal"),
            taskLists = taskLists,
        )

        store.sync("token")

        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)
        assertEquals("Partial · 1 task list unavailable", store.state.value.syncMessage)
        assertEquals(
            setOf("work-new", "personal-old"),
            store.state.value.quests.map(Quest::id).toSet(),
        )
        assertEquals(taskLists, store.state.value.taskLists)
    }

    @Test
    fun wholeTasksFailureRetainsPreviouslyLoadedListMetadata() {
        val taskLists = listOf(TaskListFilterOption("empty", "Empty list"))
        val gateway = FakeGateway(
            WorkspaceQuestSyncResult(
                quests = emptyList(),
                taskLists = taskLists,
            ),
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        gateway.result = WorkspaceQuestSyncResult(
            quests = listOf(Quest("calendar", "Calendar", "Now", QuestSource.CALENDAR)),
            failedSources = setOf(QuestSource.TASKS),
        )

        store.sync("token")

        assertEquals(taskLists, store.state.value.taskLists)
    }

    @Test
    fun liveNavigationUpdatesHeadingAndWaypoint() {
        val store = QuestHudStore(scope, FakeGateway())

        store.updateLiveHeading(361)
        store.locationWaitingForFix()
        store.updateLiveWaypoint(
            destination = "Tokyo Station",
            targetBearingDegrees = -30,
            distanceMeters = 238,
            isDemo = false,
        )

        assertEquals(1, store.state.value.direction.degrees)
        assertEquals("N", store.state.value.direction.heading)
        assertEquals(true, store.state.value.direction.liveHeading)
        assertEquals(330, store.state.value.direction.targetBearingDegrees)
        assertEquals(238, store.state.value.direction.distanceMeters)
        assertEquals("Tokyo Station", store.state.value.direction.destination)
        assertEquals("Navigating to Tokyo Station", store.state.value.navigationMessage)
        assertEquals(NavigationStatus.LIVE, store.state.value.navigationStatus)
    }

    @Test
    fun previousWaypointCannotOverwriteTargetResolution() {
        val store = QuestHudStore(scope, FakeGateway())

        store.targetResolutionStarted("quest-1", "Tokyo Station")
        store.updateLiveWaypoint("Demo waypoint", 330, 240, isDemo = true)

        assertEquals(NavigationStatus.RESOLVING_TARGET, store.state.value.navigationStatus)
        assertEquals("Resolving Tokyo Station", store.state.value.navigationMessage)
        assertEquals("quest-1", store.state.value.activeNavigationQuestId)
    }

    @Test
    fun cancellingNavigationRestoresDemoTarget() {
        val store = QuestHudStore(scope, FakeGateway())
        store.targetResolutionStarted("quest-1", "Tokyo Station")
        store.locationWaitingForFix()
        store.updateLiveWaypoint("Tokyo Station", 90, 850, isDemo = false)

        store.navigationCancelled()

        assertEquals(null, store.state.value.activeNavigationQuestId)
        assertEquals("Demo waypoint", store.state.value.direction.destination)
        assertEquals(240, store.state.value.direction.distanceMeters)
        assertEquals(NavigationStatus.DEMO, store.state.value.navigationStatus)
    }

    private class FakeGateway(
        var result: WorkspaceQuestSyncResult = WorkspaceQuestSyncResult(
            listOf(Quest("remote", "Remote task", "Now", QuestSource.TASKS)),
        ),
    ) : WorkspaceQuestGateway {
        override suspend fun fetchQuests(accessToken: String): WorkspaceQuestSyncResult = result

        override suspend fun completeQuest(accessToken: String, quest: Quest) = Unit
    }

    private fun task(id: String, listId: String) = Quest(
        id = id,
        title = id,
        timeLabel = "Now",
        source = QuestSource.TASKS,
        remoteListId = listId,
        remoteListTitle = listId,
    )
}
