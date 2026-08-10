package com.aruaru.questhud.data

import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource

interface WorkspaceQuestGateway {
    suspend fun fetchQuests(accessToken: String): WorkspaceQuestSyncResult

    suspend fun completeQuest(accessToken: String, quest: Quest)
}

data class WorkspaceQuestSyncResult(
    val quests: List<Quest>,
    val failedSources: Set<QuestSource> = emptySet(),
    val truncatedSources: Set<QuestSource> = emptySet(),
)
