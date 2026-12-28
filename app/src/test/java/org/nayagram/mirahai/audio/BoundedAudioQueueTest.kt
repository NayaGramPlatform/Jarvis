package org.nayagram.mirahai.audio

import org.junit.Assert.*
import org.junit.Test

class BoundedAudioQueueTest {
    @Test fun offerDropsOldestChunksToKeepNewestAudio() {
        val queue = BoundedAudioQueue<ByteArray>(8) { it.size }
        assertTrue(queue.offer(byteArrayOf(1, 2, 3, 4, 5)))
        assertTrue(queue.offer(byteArrayOf(6, 7, 8, 9, 10)))
        assertEquals(5, queue.queuedBytes())
        assertEquals(listOf<Byte>(6, 7, 8, 9, 10), queue.poll(0)?.toList())
        assertTrue(queue.isEmpty())
    }

    @Test fun rejectsOversizedChunkWithoutGrowingQueue() {
        val queue = BoundedAudioQueue<ByteArray>(4) { it.size }
        assertFalse(queue.offer(ByteArray(5)))
        assertEquals(0, queue.queuedBytes())
        assertNull(queue.poll(0))
    }

    @Test fun clearResetsItemsAndByteAccounting() {
        val queue = BoundedAudioQueue<ByteArray>(8) { it.size }
        assertTrue(queue.offer(ByteArray(6)))
        queue.clear()
        assertTrue(queue.isEmpty())
        assertEquals(0, queue.queuedBytes())
    }

    @Test fun pollUpdatesByteAccounting() {
        val queue = BoundedAudioQueue<ByteArray>(8) { it.size }
        val chunk = byteArrayOf(1, 2, 3)
        assertTrue(queue.offer(chunk))
        assertEquals(chunk.toList(), queue.poll(0)?.toList())
        assertEquals(0, queue.queuedBytes())
    }
}
