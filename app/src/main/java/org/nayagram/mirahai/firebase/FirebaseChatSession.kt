package org.nayagram.mirahai.firebase

import com.google.firebase.ai.Chat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One in-memory, multi-turn Firebase AI Logic conversation.
 *
 * Firebase Chat owns the successful turn history for this session. This class
 * serializes requests because the SDK rejects overlapping requests on one Chat.
 * Persistence/export are intentionally handled by a separate app data layer.
 */
class FirebaseChatSession internal constructor(
    private val chat: Chat
) {
    private val requestMutex = Mutex()

    suspend fun sendMessage(message: String): String {
        require(message.isNotBlank()) { "Message must not be blank." }
        return requestMutex.withLock {
            chat.sendMessage(message).text.orEmpty()
        }
    }

    /**
     * Emits text chunks as they arrive. The mutex remains held until collection
     * completes or is cancelled, preventing concurrent use of the same Chat.
     */
    fun streamMessage(message: String): Flow<String> {
        require(message.isNotBlank()) { "Message must not be blank." }
        return flow {
            requestMutex.withLock {
                chat.sendMessageStream(message).collect { response ->
                    response.text
                        ?.takeIf { it.isNotBlank() }
                        ?.let { emit(it) }
                }
            }
        }
    }
}
