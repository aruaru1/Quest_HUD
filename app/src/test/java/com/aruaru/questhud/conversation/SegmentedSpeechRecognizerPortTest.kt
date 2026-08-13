package com.aruaru.questhud.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentedSpeechRecognizerPortTest {
    @Test
    fun `driver is lazy and callbacks plus platform commands are main-thread serialized`() {
        val mainThread = QueuedMainThread()
        val clock = MutableClock(100L)
        val factory = FakeDriverFactory()
        val events = mutableListOf<TranscriptEvent>()
        val port = newPort(factory, mainThread, clock)

        port.start(SpeechRecognitionRequest("ja-JP"), events::add)

        assertEquals(0, factory.createCount)
        mainThread.drainAll()
        val driver = factory.drivers.single()
        assertEquals(listOf(SpeechRecognitionRequest("ja-JP")), driver.startedRequests)

        clock.value = 120L
        driver.emit(SpeechRecognizerDriverEvent.Ready)
        driver.emit(SpeechRecognizerDriverEvent.SpeechStarted)
        driver.emit(SpeechRecognizerDriverEvent.Partial("  明日  "))
        assertTrue(events.isEmpty())

        mainThread.drainAll()
        assertEquals(
            listOf(
                TranscriptEvent.Ready,
                TranscriptEvent.SpeechStarted,
                TranscriptEvent.Draft("明日"),
            ),
            events,
        )

        clock.value = 175L
        driver.emit(SpeechRecognizerDriverEvent.SpeechEnded)
        driver.emit(SpeechRecognizerDriverEvent.Final("  明日です  "))
        mainThread.drainAll()

        assertEquals(
            TranscriptEvent.Final("明日です", startedAt = 120L, endedAt = 175L),
            events.last(),
        )
        assertEquals(1, driver.destroyCount)
        assertEquals(0, driver.cancelCount)
    }

    @Test
    fun `cancel invalidates stale callbacks before a later generation starts`() {
        val factory = FakeDriverFactory()
        val port = newPort(factory)
        val firstEvents = mutableListOf<TranscriptEvent>()
        val secondEvents = mutableListOf<TranscriptEvent>()

        port.start(SpeechRecognitionRequest("ja-JP"), firstEvents::add)
        val firstDriver = factory.drivers.single()
        port.cancel()

        assertEquals(1, firstDriver.cancelCount)
        assertEquals(1, firstDriver.destroyCount)

        port.start(SpeechRecognitionRequest("ko-KR"), secondEvents::add)
        val secondDriver = factory.drivers.last()
        firstDriver.emit(SpeechRecognizerDriverEvent.Final("stale"))
        secondDriver.emit(SpeechRecognizerDriverEvent.Partial("현재"))

        assertTrue(firstEvents.isEmpty())
        assertEquals(listOf(TranscriptEvent.Draft("현재")), secondEvents)
        assertEquals(0, secondDriver.cancelCount)
    }

    @Test
    fun `finish requests a final result while cancel aborts immediately`() {
        val factory = FakeDriverFactory()
        val port = newPort(factory)
        val events = mutableListOf<TranscriptEvent>()

        port.start(SpeechRecognitionRequest("ja-JP"), events::add)
        val driver = factory.drivers.single()
        port.finishCurrentSegment()
        port.finishCurrentSegment()

        assertEquals(1, driver.finishCount)
        assertEquals(0, driver.cancelCount)
        assertEquals(0, driver.destroyCount)

        driver.emit(SpeechRecognizerDriverEvent.Final("完了"))

        assertTrue(events.single() is TranscriptEvent.Final)
        assertEquals(1, driver.destroyCount)
    }

    @Test
    fun `no match is distinct from stable recoverable and fatal failures`() {
        val factory = FakeDriverFactory()
        val port = newPort(factory)
        val events = mutableListOf<TranscriptEvent>()

        port.start(SpeechRecognitionRequest("ja-JP"), events::add)
        factory.drivers.last().emit(SpeechRecognizerDriverEvent.NoSpeech)
        port.start(SpeechRecognitionRequest("ja-JP"), events::add)
        factory.drivers.last().emit(
            SpeechRecognizerDriverEvent.Failure(SpeechRecognizerDriverFailure.NETWORK_TIMEOUT),
        )
        port.start(SpeechRecognitionRequest("ja-JP"), events::add)
        factory.drivers.last().emit(
            SpeechRecognizerDriverEvent.Failure(
                SpeechRecognizerDriverFailure.INSUFFICIENT_PERMISSIONS,
            ),
        )

        assertEquals(TranscriptEvent.NoSpeech, events[0])
        assertTrue(events[1] is TranscriptEvent.RecoverableError)
        assertTrue(events[2] is TranscriptEvent.FatalError)
    }

    @Test
    fun `empty final result becomes no speech and uses request time without speech callback`() {
        val factory = FakeDriverFactory()
        val clock = MutableClock(500L)
        val port = newPort(factory, clock = clock)
        val events = mutableListOf<TranscriptEvent>()

        port.start(SpeechRecognitionRequest("ja-JP"), events::add)
        factory.drivers.last().emit(SpeechRecognizerDriverEvent.Final("  "))
        port.start(SpeechRecognitionRequest("ja-JP"), events::add)
        clock.value = 550L
        factory.drivers.last().emit(SpeechRecognizerDriverEvent.Final("発話"))

        assertEquals(TranscriptEvent.NoSpeech, events[0])
        assertEquals(
            TranscriptEvent.Final("発話", startedAt = 500L, endedAt = 550L),
            events[1],
        )
    }

    @Test
    fun `close before first start is lazy idempotent and terminal`() {
        val factory = FakeDriverFactory()
        val port = newPort(factory)
        val events = mutableListOf<TranscriptEvent>()

        port.close()
        port.close()
        port.cancel()
        port.start(SpeechRecognitionRequest("ja-JP"), events::add)

        assertEquals(0, factory.createCount)
        assertEquals(1, events.size)
        assertTrue(events.single() is TranscriptEvent.FatalError)
        assertFalse(port.capability().disclosure.isBlank())
    }

    @Test
    fun `second start cannot replace the active segment callback`() {
        val factory = FakeDriverFactory()
        val port = newPort(factory)
        val firstEvents = mutableListOf<TranscriptEvent>()
        val secondEvents = mutableListOf<TranscriptEvent>()

        port.start(SpeechRecognitionRequest("ja-JP"), firstEvents::add)
        port.start(SpeechRecognitionRequest("ko-KR"), secondEvents::add)
        factory.drivers.single().emit(SpeechRecognizerDriverEvent.Partial("active"))

        assertEquals(1, factory.createCount)
        assertEquals(listOf(TranscriptEvent.Draft("active")), firstEvents)
        assertTrue(secondEvents.single() is TranscriptEvent.RecoverableError)
    }

    @Test
    fun `finish requested before lazy creation is delivered once after start`() {
        val mainThread = QueuedMainThread()
        val factory = FakeDriverFactory()
        val port = newPort(factory, mainThread)

        port.start(SpeechRecognitionRequest("ja-JP")) {}
        port.finishCurrentSegment()
        mainThread.drainAll()

        val driver = factory.drivers.single()
        assertEquals(1, driver.startedRequests.size)
        assertEquals(1, driver.finishCount)
    }

    private fun newPort(
        factory: FakeDriverFactory,
        mainThread: SpeechRecognizerMainThread = SpeechRecognizerMainThread { it() },
        clock: MutableClock = MutableClock(10L),
        available: Boolean = true,
    ): SegmentedSpeechRecognizerPort = SegmentedSpeechRecognizerPort(
        recognitionCapability = RecognitionCapability(
            available = available,
            processingLocation = ProcessingLocation.ON_DEVICE,
            disclosure = "test disclosure",
        ),
        driverFactory = factory,
        mainThread = mainThread,
        clock = clock,
    )

    private class MutableClock(var value: Long) : SpeechRecognizerClock {
        override fun nowMillis(): Long = value
    }

    private class QueuedMainThread : SpeechRecognizerMainThread {
        private val pending = ArrayDeque<() -> Unit>()

        override fun execute(block: () -> Unit) {
            pending.addLast(block)
        }

        fun drainAll() {
            while (pending.isNotEmpty()) pending.removeFirst().invoke()
        }
    }

    private class FakeDriverFactory : SpeechRecognizerDriverFactory {
        var createCount = 0
        val drivers = mutableListOf<FakeDriver>()

        override fun create(onEvent: (SpeechRecognizerDriverEvent) -> Unit): SpeechRecognizerDriver {
            createCount += 1
            return FakeDriver(onEvent).also(drivers::add)
        }
    }

    private class FakeDriver(
        private val onEvent: (SpeechRecognizerDriverEvent) -> Unit,
    ) : SpeechRecognizerDriver {
        val startedRequests = mutableListOf<SpeechRecognitionRequest>()
        var finishCount = 0
        var cancelCount = 0
        var destroyCount = 0

        override fun start(request: SpeechRecognitionRequest) {
            startedRequests += request
        }

        override fun finishCurrentSegment() {
            finishCount += 1
        }

        override fun cancel() {
            cancelCount += 1
        }

        override fun destroy() {
            destroyCount += 1
        }

        fun emit(event: SpeechRecognizerDriverEvent) {
            onEvent(event)
        }
    }
}
