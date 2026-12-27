package org.nayagram.mirahai.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/** Private, on-device archive of Mirah AI text conversations. */
class ChatHistoryStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    data class Message(
        val id: Long,
        val conversationId: String,
        val role: String,
        val content: String,
        val createdAt: Long
    )

    data class ConversationSummary(
        val id: String,
        val lastMessage: String,
        val updatedAt: Long,
        val messageCount: Int
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGES (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_CONVERSATION_ID TEXT NOT NULL,
                $COLUMN_ROLE TEXT NOT NULL,
                $COLUMN_CONTENT TEXT NOT NULL,
                $COLUMN_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_chat_conversation ON $TABLE_MESSAGES($COLUMN_CONVERSATION_ID, $COLUMN_ID)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Keep existing messages; future schema changes must use additive migrations.
    }

    suspend fun latestConversationId(): String? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT $COLUMN_CONVERSATION_ID FROM $TABLE_MESSAGES ORDER BY $COLUMN_ID DESC LIMIT 1",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    suspend fun newConversationId(): String = withContext(Dispatchers.Default) {
        UUID.randomUUID().toString()
    }

    suspend fun listConversations(): List<ConversationSummary> = withContext(Dispatchers.IO) {
        val result = ArrayList<ConversationSummary>()
        readableDatabase.rawQuery(
            """
            SELECT conversation_id,
                   (SELECT content FROM $TABLE_MESSAGES latest
                    WHERE latest.conversation_id = grouped.conversation_id
                    ORDER BY _id DESC LIMIT 1) AS last_message,
                   MAX(created_at) AS updated_at,
                   COUNT(*) AS message_count
            FROM $TABLE_MESSAGES grouped
            GROUP BY conversation_id
            ORDER BY MAX(created_at) DESC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ConversationSummary(
                    id = cursor.getString(0),
                    lastMessage = cursor.getString(1),
                    updatedAt = cursor.getLong(2),
                    messageCount = cursor.getInt(3)
                )
            }
        }
        result
    }

    suspend fun deleteConversation(conversationId: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete(
            TABLE_MESSAGES,
            "$COLUMN_CONVERSATION_ID = ?",
            arrayOf(conversationId)
        )
    }

    suspend fun loadMessages(conversationId: String): List<Message> =
        withContext(Dispatchers.IO) {
            val result = ArrayList<Message>()
            readableDatabase.query(
                TABLE_MESSAGES,
                arrayOf(COLUMN_ID, COLUMN_CONVERSATION_ID, COLUMN_ROLE, COLUMN_CONTENT, COLUMN_CREATED_AT),
                "$COLUMN_CONVERSATION_ID = ?",
                arrayOf(conversationId),
                null,
                null,
                "$COLUMN_ID ASC"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result += Message(
                        id = cursor.getLong(0),
                        conversationId = cursor.getString(1),
                        role = cursor.getString(2),
                        content = cursor.getString(3),
                        createdAt = cursor.getLong(4)
                    )
                }
            }
            result
        }

    suspend fun saveMessage(conversationId: String, role: String, content: String) =
        withContext(Dispatchers.IO) {
            require(role == ROLE_USER || role == ROLE_ASSISTANT) { "Unsupported chat role." }
            require(content.isNotBlank()) { "Chat message must not be blank." }
            require(content.length <= MAX_MESSAGE_CHARS) { "Chat message is too long to archive." }

            val values = ContentValues().apply {
                put(COLUMN_CONVERSATION_ID, conversationId)
                put(COLUMN_ROLE, role)
                put(COLUMN_CONTENT, content)
                put(COLUMN_CREATED_AT, System.currentTimeMillis())
            }
            writableDatabase.insertOrThrow(TABLE_MESSAGES, null, values)
        }

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"
        private const val DATABASE_NAME = "mirah_chat_history.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_MESSAGES = "chat_messages"
        private const val COLUMN_ID = "_id"
        private const val COLUMN_CONVERSATION_ID = "conversation_id"
        private const val COLUMN_ROLE = "role"
        private const val COLUMN_CONTENT = "content"
        private const val COLUMN_CREATED_AT = "created_at"
        private const val MAX_MESSAGE_CHARS = 40_000
    }
}
