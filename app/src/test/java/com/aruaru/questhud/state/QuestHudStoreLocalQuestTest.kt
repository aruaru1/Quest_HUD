package com.aruaru.questhud.state

import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.ApprovedActionExport
import com.aruaru.questhud.conversation.CandidateTarget
import com.aruaru.questhud.conversation.Speaker
import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.ui.UiText
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class QuestHudStoreLocalQuestTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun newestUserQuestPrecedesDemoAndOlderQuestsAfterSync() {
        val store = QuestHudStore(scope, FakeGateway())
        repeat(4) { index -> store.addLocalQuests("old-$index", listOf(action(text = "Old $index"))) }
        store.addLocalQuests("latest", listOf(action(text = "Newest")))
        assertEquals("Newest", store.state.value.quests.first().title)
        assertTrue(store.state.value.quests.take(3).all { it.userCreated })
        store.sync("token")
        assertEquals("Newest", store.state.value.quests.first().title)
    }

    @Test
    fun repeatedRegistrationKeepsOriginalTitleAndCompletion() {
        val store = QuestHudStore(scope, FakeGateway())
        val action = action()

        assertEquals(1, store.addLocalQuests("session", listOf(action)))
        val quest = store.state.value.quests.single { it.userCreated }
        store.complete(quest.identity)

        assertEquals(0, store.addLocalQuests("session", listOf(action.copy(text = "Changed"))))
        val retained = store.state.value.quests.single { it.userCreated }
        assertEquals(action.text, retained.title)
        assertTrue(retained.completed)
    }

    @Test
    fun sameCandidateInDifferentSessionsCreatesDistinctQuests() {
        val store = QuestHudStore(scope, FakeGateway())

        assertEquals(1, store.addLocalQuests("first", listOf(action())))
        assertEquals(1, store.addLocalQuests("second", listOf(action())))

        assertEquals(2, store.state.value.quests.filter { it.userCreated }.map { it.identity }.distinct().size)
    }

    @Test
    fun sessionAndCandidateBoundariesHaveDistinctStableIds() {
        val first = QuestHudStore(scope, FakeGateway())
        val second = QuestHudStore(scope, FakeGateway())
        first.addLocalQuests("a", listOf(action(id = "bc")))
        second.addLocalQuests("a", listOf(action(id = "bc")))
        val original = first.state.value.quests.single { it.userCreated }.identity
        assertEquals(original, second.state.value.quests.single { it.userCreated }.identity)

        first.addLocalQuests("ab", listOf(action(id = "c")))

        assertNotEquals(original, first.state.value.quests.first().identity)
    }

    @Test
    fun newQuestsAreLocalEphemeralAndScheduledToday() {
        val store = QuestHudStore(scope, FakeGateway())
        val before = LocalDate.now().toEpochDay()

        store.addLocalQuests("session", listOf(action(text = "x".repeat(200))))

        val quest = store.state.value.quests.single { it.userCreated }
        assertEquals(QuestSource.LOCAL, quest.source)
        assertTrue(quest.scheduledEpochDay == before || quest.scheduledEpochDay == LocalDate.now().toEpochDay())
        assertEquals("기기 저장 · 앱 종료 후 유지", quest.timeLabel)
        assertFalse(quest.completed)
        assertEquals(200, quest.title.length)
        assertTrue(QuestHudStore(scope, FakeGateway()).state.value.quests.none { it.userCreated })
    }

    @Test
    fun mixedRegistrationReturnsOnlyNewCount() {
        val store = QuestHudStore(scope, FakeGateway())
        store.addLocalQuests("session", listOf(action()))

        assertEquals(1, store.addLocalQuests("session", listOf(action(), action(id = "new"))))
        assertEquals(2, store.state.value.quests.count { it.userCreated })
        assertEquals(0, store.addLocalQuests("session", emptyList()))
    }

    @Test
    fun successfulAndEmptyRefreshRetainUserQuestsAndRemoveDemo() {
        val gateway = FakeGateway()
        val store = QuestHudStore(scope, gateway)
        store.addLocalQuests("session", listOf(action()))
        val local = store.state.value.quests.single { it.userCreated }

        store.sync("token")

        assertEquals(setOf("remote", local.id), store.state.value.quests.map { it.id }.toSet())
        gateway.result = WorkspaceQuestSyncResult(emptyList())
        store.sync("token")
        assertEquals(listOf(local), store.state.value.quests)
        assertEquals(SyncStatus.CONNECTED, store.state.value.syncStatus)
        assertEquals(UiText.of(R.string.sync_connected_empty), store.state.value.syncMessage)
    }

    @Test
    fun firstAndSubsequentPartialRefreshKeepUserQuests() {
        val gateway = FakeGateway(
            result = WorkspaceQuestSyncResult(emptyList(), failedSources = setOf(QuestSource.TASKS)),
        )
        val store = QuestHudStore(scope, gateway)
        store.addLocalQuests("session", listOf(action()))
        val local = store.state.value.quests.single { it.userCreated }

        store.sync("token")
        assertEquals(listOf(local), store.state.value.quests)
        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)

        gateway.result = WorkspaceQuestSyncResult(listOf(remoteQuest()))
        store.sync("token")
        gateway.result = WorkspaceQuestSyncResult(emptyList(), failedTaskListIds = setOf("work"))
        store.sync("token")

        assertEquals(setOf("remote", local.id), store.state.value.quests.map { it.id }.toSet())
        assertEquals(SyncStatus.PARTIAL, store.state.value.syncStatus)
    }

    @Test
    fun questCreatedAndCompletedWhileSyncPendingSurvivesLateAndLaterRefresh() {
        val fetch = CompletableDeferred<WorkspaceQuestSyncResult>()
        val gateway = FakeGateway(fetch = fetch)
        val store = QuestHudStore(scope, gateway)
        store.sync("token")
        store.addLocalQuests("session", listOf(action()))
        val local = store.state.value.quests.single { it.userCreated }
        store.complete(local.identity)

        fetch.complete(WorkspaceQuestSyncResult(emptyList()))

        assertTrue(store.state.value.quests.single().completed)
        assertEquals(local.identity, store.state.value.rewardQuest?.identity)
        gateway.fetch = null
        store.sync("token")
        assertTrue(store.state.value.quests.single { it.userCreated }.completed)
        assertEquals(0, gateway.completionAttempts)
    }

    @Test
    fun invalidBatchNeverMutatesVisibleOrRetainedQuests() {
        val valid = action()
        val invalidBatches = listOf(
            listOf(valid, action(id = " ")),
            listOf(valid, valid.copy(text = "duplicate")),
            listOf(valid, action(id = "bad", target = CandidateTarget.TASKS)),
            listOf(valid, action(id = "bad", target = CandidateTarget.CALENDAR)),
            listOf(valid, action(id = "bad", text = " ")),
            listOf(valid, action(id = "bad", text = "x".repeat(201))),
            listOf(valid, action(id = "bad", evidence = emptyList())),
            listOf(valid, action(id = "bad", evidence = listOf(" "))),
            listOf(valid, action(id = "bad", evidence = listOf("one", "one"))),
        )
        invalidBatches.forEach { actions ->
            val store = QuestHudStore(scope, FakeGateway())
            store.addLocalQuests("existing", listOf(action()))
            val before = store.state.value
            expectInvalid { store.addLocalQuests("session", actions) }
            assertEquals(before, store.state.value)
            assertEquals(1, store.addLocalQuests("session", listOf(valid)))
            store.sync("token")
            assertEquals(2, store.state.value.quests.count { it.userCreated })
        }
    }

    @Test
    fun blankSessionNeverMutatesQuests() {
        val store = QuestHudStore(scope, FakeGateway())
        val before = store.state.value

        expectInvalid { store.addLocalQuests(" ", listOf(action())) }
        expectInvalid { store.addLocalQuests("", emptyList()) }

        assertEquals(before, store.state.value)
    }

    private fun expectInvalid(block: () -> Unit) {
        try {
            block()
            fail("Expected an invalid local quest batch to be rejected")
        } catch (_: IllegalArgumentException) {
            // The entire batch must fail before either state collection changes.
        }
    }

    private fun action(
        id: String = "candidate",
        text: String = "Review the plan",
        target: CandidateTarget = CandidateTarget.QUEST,
        evidence: List<String> = listOf("utterance"),
    ) = ApprovedActionExport(
        candidateId = id,
        text = text,
        target = target,
        assignee = Speaker.SELF,
        dueAt = null,
        evidenceUtteranceIds = evidence,
    )

    private class FakeGateway(
        var result: WorkspaceQuestSyncResult = WorkspaceQuestSyncResult(listOf(remoteQuest())),
        var fetch: CompletableDeferred<WorkspaceQuestSyncResult>? = null,
    ) : WorkspaceQuestGateway {
        var completionAttempts = 0

        override suspend fun fetchQuests(accessToken: String): WorkspaceQuestSyncResult =
            fetch?.await() ?: result

        override suspend fun completeQuest(accessToken: String, quest: Quest) {
            completionAttempts++
        }
    }

    private companion object {
        fun remoteQuest() = Quest(
            id = "remote",
            title = "Remote task",
            timeLabel = "Now",
            source = QuestSource.TASKS,
            remoteListId = "work",
        )
    }
}
