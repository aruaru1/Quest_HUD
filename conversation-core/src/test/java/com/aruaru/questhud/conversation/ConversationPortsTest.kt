package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConversationPortsTest {
    @Test
    fun `recognition capability requires a user-visible disclosure`() {
        assertThrows(IllegalArgumentException::class.java) {
            RecognitionCapability(
                available = true,
                processingLocation = ProcessingLocation.MIXED,
                disclosure = " ",
            )
        }
    }

    @Test
    fun `recognition request preserves a valid language tag`() {
        val request = SpeechRecognitionRequest(languageTag = "ko-KR")

        assertEquals("ko-KR", request.languageTag)
    }

    @Test
    fun `recognition request rejects a blank language tag`() {
        assertThrows(IllegalArgumentException::class.java) {
            SpeechRecognitionRequest(languageTag = "  ")
        }
    }
}
