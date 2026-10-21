package com.aruaru.questhud.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import com.aruaru.questhud.data.GoogleWorkspaceQuestGateway

/** Retains in-memory work across Activity recreation, never across process death. */
class QuestHudViewModel : ViewModel() {
    val store = QuestHudStore(viewModelScope, GoogleWorkspaceQuestGateway())
    val sourceReview = SourceReviewWorkspace(store::addLocalQuests)
}
