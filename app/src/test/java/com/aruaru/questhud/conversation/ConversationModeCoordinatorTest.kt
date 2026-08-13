package com.aruaru.questhud.conversation

import com.aruaru.questhud.reader.ReaderClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ConversationModeCoordinatorTest {
    @Test
    fun `reader clip is deferred until user closes conversation`() {
        val coordinator = ConversationModeCoordinator()
        val clip = clip("pending")

        assertTrue(coordinator.openConversation())
        coordinator.offerReaderClip(clip)

        assertEquals(ExperienceMode.CONVERSATION, coordinator.state.value.mode)
        assertNull(coordinator.state.value.readerClip)
        assertEquals(clip, coordinator.state.value.deferredReaderClip)

        coordinator.closeConversation()

        assertEquals(ExperienceMode.READER, coordinator.state.value.mode)
        assertEquals(clip, coordinator.state.value.readerClip)
        assertNull(coordinator.state.value.deferredReaderClip)
    }

    @Test
    fun `reader clip opens immediately from quest mode`() {
        val coordinator = ConversationModeCoordinator()
        val clip = clip("immediate")

        coordinator.offerReaderClip(clip)

        assertEquals(ExperienceMode.READER, coordinator.state.value.mode)
        assertEquals(clip, coordinator.state.value.readerClip)
    }

    @Test
    fun `host stop forces capture off without discarding conversation`() {
        val coordinator = ConversationModeCoordinator()
        val reasons = mutableListOf<ConversationStopReason>()
        coordinator.openConversation()
        coordinator.bindCapture { reasons += it }

        coordinator.onHostStopped()

        assertEquals(listOf(ConversationStopReason.HOST_STOPPED), reasons)
        assertEquals(ExperienceMode.CONVERSATION, coordinator.state.value.mode)
    }

    @Test
    fun `explicit conversation exit stops and unregisters capture`() {
        val coordinator = ConversationModeCoordinator()
        val reasons = mutableListOf<ConversationStopReason>()
        coordinator.openConversation()
        coordinator.bindCapture { reasons += it }

        coordinator.closeConversation()
        coordinator.onHostStopped()

        assertEquals(listOf(ConversationStopReason.MODE_EXITED), reasons)
        assertEquals(ExperienceMode.QUEST, coordinator.state.value.mode)
    }

    @Test
    fun `capture failure cannot trap user in conversation mode`() {
        val coordinator = ConversationModeCoordinator()
        coordinator.openConversation()
        coordinator.bindCapture { error("adapter stop failed") }

        coordinator.closeConversation()

        assertEquals(ExperienceMode.QUEST, coordinator.state.value.mode)
    }

    @Test
    fun `reader cannot replace an active conversation without explicit exit`() {
        val coordinator = ConversationModeCoordinator()
        coordinator.openConversation()

        assertFalse(coordinator.openReader())
        assertEquals(ExperienceMode.CONVERSATION, coordinator.state.value.mode)
    }

    @Test
    fun `closing reader clears the private in-memory clip`() {
        val coordinator = ConversationModeCoordinator()
        coordinator.offerReaderClip(clip("private"))

        coordinator.closeReader()

        assertEquals(ExperienceMode.QUEST, coordinator.state.value.mode)
        assertNull(coordinator.state.value.readerClip)
    }

    @Test
    fun `capture cannot bind outside conversation`() {
        val coordinator = ConversationModeCoordinator()

        try {
            coordinator.bindCapture { }
            fail("Expected capture binding to require Conversation mode")
        } catch (_: IllegalStateException) {
            // Expected.
        }
    }

    @Test
    fun `closing registration prevents later lifecycle callbacks`() {
        val coordinator = ConversationModeCoordinator()
        val reasons = mutableListOf<ConversationStopReason>()
        coordinator.openConversation()
        val registration = coordinator.bindCapture { reasons += it }

        registration.close()
        registration.close()
        coordinator.onHostStopped()

        assertTrue(reasons.isEmpty())
    }

    private fun clip(id: String): ReaderClip = ReaderClip.create(
        id = id,
        selectedText = "shared text",
        now = 1L,
    )
}
