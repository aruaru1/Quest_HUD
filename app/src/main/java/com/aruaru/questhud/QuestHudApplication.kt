package com.aruaru.questhud

import android.app.Application
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import com.aruaru.questhud.data.AtomicLocalWorkspaceStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class QuestHudApplication : Application() {
    // Process lifetime: accepted saves survive Activity finish; no Activity or microphone retained.
    val sourceReview by lazy {
        SourceReviewWorkspace(AtomicLocalWorkspaceStorage(this), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
}
