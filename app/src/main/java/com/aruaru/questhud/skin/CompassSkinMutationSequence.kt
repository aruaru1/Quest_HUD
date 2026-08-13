package com.aruaru.questhud.skin

import java.util.concurrent.atomic.AtomicLong

/**
 * Orders import and reset intents independently from the order in which their I/O completes.
 * Start every mutation before launching work, then publish its result only when [isLatest] is true.
 */
internal class CompassSkinMutationSequence(initialSequence: Long = 0L) {
    private val latest = AtomicLong(initialSequence)

    init {
        require(initialSequence >= 0L) { "initialSequence must not be negative" }
    }

    fun begin(): CompassSkinMutation {
        val sequence = latest.updateAndGet { current ->
            check(current < Long.MAX_VALUE) { "Compass skin mutation sequence exhausted" }
            current + 1L
        }
        return CompassSkinMutation(sequence)
    }

    fun isLatest(mutation: CompassSkinMutation): Boolean = latest.get() == mutation.sequence
}

@JvmInline
internal value class CompassSkinMutation internal constructor(internal val sequence: Long)
