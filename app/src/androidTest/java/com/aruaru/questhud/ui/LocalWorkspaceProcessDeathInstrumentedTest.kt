package com.aruaru.questhud.ui

import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.model.identity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Two independent adb instrumentation invocations with am force-stop/relaunch between them. */
class LocalWorkspaceProcessDeathInstrumentedTest {
    @Test fun processDeathRestoreProbe() {
        val phase = InstrumentationRegistry.getArguments().getString("persistencePhase")
        assumeTrue("External force-stop harness only", phase == "seed" || phase == "verify")
        requirePersistenceTestEmulator()
        awaitLocalSave()
        if (phase == "seed") {
            localMutation { it.deleteAllLocal() }
            localMutation { it.input("강제 종료 후에도 이 원문이 남아야 합니다.") }
            localMutation { it.reviewText() }
            localMutation { it.addAction("재실행 보존 확인", it.state.value.session!!.utterances.single().id) }
            localMutation { it.decide(it.state.value.session!!.review!!.actionCandidates.single().id, true) }
            localMutation { it.requestConfirmation() }; localMutation { it.publishConfirmed() }
            localMutation { it.completeLocal(it.localQuests.value.single().identity) }
        } else {
            val state = localWorkspace().state.value
            assertEquals("강제 종료 후에도 이 원문이 남아야 합니다.", state.session!!.utterances.single().transcript)
            assertEquals(1, state.publishedCount)
            assertNull(state.confirmationRevision)
            val quest = localWorkspace().localQuests.value.single()
            assertEquals("재실행 보존 확인", quest.title); assertTrue(quest.completed)
            localMutation { it.publishConfirmed() }
            assertEquals(1, localWorkspace().localQuests.value.size)
        }
    }
}
