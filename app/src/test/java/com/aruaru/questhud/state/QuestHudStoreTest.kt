package com.aruaru.questhud.state

import com.aruaru.questhud.R
import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.TaskListFilterOption
import com.aruaru.questhud.model.TaskLoadStatus
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.ui.UiText
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestHudStoreTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun localQuestCompletesImmediatelyAndCreatesReward() {
        val store = QuestHudStore(scope, FakeGateway())
        val quest = store.state.value.quests.first { it.source == QuestSource.LOCAL }

        store.complete(quest.identity)

        val completed = store.state.value.quests.first { it.id == quest.id }
        assertTrue(completed.completed)
        assertEquals(false, completed.completionPending)
        assertNull(completed.completionError)
        assertEquals(quest.id, store.state.value.rewardQuest?.id)
    }

    @Test
    fun sampleTasksStayLocalDuringAndAfterFailedFirstFetch() {
        val fetch = CompletableDeferred<WorkspaceQuestSyncResult>()
        val gateway = FakeGateway(fetch = fetch)
        val store = QuestHudStore(scope, gateway)
        val samples = store.state.value.quests.filter { it.source == QuestSource.TASKS }
        store.sync("token")
        assertEquals(TaskLoadStatus.LOADING, store.state.value.taskStatusForList(null))
        store.complete(samples.first().identity)
        assertTrue(store.state.value.quests.first { it.identity == samples.first().identity }.completed)
        fetch.completeExceptionally(IOException("offline"))
        store.complete(samples.last().identity)
        assertTrue(store.state.value.quests.first { it.identity == samples.last().identity }.completed)
        assertEquals(samples.last().identity, store.state.value.rewardQuest?.identity)
        assertEquals(0, gateway.completionAttempts)
        assertEquals(TaskLoadStatus.UNAVAILABLE, store.state.value.taskStatusForList(null))
    }

    @Test
    fun taskAvailabilityReflectsTheSelectedListAndIgnoresCalendarProblems() {
        val gateway = FakeGateway(WorkspaceQuestSyncResult(emptyList(), failedTaskListIds = setOf("work")))
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        assertEquals(TaskLoadStatus.UNAVAILABLE, store.state.value.taskStatusForList(null))
        assertEquals(TaskLoadStatus.UNAVAILABLE, store.state.value.taskStatusForList("work"))
        assertEquals(TaskLoadStatus.AVAILABLE, store.state.value.taskStatusForList("home"))

        gateway.result = WorkspaceQuestSyncResult(emptyList(), failedSources = setOf(QuestSource.TASKS))
        store.sync("token")
        assertEquals(TaskLoadStatus.UNAVAILABLE, store.state.value.taskStatusForList("home"))
        gateway.result = WorkspaceQuestSyncResult(emptyList(), truncatedSources = setOf(QuestSource.TASKS))
        store.sync("token")
        assertEquals(TaskLoadStatus.LIMITED, store.state.value.taskStatusForList(null))
        assertEquals(TaskLoadStatus.LIMITED, store.state.value.taskStatusForList("work"))
        gateway.result = WorkspaceQuestSyncResult(emptyList(), failedSources = setOf(QuestSource.CALENDAR))
        store.sync("token")
        assertEquals(TaskLoadStatus.AVAILABLE, store.state.value.taskStatusForList(null))
        gateway.result = WorkspaceQuestSyncResult(emptyList(), truncatedSources = setOf(QuestSource.CALENDAR))
        store.sync("token")
        assertEquals(TaskLoadStatus.AVAILABLE, store.state.value.taskStatusForList("work"))
    }

    @Test
    fun remoteTaskCompletionStaysPendingUntilPatchSucceeds() {
        val completion = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = completion,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")

        store.complete(taskIdentity("remote-task", "work"))

        val pending = store.state.value.quests.single()
        assertEquals(false, pending.completed)
        assertTrue(pending.completionPending)
        assertNull(pending.completionError)
        assertNull(store.state.value.rewardQuest)

        completion.complete(Unit)

        val completed = store.state.value.quests.single()
        assertTrue(completed.completed)
        assertEquals(false, completed.completionPending)
        assertNull(completed.completionError)
        assertEquals("remote-task", store.state.value.rewardQuest?.id)
        assertEquals(1, gateway.completionAttempts)
    }

    @Test
    fun remoteTaskCompletionFailureRollsBackWithoutReward() {
        val completion = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = completion,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))

        completion.completeExceptionally(IOException("PATCH failed"))

        val failed = store.state.value.quests.single()
        assertEquals(false, failed.completed)
        assertEquals(false, failed.completionPending)
        assertEquals("PATCH failed", failed.completionError)
        assertNull(store.state.value.rewardQuest)
        assertEquals(SyncStatus.ERROR, store.state.value.syncStatus)
        assertEquals(UiText.Raw("PATCH failed"), store.state.value.syncMessage)
    }

    @Test
    fun failedRemoteTaskCompletionCanBeRetried() {
        val firstAttempt = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = firstAttempt,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))
        firstAttempt.completeExceptionally(IOException("Temporary failure"))

        val retry = CompletableDeferred<Unit>()
        gateway.completion = retry
        store.complete(taskIdentity("remote-task", "work"))

        val pendingRetry = store.state.value.quests.single()
        assertTrue(pendingRetry.completionPending)
        assertNull(pendingRetry.completionError)
        retry.complete(Unit)

        val completed = store.state.value.quests.single()
        assertTrue(completed.completed)
        assertEquals(false, completed.completionPending)
        assertNull(completed.completionError)
        assertEquals("remote-task", store.state.value.rewardQuest?.id)
        assertEquals(2, gateway.completionAttempts)
        assertEquals(SyncStatus.CONNECTED, store.state.value.syncStatus)
        assertEquals(UiText.of(R.string.sync_connected), store.state.value.syncMessage)
    }

    @Test
    fun duplicateTaskIdsCompleteOnlyTheMatchingListIdentity() {
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(
                listOf(
                    task("shared-id", "work"),
                    task("shared-id", "personal"),
                ),
            ),
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")

        store.complete(taskIdentity("shared-id", "personal"))

        val questsByList = store.state.value.quests.associateBy(Quest::remoteListId)
        assertEquals(false, questsByList.getValue("work").completed)
        assertTrue(questsByList.getValue("personal").completed)
        assertEquals("personal", store.state.value.rewardQuest?.remoteListId)
        assertEquals("personal", gateway.completedQuest?.remoteListId)
    }

    @Test
    fun freshSyncShowsReopenedTaskAndForgetsEarlierCompletion() {
        val task = task("reopened", "work")
        val gateway = FakeGateway(WorkspaceQuestSyncResult(listOf(task)))
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(task.identity)
        assertTrue(store.state.value.quests.single().completed)

        gateway.result = WorkspaceQuestSyncResult(listOf(task.copy(title = "Open again")),
            failedTaskListIds = setOf("home"))
        store.sync("token")
        assertEquals(task.copy(title = "Open again"), store.state.value.quests.single())
        gateway.result = WorkspaceQuestSyncResult(emptyList(), truncatedSources = setOf(QuestSource.TASKS))
        store.sync("token")
        assertTrue(store.state.value.quests.isEmpty())
    }

    @Test
    fun freshReadClearsOnlyFailuresFromSuccessfulListsEvenForMissingTasks() {
        val work = task("shared", "work")
        val home = task("shared", "home")
        val gateway = FakeGateway(WorkspaceQuestSyncResult(listOf(work, home)))
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        for (item in listOf(work, home)) {
            gateway.completion = CompletableDeferred<Unit>().also {
                it.completeExceptionally(IOException("Failed ${item.remoteListId}"))
            }
            store.complete(item.identity)
        }
        gateway.result = WorkspaceQuestSyncResult(listOf(home), failedTaskListIds = setOf("work"))
        store.sync("token")
        assertEquals(home, store.state.value.quests.first { it.identity == home.identity })
        assertEquals("Failed work", store.state.value.quests.first { it.identity == work.identity }.completionError)
        assertEquals(SyncStatus.ERROR, store.state.value.syncStatus)
        assertEquals(UiText.Raw("Failed work"), store.state.value.syncMessage)

        gateway.result = WorkspaceQuestSyncResult(emptyList())
        store.sync("token")
        assertTrue(store.state.value.quests.isEmpty())
        assertEquals(SyncStatus.CONNECTED, store.state.value.syncStatus)
        assertEquals(UiText.of(R.string.sync_connected_empty), store.state.value.syncMessage)
    }

    @Test
    fun failedAndLimitedReadsKeepCompletedAndFailedOverlaysUntilFreshSuccess() {
        val done = task("done", "work")
        val failed = task("failed", "work")
        val tasks = listOf(done, failed)
        val gateway = FakeGateway(WorkspaceQuestSyncResult(tasks))
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(done.identity)
        gateway.completion = CompletableDeferred<Unit>().also { it.completeExceptionally(IOException("retry")) }
        store.complete(failed.identity)
        for (partial in listOf(
            WorkspaceQuestSyncResult(emptyList(), failedSources = setOf(QuestSource.TASKS)),
            WorkspaceQuestSyncResult(emptyList(), failedTaskListIds = setOf("work")),
            WorkspaceQuestSyncResult(tasks, truncatedSources = setOf(QuestSource.TASKS)),
            WorkspaceQuestSyncResult(emptyList(), truncatedSources = setOf(QuestSource.TASKS)),
        )) {
            gateway.result = partial
            store.sync("token")
            assertTrue(store.state.value.quests.single { it.identity == done.identity }.completed)
            assertEquals("retry", store.state.value.quests.single { it.identity == failed.identity }.completionError)
            assertEquals(SyncStatus.ERROR, store.state.value.syncStatus)
        }
        gateway.result = WorkspaceQuestSyncResult(tasks, failedSources = setOf(QuestSource.CALENDAR))
        store.sync("token")
        assertEquals(tasks, store.state.value.quests)
        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)
    }

    @Test
    fun staleSyncStartedBeforePatchCannotResurrectCompletedTask() {
        val patch = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = patch,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))

        val staleSync = CompletableDeferred<WorkspaceQuestSyncResult>()
        gateway.fetch = staleSync
        store.sync("token")
        patch.complete(Unit)
        staleSync.complete(WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))))

        val completed = store.state.value.quests.single()
        assertTrue(completed.completed)
        assertEquals(false, completed.completionPending)
        assertNull(completed.completionError)
        assertEquals("remote-task", store.state.value.rewardQuest?.id)
    }

    @Test
    fun staleSyncCannotErasePatchFailureThatHappenedAfterSyncStarted() {
        val patch = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = patch,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))

        val staleSync = CompletableDeferred<WorkspaceQuestSyncResult>()
        gateway.fetch = staleSync
        store.sync("token")
        patch.completeExceptionally(IOException("PATCH failed"))
        staleSync.complete(WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))))

        val failed = store.state.value.quests.single()
        assertEquals(false, failed.completed)
        assertEquals(false, failed.completionPending)
        assertEquals("PATCH failed", failed.completionError)
        assertEquals(SyncStatus.ERROR, store.state.value.syncStatus)
        assertEquals(UiText.Raw("PATCH failed"), store.state.value.syncMessage)
    }

    @Test
    fun syncPreservesPendingTaskThatIsMissingFromResponse() {
        val patch = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = patch,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))

        gateway.result = WorkspaceQuestSyncResult(emptyList())
        store.sync("token")

        val pending = store.state.value.quests.single()
        assertEquals("remote-task", pending.id)
        assertTrue(pending.completionPending)
        assertEquals(false, pending.completed)

        patch.complete(Unit)
        assertTrue(store.state.value.quests.single().completed)
    }

    @Test
    fun cancelledPatchBecomesRetryableFailureWhenStoreScopeIsStillActive() {
        val patch = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = patch,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))

        patch.cancel(CancellationException("cancelled"))

        val failed = store.state.value.quests.single()
        assertFalse(failed.completionPending)
        assertEquals("cancelled", failed.completionError)
        assertEquals(SyncStatus.ERROR, store.state.value.syncStatus)
    }

    @Test
    fun cancelledFetchBecomesRetryableSyncErrorWhenStoreScopeIsStillActive() {
        val fetch = CompletableDeferred<WorkspaceQuestSyncResult>()
        val gateway = FakeGateway(fetch = fetch)
        val store = QuestHudStore(scope, gateway)

        store.sync("token")
        fetch.cancel(CancellationException("cancelled"))

        assertEquals(SyncStatus.ERROR, store.state.value.syncStatus)
        assertEquals(UiText.Raw("cancelled"), store.state.value.syncMessage)
    }

    @Test
    fun blankPatchErrorUsesSafeFallbackMessage() {
        val patch = CompletableDeferred<Unit>()
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(listOf(task("remote-task", "work"))),
            completion = patch,
        )
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.complete(taskIdentity("remote-task", "work"))

        patch.completeExceptionally(IOException("   "))

        val failed = store.state.value.quests.single()
        assertEquals("Task completion sync failed", failed.completionError)
        assertEquals(UiText.of(R.string.sync_completion_failed), store.state.value.syncMessage)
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
        assertEquals(partial(UiText.of(R.string.sync_source_unavailable, UiText.of(R.string.source_tasks))), store.state.value.syncMessage)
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
        assertEquals(partial(UiText.of(R.string.sync_source_limited, UiText.of(R.string.source_tasks))), store.state.value.syncMessage)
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
        assertEquals(partial(UiText.Plural(R.plurals.sync_task_lists_unavailable, 1, listOf(1))), store.state.value.syncMessage)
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
        assertEquals(UiText.of(R.string.nav_navigating, "Tokyo Station"), store.state.value.navigationMessage)
        assertEquals(NavigationStatus.LIVE, store.state.value.navigationStatus)
    }

    @Test
    fun previousWaypointCannotOverwriteTargetResolution() {
        val store = QuestHudStore(scope, FakeGateway())
        val identity = taskIdentity("quest-1", "work")

        store.targetResolutionStarted(identity, "Tokyo Station")
        store.updateLiveWaypoint("Demo waypoint", 330, 240, isDemo = true)

        assertEquals(NavigationStatus.RESOLVING_TARGET, store.state.value.navigationStatus)
        assertEquals(UiText.of(R.string.nav_resolving, "Tokyo Station"), store.state.value.navigationMessage)
        assertEquals(identity, store.state.value.activeNavigationQuestIdentity)
    }

    @Test
    fun navigationIdentityDistinguishesMatchingRawIdsAcrossTaskLists() {
        val store = QuestHudStore(scope, FakeGateway())
        val work = taskIdentity("shared-id", "work")
        val personal = taskIdentity("shared-id", "personal")

        store.targetResolutionStarted(work, "Work location")

        assertEquals(work, store.state.value.activeNavigationQuestIdentity)
        assertFalse(personal == store.state.value.activeNavigationQuestIdentity)
    }

    @Test
    fun cancellingNavigationRestoresDemoTarget() {
        val store = QuestHudStore(scope, FakeGateway())
        store.targetResolutionStarted(taskIdentity("quest-1", "work"), "Tokyo Station")
        store.locationWaitingForFix()
        store.updateLiveWaypoint("Tokyo Station", 90, 850, isDemo = false)

        store.navigationCancelled()

        assertEquals(null, store.state.value.activeNavigationQuestIdentity)
        assertEquals("Demo waypoint", store.state.value.direction.destination)
        assertEquals(240, store.state.value.direction.distanceMeters)
        assertEquals(NavigationStatus.DEMO, store.state.value.navigationStatus)
    }

    private class FakeGateway(
        var result: WorkspaceQuestSyncResult = WorkspaceQuestSyncResult(
            listOf(Quest("remote", "Remote task", "Now", QuestSource.TASKS)),
        ),
        var completion: CompletableDeferred<Unit>? = null,
        var fetch: CompletableDeferred<WorkspaceQuestSyncResult>? = null,
    ) : WorkspaceQuestGateway {
        var completionAttempts: Int = 0
        var completedQuest: Quest? = null

        override suspend fun fetchQuests(accessToken: String): WorkspaceQuestSyncResult =
            fetch?.await() ?: result

        override suspend fun completeQuest(accessToken: String, quest: Quest) {
            completionAttempts += 1
            completedQuest = quest
            completion?.await()
        }
    }

    @Test
    fun headingTicksKeepLocationStatusMessages() {
        val store = QuestHudStore(scope, FakeGateway())

        store.locationPermissionDenied()
        store.updateLiveHeading(90)
        assertEquals(NavigationStatus.DENIED, store.state.value.navigationStatus)
        assertEquals(UiText.of(R.string.nav_location_denied), store.state.value.navigationMessage)

        store.locationPermissionRequested()
        store.updateLiveHeading(91, fromHead = true)
        assertEquals(UiText.of(R.string.nav_waiting_permission), store.state.value.navigationMessage)

        store.targetResolutionStarted(taskIdentity("remote-task", "work"), "Station")
        store.updateLiveHeading(92)
        assertEquals(UiText.of(R.string.nav_resolving, "Station"), store.state.value.navigationMessage)

        store.targetResolutionFailed(UiText.of(R.string.nav_location_unavailable))
        store.updateLiveHeading(93)
        assertEquals(UiText.of(R.string.nav_location_unavailable), store.state.value.navigationMessage)

        store.headingUnavailable()
        store.updateLiveHeading(94)
        assertEquals(UiText.of(R.string.nav_heading_unavailable), store.state.value.navigationMessage)

        store.locationWaitingForFix()
        store.updateLiveHeading(95)
        assertEquals(UiText.of(R.string.nav_live_waiting), store.state.value.navigationMessage)
        assertEquals(95, store.state.value.direction.degrees)
    }

    @Test
    fun headingTickInDemoShowsLiveDemoMessage() {
        val store = QuestHudStore(scope, FakeGateway())
        assertEquals(NavigationStatus.DEMO, store.state.value.navigationStatus)

        store.updateLiveHeading(45)

        assertEquals(UiText.of(R.string.nav_live_demo), store.state.value.navigationMessage)
        assertTrue(store.state.value.direction.liveHeading)
    }

    private fun task(id: String, listId: String) = Quest(
        id = id,
        title = id,
        timeLabel = "Now",
        source = QuestSource.TASKS,
        remoteListId = listId,
        remoteListTitle = listId,
    )

    private fun taskIdentity(id: String, listId: String) = QuestIdentity(
        source = QuestSource.TASKS,
        id = id,
        remoteListId = listId,
    )
}

private fun partial(vararg issues: UiText): UiText = UiText.of(R.string.sync_partial, UiText.Joined(issues.toList()))
