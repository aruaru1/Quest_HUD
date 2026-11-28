package com.aruaru.questhud.conversation

/**
 * Activity-owned capabilities needed by the 2D Conversation surface.
 *
 * Permission is requested only after an explicit live-input start. The callbacks deliberately
 * keep Android permission APIs and settings navigation outside the UI-independent controller.
 */
data class ConversationSpeechEnvironment(
    val capability: RecognitionCapability,
    val createRecognizer: () -> SpeechRecognizerPort,
    val isMicrophonePermissionGranted: () -> Boolean,
    val requestMicrophonePermission: (onResult: (Boolean) -> Unit) -> Unit,
    val shouldShowMicrophoneRationale: () -> Boolean,
    val openAppSettings: () -> Unit,
)

/** Stable message identifier; the Conversation UI maps it to a localized string resource. */
internal const val SCRIPTED_ONLY_DISCLOSURE = "이 테스트 환경에서는 기기 마이크를 사용하지 않습니다."

internal fun scriptedOnlySpeechEnvironment(): ConversationSpeechEnvironment =
    ConversationSpeechEnvironment(
        capability = RecognitionCapability(
            available = false,
            processingLocation = ProcessingLocation.ON_DEVICE,
            disclosure = SCRIPTED_ONLY_DISCLOSURE,
        ),
        createRecognizer = {
            error("A speech recognizer is unavailable in the scripted test environment")
        },
        isMicrophonePermissionGranted = { false },
        requestMicrophonePermission = { callback -> callback(false) },
        shouldShowMicrophoneRationale = { false },
        openAppSettings = {},
    )
