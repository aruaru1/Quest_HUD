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
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            var sessionId: String? = null
            scenario.onActivity { activity ->
                val owner = ViewModelProvider(activity)[QuestHudViewModel::class.java]
                owner.sourceReview.input("테스트 메모에서 할 일 만들기")
                owner.sourceReview.reviewText()
                val session = owner.sourceReview.state.value.session!!
                sessionId = session.id
                owner.sourceReview.addAction("테스트 할 일", session.utterances.single().id)
                owner.sourceReview.decide(owner.sourceReview.state.value.session!!.review!!.actionCandidates.single().id, true)
                owner.sourceReview.requestConfirmation()
                owner.sourceReview.publishConfirmed()
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                val owner = ViewModelProvider(activity)[QuestHudViewModel::class.java]
                assertEquals(sessionId, owner.sourceReview.state.value.session!!.id)
                assertEquals(1, owner.sourceReview.state.value.publishedCount)
                assertEquals("테스트 할 일", owner.store.state.value.quests.single { it.userCreated }.title)
            }
        }
    }
}
