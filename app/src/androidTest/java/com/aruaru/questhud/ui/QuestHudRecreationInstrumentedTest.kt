package com.aruaru.questhud.ui

import androidx.lifecycle.ViewModelProvider
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import com.aruaru.questhud.state.QuestHudViewModel
import org.junit.Assert.*
import org.junit.Test

class QuestHudRecreationInstrumentedTest {
    // Use the same Android ViewModel owner in a 2D host. XR full-space activities require
    // a platform source activity and cannot be launched from instrumentation's null source.
    @Test fun viewModelOwnerRecreationRetainsReviewAndPublishedLocalQuest() {
        requirePersistenceTestEmulator()
        awaitLocalSave(); localMutation { it.deleteAllLocal() }
        localMutation { it.input("테스트 메모에서 할 일 만들기") }
        localMutation { it.reviewText() }
        val sessionId = localWorkspace().state.value.session!!.id
        localMutation { it.addAction("테스트 할 일", it.state.value.session!!.utterances.single().id) }
        localMutation { it.decide(it.state.value.session!!.review!!.actionCandidates.single().id, true) }
        localMutation { it.requestConfirmation() }; localMutation { it.publishConfirmed() }
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { activity ->
                val owner = ViewModelProvider(activity)[QuestHudViewModel::class.java]
                assertEquals(sessionId, owner.sourceReview.state.value.session!!.id)
                assertEquals(1, owner.sourceReview.state.value.publishedCount)
                assertEquals("테스트 할 일", owner.store.state.value.quests.single { it.userCreated }.title)
            }
        }
        localMutation { it.deleteAllLocal() }
    }
}
