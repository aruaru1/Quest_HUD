package com.aruaru.questhud.conversation

import com.aruaru.questhud.reader.ReaderClip
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ExperienceMode {
    QUEST,
    READER,
    CONVERSATION,
}

enum class ConversationStopReason {
    HOST_STOPPED,
    MODE_EXITED,
}

fun interface ConversationCapture {
    /**
     * Stops microphone or scripted input immediately. Implementations must be idempotent and must not throw.
     */
    fun stop(reason: ConversationStopReason)
}

data class ConversationModeState(
    val mode: ExperienceMode = ExperienceMode.QUEST,
    val readerClip: ReaderClip? = null,
    val deferredReaderClip: ReaderClip? = null,
)

/**
 * Owns the mutually exclusive Quest, Reader, and Conversation routing boundary.
 *
 * State is intentionally in memory. In particular, a Reader clip received during an active Conversation is
 * deferred rather than persisted or allowed to replace the visible Conversation without user action.
 */
class ConversationModeCoordinator {
    private val mutableState = MutableStateFlow(ConversationModeState())
    private var capture: ConversationCapture? = null

    val state: StateFlow<ConversationModeState> = mutableState.asStateFlow()

    fun openReader(): Boolean {
        if (mutableState.value.mode == ExperienceMode.CONVERSATION) return false
        mutableState.value = ConversationModeState(mode = ExperienceMode.READER)
        return true
    }

    fun closeReader() {
        if (mutableState.value.mode != ExperienceMode.READER) return
        mutableState.value = ConversationModeState()
    }

    fun openConversation(): Boolean {
        if (mutableState.value.mode != ExperienceMode.QUEST) return false
        mutableState.value = ConversationModeState(mode = ExperienceMode.CONVERSATION)
        return true
    }

    /**
     * Ends Conversation only after an explicit user-driven exit. A clip that arrived during Conversation then
     * becomes the active Reader clip; otherwise the user returns to Quest mode.
     */
    fun closeConversation() {
        val current = mutableState.value
        if (current.mode != ExperienceMode.CONVERSATION) return

        stopAndUnbindCapture(ConversationStopReason.MODE_EXITED)
        mutableState.value = current.deferredReaderClip?.let { clip ->
            ConversationModeState(mode = ExperienceMode.READER, readerClip = clip)
        } ?: ConversationModeState()
    }

    /**
     * Routes a new explicit share. Conversation stays visible and the newest pending clip is kept in memory
     * until the user exits; Quest or Reader may open/replace Reader immediately.
     */
    fun offerReaderClip(clip: ReaderClip) {
        val current = mutableState.value
        mutableState.value = if (current.mode == ExperienceMode.CONVERSATION) {
            current.copy(deferredReaderClip = clip)
        } else {
            ConversationModeState(mode = ExperienceMode.READER, readerClip = clip)
        }
    }

    /**
     * Binds the current input adapter to the Activity and mode lifecycle. The returned handle may be closed by
     * the adapter; leaving Conversation also invalidates it after forcing input to stop.
     */
    fun bindCapture(boundCapture: ConversationCapture): AutoCloseable {
        check(mutableState.value.mode == ExperienceMode.CONVERSATION) {
            "Conversation capture can only bind while Conversation mode is visible"
        }
        check(capture == null) { "A Conversation capture is already bound" }
        capture = boundCapture
        return CaptureRegistration {
            if (capture === boundCapture) capture = null
        }
    }

    /** Keeps the in-memory Conversation visible while ensuring no input continues in the background. */
    fun onHostStopped() {
        if (mutableState.value.mode == ExperienceMode.CONVERSATION) {
            runCatching { capture?.stop(ConversationStopReason.HOST_STOPPED) }
        }
    }

    private fun stopAndUnbindCapture(reason: ConversationStopReason) {
        val boundCapture = capture
        capture = null
        runCatching { boundCapture?.stop(reason) }
    }

    private class CaptureRegistration(
        private var onClose: (() -> Unit)?,
    ) : AutoCloseable {
        override fun close() {
            onClose?.invoke()
            onClose = null
        }
    }
}
