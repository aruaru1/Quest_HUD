package com.aruaru.questhud.ui

import com.aruaru.questhud.QuestHudApplication
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import androidx.test.platform.app.InstrumentationRegistry

internal fun localWorkspace(): SourceReviewWorkspace =
    (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as QuestHudApplication).sourceReview

internal fun awaitLocalSave(workspace: SourceReviewWorkspace = localWorkspace()) {
    val deadline = System.currentTimeMillis() + 10_000
    while (workspace.state.value.busy && System.currentTimeMillis() < deadline) Thread.sleep(10)
    check(!workspace.state.value.busy) { "Local storage timed out" }
    check(!workspace.state.value.storageBlocked) { "Local storage blocked" }
}

internal fun localMutation(action: (SourceReviewWorkspace) -> Unit) {
    InstrumentationRegistry.getInstrumentation().runOnMainSync { action(localWorkspace()) }
    awaitLocalSave()
}

internal fun requirePersistenceTestEmulator() {
    org.junit.Assume.assumeTrue("Destructive local-data fixtures require an emulator",
        android.os.Build.HARDWARE == "ranchu" || android.os.Build.HARDWARE == "goldfish")
}
