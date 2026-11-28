package com.aruaru.questhud.conversation

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Capability-aware factory for explicitly user-started, one-segment Android recognition. */
class AndroidSpeechRecognizerFactory(context: Context) {
    private val applicationContext = context.applicationContext

    /** Checks service capability only; it never creates or binds a platform recognizer. */
    fun capability(): RecognitionCapability {
        val onDeviceAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(applicationContext)
            }.getOrDefault(false)
        val defaultAvailable = runCatching {
            SpeechRecognizer.isRecognitionAvailable(applicationContext)
        }.getOrDefault(false)

        return when {
            onDeviceAvailable -> RecognitionCapability(
                available = true,
                processingLocation = ProcessingLocation.ON_DEVICE,
                disclosure = ON_DEVICE_DISCLOSURE,
            )

            defaultAvailable -> RecognitionCapability(
                available = true,
                processingLocation = ProcessingLocation.MIXED,
                disclosure = MIXED_DISCLOSURE,
            )

            else -> RecognitionCapability(
                available = false,
                processingLocation = ProcessingLocation.MIXED,
                disclosure = UNAVAILABLE_DISCLOSURE,
            )
        }
    }

    /** The platform recognizer remains unopened until the returned port receives its first start. */
    fun create(): SpeechRecognizerPort {
        val capability = capability()
        val useOnDeviceRecognizer = capability.available &&
            capability.processingLocation == ProcessingLocation.ON_DEVICE
        return SegmentedSpeechRecognizerPort(
            recognitionCapability = capability,
            driverFactory = SpeechRecognizerDriverFactory { onEvent ->
                AndroidSpeechRecognizerDriver(
                    context = applicationContext,
                    useOnDeviceRecognizer = useOnDeviceRecognizer,
                    onEvent = onEvent,
                )
            },
            mainThread = AndroidRecognizerMainThread,
            clock = SpeechRecognizerClock(System::currentTimeMillis),
        )
    }

    /** Stable message identifiers; the Conversation UI maps them to localized string resources. */
    internal companion object {
        const val ON_DEVICE_DISCLOSURE =
            "기기의 온디바이스 음성 인식 서비스를 사용합니다. 인식 오디오는 원격 서버로 보내지 않습니다."
        const val MIXED_DISCLOSURE =
            "기본 Android 음성 인식 서비스를 사용합니다. 기기와 서비스 설정에 따라 인식 오디오가 원격 서버에서 처리될 수 있습니다."
        const val UNAVAILABLE_DISCLOSURE =
            "사용 가능한 Android 음성 인식 서비스가 없습니다. 스크립트 입력만 사용할 수 있습니다."
    }
}

private object AndroidRecognizerMainThread : SpeechRecognizerMainThread {
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    override fun execute(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            handler.post(block)
        }
    }
}

private class AndroidSpeechRecognizerDriver(
    private val context: Context,
    useOnDeviceRecognizer: Boolean,
    private val onEvent: (SpeechRecognizerDriverEvent) -> Unit,
) : SpeechRecognizerDriver, RecognitionListener {
    private val recognizer = if (useOnDeviceRecognizer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
    } else {
        SpeechRecognizer.createSpeechRecognizer(context)
    }.also { it.setRecognitionListener(this) }
    private var destroyed = false

    override fun start(request: SpeechRecognitionRequest) {
        check(!destroyed) { "Speech recognizer driver is destroyed" }
        recognizer.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, request.languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            },
        )
    }

    override fun finishCurrentSegment() {
        if (!destroyed) recognizer.stopListening()
    }

    override fun cancel() {
        if (!destroyed) recognizer.cancel()
    }

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        recognizer.destroy()
    }

    override fun onReadyForSpeech(params: Bundle?) {
        onEvent(SpeechRecognizerDriverEvent.Ready)
    }

    override fun onBeginningOfSpeech() {
        onEvent(SpeechRecognizerDriverEvent.SpeechStarted)
    }

    override fun onRmsChanged(rmsdB: Float) = Unit

    override fun onBufferReceived(buffer: ByteArray?) = Unit

    override fun onEndOfSpeech() {
        onEvent(SpeechRecognizerDriverEvent.SpeechEnded)
    }

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            -> onEvent(SpeechRecognizerDriverEvent.NoSpeech)

            else -> onEvent(
                SpeechRecognizerDriverEvent.Failure(androidSpeechError(error)),
            )
        }
    }

    override fun onResults(results: Bundle?) {
        val text = results.bestRecognitionText()
        if (text == null) {
            onEvent(SpeechRecognizerDriverEvent.NoSpeech)
        } else {
            onEvent(SpeechRecognizerDriverEvent.Final(text))
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        partialResults.bestRecognitionText()?.let { text ->
            onEvent(SpeechRecognizerDriverEvent.Partial(text))
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}

private fun Bundle?.bestRecognitionText(): String? = this
    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
    ?.firstOrNull()
    ?.trim()
    ?.takeIf(String::isNotEmpty)

internal fun androidSpeechError(error: Int): SpeechRecognizerDriverFailure = when (error) {
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> SpeechRecognizerDriverFailure.NETWORK_TIMEOUT
    SpeechRecognizer.ERROR_NETWORK -> SpeechRecognizerDriverFailure.NETWORK
    SpeechRecognizer.ERROR_AUDIO -> SpeechRecognizerDriverFailure.AUDIO
    SpeechRecognizer.ERROR_SERVER -> SpeechRecognizerDriverFailure.SERVER
    SpeechRecognizer.ERROR_CLIENT -> SpeechRecognizerDriverFailure.CLIENT
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechRecognizerDriverFailure.BUSY
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
        SpeechRecognizerDriverFailure.INSUFFICIENT_PERMISSIONS

    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
    SpeechRecognizer.ERROR_NO_MATCH,
    -> error("No-speech errors are emitted as SpeechRecognizerDriverEvent.NoSpeech")

    10 -> SpeechRecognizerDriverFailure.TOO_MANY_REQUESTS
    11 -> SpeechRecognizerDriverFailure.SERVER_DISCONNECTED
    12 -> SpeechRecognizerDriverFailure.LANGUAGE_NOT_SUPPORTED
    13 -> SpeechRecognizerDriverFailure.LANGUAGE_UNAVAILABLE
    14,
    15,
    -> SpeechRecognizerDriverFailure.SERVICE_UNAVAILABLE

    else -> SpeechRecognizerDriverFailure.UNKNOWN
}
