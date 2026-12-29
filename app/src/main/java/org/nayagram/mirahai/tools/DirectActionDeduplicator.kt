package org.nayagram.mirahai.tools

import java.security.MessageDigest

/**
 * Pure JVM task-scoped deduplication and recipient-classification helpers
 * backing DirectTools so duplicate drafts, comments, and calls are blocked
 * deterministically and tested under JVM unit tests.
 */
class DirectActionDeduplicator {
    private val calledContacts = HashSet<String>()
    private val preparedMessages = HashSet<String>()
    private val preparedComments = HashSet<String>()

    @Synchronized
    fun reset() {
        calledContacts.clear()
        preparedMessages.clear()
        preparedComments.clear()
    }

    @Synchronized
    fun hasCalled(phoneOrId: String): Boolean = normalizePhoneKey(phoneOrId) in calledContacts

    @Synchronized
    fun markCalled(phoneOrId: String) {
        calledContacts.add(normalizePhoneKey(phoneOrId))
    }

    @Synchronized
    fun hasPreparedMessage(channel: String, recipient: String, body: String): Boolean =
        messageKey(channel, recipient, body) in preparedMessages

    @Synchronized
    fun markPreparedMessage(channel: String, recipient: String, body: String) {
        preparedMessages.add(messageKey(channel, recipient, body))
    }

    @Synchronized
    fun hasPreparedComment(platform: String, text: String): Boolean =
        commentKey(platform, text) in preparedComments

    @Synchronized
    fun markPreparedComment(platform: String, text: String) {
        preparedComments.add(commentKey(platform, text))
    }

    private fun messageKey(channel: String, recipient: String, body: String): String =
        "${channel.trim().lowercase()}|${normalizePhoneKey(recipient)}|${sha256(body.trim())}"

    private fun commentKey(platform: String, text: String): String =
        "${platform.trim().lowercase()}|${sha256(text.trim())}"

    companion object {
        fun normalizePhoneKey(input: String): String {
            val digits = input.filter { it.isDigit() || it == '+' }
            return if (digits.length >= 5) digits else input.trim().lowercase()
        }

        /**
         * Returns true only when the input looks like a dialable phone number
         * (>= 5 digits / '+'). Contact names containing digits like "Rahim 2"
         * or "Office 1" still return false so READ_CONTACTS is requested.
         */
        fun isLikelyPhoneNumber(input: String): Boolean =
            input.filter { it.isDigit() || it == '+' }.length >= 5

        fun isValidWhatsAppPhone(input: String): Boolean =
            input.filter(Char::isDigit).length >= 6

        private fun sha256(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
