package org.nayagram.mirahai.audio

import java.util.ArrayDeque

/** Thread-safe queue bounded by PCM payload bytes, retaining the newest audio. */
internal class BoundedAudioQueue<T>(
    private val maxBytes: Int,
    private val sizeOf: (T) -> Int
) {
    private val items = ArrayDeque<T>()
    private var queuedBytes = 0

    init { require(maxBytes > 0) }

    @Synchronized
    fun offer(item: T): Boolean {
        val size = sizeOf(item)
        if (size <= 0 || size > maxBytes) return false
        while (queuedBytes + size > maxBytes && items.isNotEmpty()) {
            queuedBytes -= sizeOf(items.removeFirst())
        }
        items.addLast(item)
        queuedBytes += size
        (this as java.lang.Object).notifyAll()
        return true
    }

    @Synchronized
    fun poll(timeoutMs: Long): T? {
        require(timeoutMs >= 0L)
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        var remaining = timeoutMs
        while (items.isEmpty() && remaining > 0L) {
            (this as java.lang.Object).wait(remaining)
            remaining = ((deadline - System.nanoTime()) / 1_000_000L).coerceAtLeast(0L)
        }
        if (items.isEmpty()) return null
        val item = items.removeFirst()
        queuedBytes -= sizeOf(item)
        return item
    }

    @Synchronized
    fun clear() {
        items.clear()
        queuedBytes = 0
        (this as java.lang.Object).notifyAll()
    }

    @Synchronized fun isEmpty(): Boolean = items.isEmpty()
    @Synchronized fun queuedBytes(): Int = queuedBytes
}
