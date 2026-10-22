package com.aruaru.questhud.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aruaru.questhud.QuestHudApplication
import com.aruaru.questhud.data.GoogleWorkspaceQuestGateway
import kotlinx.coroutines.launch

class QuestHudViewModel(application: Application) : AndroidViewModel(application) {
    val sourceReview = (application as QuestHudApplication).sourceReview
    val store = QuestHudStore(viewModelScope, GoogleWorkspaceQuestGateway()).also { store ->
        store.replaceLocalQuests(sourceReview.localQuests.value)
        store.completeLocal = { sourceReview.completeLocal(it) }
    }

    init {
        viewModelScope.launch {
            var previous = sourceReview.localQuests.value
            sourceReview.localQuests.collect { quests ->
                store.replaceLocalQuests(quests)
                quests.firstOrNull { quest -> quest.completed && previous.any { it.id == quest.id && !it.completed } }
                    ?.let { store.rewardLocal(com.aruaru.questhud.model.QuestIdentity(it.source, it.id)) }
                previous = quests
            }
        }
    }
}
