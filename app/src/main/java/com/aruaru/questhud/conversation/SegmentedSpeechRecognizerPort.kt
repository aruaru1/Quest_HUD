package com.aruaru.questhud.conversation

/** Events emitted by a single platform-recognizer instance. */
internal sealed interface SpeechRecognizerDriverEvent {
    data object Ready : SpeechRecognizerDriverEvent
    data object SpeechStarted : SpeechRecognizerDriverEvent
    data object SpeechEnded : SpeechRecognizerDriverEvent
    data object NoSpeech : SpeechRecognizerDriverEvent

    data class Partial(val text: String) : SpeechRecognizerDriverEvent
    data class Final(val text: String) : SpeechRecognizerDriverEvent
    data class Failure(val reason: SpeechRecognizerDriverFailure) : SpeechRecognizerDriverEvent
}

/** Stable categories kept independent of Android's integer error constants. */
internal enum class SpeechRecognizerDriverFailure {
    NETWORK_TIMEOUT,
    NETWORK,
    AUDIO,
    SERVER,
    CLIENT,
    BUSY,
    INSUFFICIENT_PERMISSIONS,
    TOO_MANY_REQUESTS,
    SERVER_DISCONNECTED,
    LANGUAGE_NOT_SUPPORTED,
    LANGUAGE_UNAVAILABLE,
    SERVICE_UNAVAILABLE,
    UNKNOWN,
}

internal interface SpeechRecognizerDriver {
    fun start(request: SpeechRecognitionRequest)

    /** Requests a normal end so the service can still return a final result. */
    fun finishCurrentSegment()

    /** Aborts immediately. Results after this call are not usable. */
    fun cancel()

    fun destroy()
}

internal fun interface SpeechRecognizerDriverFactory {
    fun create(onEvent: (SpeechRecognizerDriverEvent) -> Unit): SpeechRecognizerDriver
}

internal fun interface SpeechRecognizerMainThread {
    fun execute(block: () -> Unit)
}

internal fun interface SpeechRecognizerClock {
    fun nowMillis(): Long
}

/**
 * One-segment recognizer boundary shared by the Android driver and JVM fakes.
 *
 * A fresh driver is used for every segment. Together with [generation], that prevents a callback
 * queued by a cancelled platform recognizer from being attributed to a later segment.
 */
internal class SegmentedSpeechRecognizerPort(
    private val recognitionCapability: RecognitionCapability,
    private val driverFactory: SpeechRecognizerDriverFactory,
    private val mainThread: SpeechRecognizerMainThread,
    private val clock: SpeechRecognizerClock,
) : SpeechRecognizerPort {
    private val lock = Any()
    private var generation = 0L
    private var active: ActiveSegment? = null
    private var closed = false

    override fun capability(): RecognitionCapability = recognitionCapability

    override fun start(
        request: SpeechRecognitionRequest,
        onEvent: (TranscriptEvent) -> Unit,
    ) {
        val segment = synchronized(lock) {
            when {
                closed -> {
                    emitSafely(onEvent, TranscriptEvent.FatalError(CLOSED_MESSAGE))
                    null
                }

                !recognitionCapability.available -> {
                    emitSafely(onEvent, TranscriptEvent.FatalError(UNAVAILABLE_MESSAGE))
                    null
                }

                active != null -> {
                    emitSafely(onEvent, TranscriptEvent.RecoverableError(ALREADY_ACTIVE_MESSAGE))
                    null
                }

                else -> ActiveSegment(
                    generation = ++generation,
                    request = request,
                    callback = onEvent,
                    requestedAt = clock.nowMillis().coerceAtLeast(0L),
                ).also { active = it }
            }
        } ?: return

        mainThread.execute { createAndStart(segment.generation) }
    }

    override fun finishCurrentSegment() {
        val segmentGeneration = synchronized(lock) {
            val segment = active ?: return
            if (segment.finishRequested) return
            segment.finishRequested = true
            segment.generation
        }
        mainThread.execute { dispatchFinish(segmentGeneration) }
    }

    override fun cancel() {
        val driver = synchronized(lock) {
            generation += 1L
            active.also { active = null }?.driver
        }
        if (driver != null) {
            mainThread.execute { cancelAndDestroy(driver) }
        }
    }

    override fun close() {
        val driver = synchronized(lock) {
            if (closed) return
            closed = true
            generation += 1L
            active.also { active = null }?.driver
        }
        if (driver != null) {
            mainThread.execute { cancelAndDestroy(driver) }
        }
    }

    private fun createAndStart(segmentGeneration: Long) {
        if (!isActive(segmentGeneration)) return

        val driver = try {
            driverFactory.create { driverEvent ->
                mainThread.execute { handleDriverEvent(segmentGeneration, driverEvent) }
            }
        } catch (_: SecurityException) {
            terminate(
                segmentGeneration,
                TranscriptEvent.FatalError(PERMISSION_MESSAGE),
            )
            return
        } catch (_: Throwable) {
            terminate(
                segmentGeneration,
                TranscriptEvent.RecoverableError(SERVICE_START_MESSAGE),
            )
            return
        }

        val request = synchronized(lock) {
            val segment = active?.takeIf { it.generation == segmentGeneration }
            if (segment == null) {
                null
            } else {
                segment.driver = driver
                segment.request
            }
        }
        if (request == null) {
            cancelAndDestroy(driver)
            return
        }

        if (!isActive(segmentGeneration)) {
            cancelAndDestroy(driver)
            return
        }

        try {
            driver.start(request)
        } catch (_: SecurityException) {
            terminate(
                segmentGeneration,
                TranscriptEvent.FatalError(PERMISSION_MESSAGE),
            )
            return
        } catch (_: Throwable) {
            terminate(
                segmentGeneration,
                TranscriptEvent.RecoverableError(SERVICE_START_MESSAGE),
            )
            return
        }

        dispatchFinish(segmentGeneration)
    }

    private fun dispatchFinish(segmentGeneration: Long) {
        val driver = synchronized(lock) {
            val segment = active?.takeIf { it.generation == segmentGeneration }
                ?: return
            if (!segment.finishRequested || segment.finishDispatched) return
            val availableDriver = segment.driver ?: return
            segment.finishDispatched = true
            availableDriver
        }
        try {
            driver.finishCurrentSegment()
        } catch (_: Throwable) {
            terminate(
                segmentGeneration,
                TranscriptEvent.RecoverableError(STOP_FAILURE_MESSAGE),
            )
        }
    }

    private fun handleDriverEvent(
        segmentGeneration: Long,
        event: SpeechRecognizerDriverEvent,
    ) {
        val segment = synchronized(lock) {
            active?.takeIf { it.generation == segmentGeneration }
        } ?: return

        when (event) {
            SpeechRecognizerDriverEvent.Ready -> emitSafely(segment.callback, TranscriptEvent.Ready)
            SpeechRecognizerDriverEvent.SpeechStarted -> {
                synchronized(lock) {
                    active?.takeIf { it.generation == segmentGeneration }?.let { current ->
                        if (current.speechStartedAt == null) {
                            current.speechStartedAt = clock.nowMillis().coerceAtLeast(current.requestedAt)
                        }
                    }
                }
                emitSafely(segment.callback, TranscriptEvent.SpeechStarted)
            }

            SpeechRecognizerDriverEvent.SpeechEnded ->
                emitSafely(segment.callback, TranscriptEvent.SpeechEnded)

            SpeechRecognizerDriverEvent.NoSpeech ->
                terminate(segmentGeneration, TranscriptEvent.NoSpeech)

            is SpeechRecognizerDriverEvent.Partial -> {
                val text = event.text.trim()
                if (text.isNotEmpty()) emitSafely(segment.callback, TranscriptEvent.Draft(text))
            }

            is SpeechRecognizerDriverEvent.Final -> {
                val text = event.text.trim()
                if (text.isEmpty()) {
                    terminate(segmentGeneration, TranscriptEvent.NoSpeech)
                } else {
                    val (startedAt, endedAt) = synchronized(lock) {
                        val current = active?.takeIf { it.generation == segmentGeneration }
                            ?: return
                        val startedAt = current.speechStartedAt ?: current.requestedAt
                        startedAt to clock.nowMillis().coerceAtLeast(startedAt)
                    }
                    terminate(
                        segmentGeneration,
                        TranscriptEvent.Final(
                            text = text,
                            startedAt = startedAt,
                            endedAt = endedAt,
                        ),
                    )
                }
            }

            is SpeechRecognizerDriverEvent.Failure -> terminate(
                segmentGeneration,
                event.reason.toTranscriptEvent(),
            )
        }
    }

    private fun terminate(segmentGeneration: Long, event: TranscriptEvent) {
        val terminated = synchronized(lock) {
            val current = active?.takeIf { it.generation == segmentGeneration } ?: return
            active = null
            current
        }
        emitSafely(terminated.callback, event)
        terminated.driver?.let { driver ->
            mainThread.execute { destroySafely(driver) }
        }
    }

    private fun isActive(segmentGeneration: Long): Boolean = synchronized(lock) {
        !closed && active?.generation == segmentGeneration
    }

    private fun SpeechRecognizerDriverFailure.toTranscriptEvent(): TranscriptEvent = when (this) {
        SpeechRecognizerDriverFailure.INSUFFICIENT_PERMISSIONS ->
            TranscriptEvent.FatalError(PERMISSION_MESSAGE)

        SpeechRecognizerDriverFailure.LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizerDriverFailure.LANGUAGE_UNAVAILABLE,
        -> TranscriptEvent.FatalError(LANGUAGE_MESSAGE)

        SpeechRecognizerDriverFailure.NETWORK_TIMEOUT,
        SpeechRecognizerDriverFailure.NETWORK,
        -> TranscriptEvent.RecoverableError(NETWORK_MESSAGE)

        SpeechRecognizerDriverFailure.AUDIO -> TranscriptEvent.RecoverableError(AUDIO_MESSAGE)
        SpeechRecognizerDriverFailure.BUSY -> TranscriptEvent.RecoverableError(BUSY_MESSAGE)
        SpeechRecognizerDriverFailure.TOO_MANY_REQUESTS ->
            TranscriptEvent.RecoverableError(TOO_MANY_REQUESTS_MESSAGE)

        SpeechRecognizerDriverFailure.SERVER,
        SpeechRecognizerDriverFailure.SERVER_DISCONNECTED,
        SpeechRecognizerDriverFailure.SERVICE_UNAVAILABLE,
        -> TranscriptEvent.RecoverableError(SERVICE_MESSAGE)

        SpeechRecognizerDriverFailure.CLIENT,
        SpeechRecognizerDriverFailure.UNKNOWN,
        -> TranscriptEvent.RecoverableError(GENERIC_MESSAGE)
    }

    private fun cancelAndDestroy(driver: SpeechRecognizerDriver) {
        runCatching { driver.cancel() }
        destroySafely(driver)
    }

    private fun destroySafely(driver: SpeechRecognizerDriver) {
        runCatching { driver.destroy() }
    }

    private fun emitSafely(callback: (TranscriptEvent) -> Unit, event: TranscriptEvent) {
        runCatching { callback(event) }
    }

    private data class ActiveSegment(
        val generation: Long,
        val request: SpeechRecognitionRequest,
        val callback: (TranscriptEvent) -> Unit,
        val requestedAt: Long,
        var speechStartedAt: Long? = null,
        var driver: SpeechRecognizerDriver? = null,
        var finishRequested: Boolean = false,
        var finishDispatched: Boolean = false,
    )

    /** Stable message identifiers; the Conversation UI maps them to localized string resources. */
    internal companion object {
        const val CLOSED_MESSAGE = "음성 인식기가 이미 종료되었습니다."
        const val UNAVAILABLE_MESSAGE = "이 기기에서 사용할 수 있는 음성 인식 서비스가 없습니다."
        const val ALREADY_ACTIVE_MESSAGE = "현재 음성 구간이 끝난 뒤 다시 시도해 주세요."
        const val PERMISSION_MESSAGE = "마이크 권한이 없어 음성 인식을 시작할 수 없습니다."
        const val LANGUAGE_MESSAGE = "선택한 언어는 이 음성 인식 서비스에서 지원되지 않습니다."
        const val NETWORK_MESSAGE = "음성 인식 네트워크에 연결하지 못했습니다. 다시 시도해 주세요."
        const val AUDIO_MESSAGE = "마이크 입력을 읽지 못했습니다. 다시 시도해 주세요."
        const val BUSY_MESSAGE = "음성 인식 서비스가 사용 중입니다. 잠시 후 다시 시도해 주세요."
        const val TOO_MANY_REQUESTS_MESSAGE = "음성 인식 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요."
        const val SERVICE_MESSAGE = "음성 인식 서비스가 응답하지 않습니다. 다시 시도해 주세요."
        const val GENERIC_MESSAGE = "음성 인식 요청을 완료하지 못했습니다. 다시 시도해 주세요."
        const val SERVICE_START_MESSAGE = "음성 인식 서비스를 시작하지 못했습니다. 다시 시도해 주세요."
        const val STOP_FAILURE_MESSAGE = "현재 음성 구간을 종료하지 못했습니다. 다시 시도해 주세요."
    }
}
