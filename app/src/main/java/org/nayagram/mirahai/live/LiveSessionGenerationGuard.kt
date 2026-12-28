package org.nayagram.mirahai.live

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Tracks the active Live session generation so late audio chunks, errors,
 * or tool responses from a previous/reconnected session are dropped fail-closed.
 */
internal class LiveSessionGenerationGuard {
    private val closed = AtomicBoolean(true)
    private val generation = AtomicLong(0L)

    fun beginSession(): Long {
        closed.set(false)
        return generation.incrementAndGet()
    }

    fun closeSession() {
        closed.set(true)
        generation.incrementAndGet()
    }

    fun currentGeneration(): Long = if (closed.get()) -1L else generation.get()

    fun isCurrent(expectedGeneration: Long): Boolean {
        return !closed.get() && expectedGeneration > 0L && generation.get() == expectedGeneration
    }
}
