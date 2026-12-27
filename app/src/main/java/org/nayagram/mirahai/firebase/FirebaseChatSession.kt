package org.nayagram.mirahai.firebase

import com.google.firebase.ai.Chat
import com.google.firebase.ai.type.content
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
 * Persistence/export are handled by ChatHistoryStore.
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

    /**
     * Streams a response grounded on an attached image, screenshot, PDF, or text file.
     * Callers must validate MIME type and size with AttachmentValidator beforehand.
     */
    fun streamAttachment(
        prompt: String,
        bytes: ByteArray,
        mimeType: String
    ): Flow<String> {
        require(bytes.isNotEmpty()) { "Attachment must not be empty." }
        require(mimeType.isNotBlank()) { "Attachment MIME type must not be blank." }
        val effectivePrompt = prompt.trim().ifBlank {
            "Analyze this attachment clearly in the same language as my preference (Bengali or English)."
        }
        val payload = content("user") {
            inlineData(bytes, mimeType)
            text(effectivePrompt)
        }
        return flow {
            requestMutex.withLock {
                chat.sendMessageStream(payload).collect { response ->
                    response.text
                        ?.takeIf { it.isNotBlank() }
                        ?.let { emit(it) }
                }
            }
        }
    }
}
