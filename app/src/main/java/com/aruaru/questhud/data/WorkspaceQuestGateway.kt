package com.aruaru.questhud.data

import com.aruaru.questhud.model.Quest

interface WorkspaceQuestGateway {
    suspend fun fetchQuests(accessToken: String): List<Quest>

    suspend fun completeQuest(accessToken: String, quest: Quest)
}
