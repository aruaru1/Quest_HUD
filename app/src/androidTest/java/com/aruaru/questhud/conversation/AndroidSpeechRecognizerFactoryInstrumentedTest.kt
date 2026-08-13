package com.aruaru.questhud.conversation

import android.os.Build
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidSpeechRecognizerFactoryInstrumentedTest {
    @Test
    fun capability_isTruthfulAndCloseBeforeStartDoesNotOpenCapture() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        lateinit var capability: RecognitionCapability
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val factory = AndroidSpeechRecognizerFactory(context)
            capability = factory.capability()
            val port = factory.create()
            assertEquals(capability, port.capability())
            port.close()
            port.close()
        }

        assertFalse(capability.disclosure.isBlank())
        if (capability.processingLocation == ProcessingLocation.ON_DEVICE) {
            assertTrue(capability.available)
            assertTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        }
        if (capability.available && capability.processingLocation == ProcessingLocation.MIXED) {
            assertTrue(capability.disclosure.contains("원격 서버"))
        }
    }

    @Test
    fun androidErrorsMapToStableDriverCategories() {
        assertEquals(
            SpeechRecognizerDriverFailure.NETWORK,
            androidSpeechError(SpeechRecognizer.ERROR_NETWORK),
        )
        assertEquals(
            SpeechRecognizerDriverFailure.AUDIO,
            androidSpeechError(SpeechRecognizer.ERROR_AUDIO),
        )
        assertEquals(
            SpeechRecognizerDriverFailure.INSUFFICIENT_PERMISSIONS,
            androidSpeechError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS),
        )
        assertEquals(
            SpeechRecognizerDriverFailure.LANGUAGE_NOT_SUPPORTED,
            androidSpeechError(12),
        )
        assertEquals(
            SpeechRecognizerDriverFailure.UNKNOWN,
            androidSpeechError(Int.MAX_VALUE),
        )
    }
}
