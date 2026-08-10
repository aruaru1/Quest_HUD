package com.aruaru.questhud.state

import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.SyncStatus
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

    private class FakeGateway : WorkspaceQuestGateway {
        override suspend fun fetchQuests(accessToken: String): List<Quest> =
            listOf(Quest("remote", "Remote task", "Now", QuestSource.TASKS))

        override suspend fun completeQuest(accessToken: String, quest: Quest) = Unit
    }
}
