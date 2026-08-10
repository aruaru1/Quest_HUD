package com.aruaru.questhud.state

import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.demoQuests
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestHudState
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class QuestHudStore(
    private val scope: CoroutineScope,
    private val gateway: WorkspaceQuestGateway,
) {
    private val mutableState = MutableStateFlow(QuestHudState(quests = demoQuests()))
    val state: StateFlow<QuestHudState> = mutableState.asStateFlow()

    private var accessToken: String? = null

    fun authorizationStarted() {
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.CONNECTING,
            syncMessage = "Waiting for Google authorization",
        )
    }

    fun authorizationFailed(message: String) {
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.ERROR,
            syncMessage = message,
        )
    }

    fun sync(accessToken: String) {
        this.accessToken = accessToken
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.CONNECTING,
            syncMessage = "Loading Calendar and Tasks",
        )
        scope.launch {
            runCatching { gateway.fetchQuests(accessToken) }
                .onSuccess { quests ->
                    mutableState.value = mutableState.value.copy(
                        quests = quests.ifEmpty { demoQuests() },
                        syncStatus = SyncStatus.CONNECTED,
                        syncMessage = if (quests.isEmpty()) "Connected · no upcoming items" else "Google Workspace connected",
                    )
                }
                .onFailure { error -> authorizationFailed(error.message ?: "Google sync failed") }
        }
    }

    fun complete(questId: String) {
        val quest = mutableState.value.quests.firstOrNull { it.id == questId } ?: return
        if (quest.completed) return
        mutableState.value = mutableState.value.copy(
            quests = mutableState.value.quests.map { item ->
                if (item.id == questId) item.copy(completed = true) else item
            },
            rewardQuest = quest,
        )

        val token = accessToken
        if (token != null && quest.source == QuestSource.TASKS) {
            scope.launch {
                runCatching { gateway.completeQuest(token, quest) }
                    .onFailure { error ->
                        mutableState.value = mutableState.value.copy(
                            syncStatus = SyncStatus.ERROR,
                            syncMessage = error.message ?: "Task completion sync failed",
                        )
                    }
            }
        }
    }

    fun consumeReward() {
        mutableState.value = mutableState.value.copy(rewardQuest = null)
    }
}
