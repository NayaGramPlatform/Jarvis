package org.nayagram.mirahai.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nayagram.mirahai.chat.ConversationTitleFormatter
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
        val title: String,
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
        createTitlesTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive migration only: keep all existing messages intact.
        if (oldVersion < 2) {
            createTitlesTable(db)
        }
    }

    private fun createTitlesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_TITLES (
                $COLUMN_CONVERSATION_ID TEXT PRIMARY KEY,
                $COLUMN_TITLE TEXT NOT NULL,
                $COLUMN_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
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
            SELECT grouped.conversation_id,
                   titles.$COLUMN_TITLE AS custom_title,
                   (SELECT content FROM $TABLE_MESSAGES latest
                    WHERE latest.conversation_id = grouped.conversation_id
                    ORDER BY _id DESC LIMIT 1) AS last_message,
                   MAX(grouped.created_at) AS updated_at,
                   COUNT(*) AS message_count
            FROM $TABLE_MESSAGES grouped
            LEFT JOIN $TABLE_TITLES titles
              ON titles.$COLUMN_CONVERSATION_ID = grouped.conversation_id
            GROUP BY grouped.conversation_id
            ORDER BY MAX(grouped.created_at) DESC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val customTitle = if (cursor.isNull(1)) null else cursor.getString(1)
                val lastMessage = cursor.getString(2).orEmpty()
                result += ConversationSummary(
                    id = id,
                    title = ConversationTitleFormatter.displayTitle(customTitle, lastMessage),
                    lastMessage = lastMessage,
                    updatedAt = cursor.getLong(3),
                    messageCount = cursor.getInt(4)
                )
            }
        }
        result
    }

    suspend fun renameConversation(conversationId: String, rawTitle: String) =
        withContext(Dispatchers.IO) {
            val cleaned = ConversationTitleFormatter.sanitizeCustomTitle(rawTitle)
            if (cleaned.isEmpty()) {
                writableDatabase.delete(
                    TABLE_TITLES,
                    "$COLUMN_CONVERSATION_ID = ?",
                    arrayOf(conversationId)
                )
                return@withContext
            }
            val values = ContentValues().apply {
                put(COLUMN_CONVERSATION_ID, conversationId)
                put(COLUMN_TITLE, cleaned)
                put(COLUMN_UPDATED_AT, System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict(
                TABLE_TITLES,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }

    suspend fun deleteConversation(conversationId: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete(
            TABLE_MESSAGES,
            "$COLUMN_CONVERSATION_ID = ?",
            arrayOf(conversationId)
        )
        writableDatabase.delete(
            TABLE_TITLES,
            "$COLUMN_CONVERSATION_ID = ?",
            arrayOf(conversationId)
        )
    }

    suspend fun deleteAllConversations() = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_MESSAGES, null, null)
            db.delete(TABLE_TITLES, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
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
        private const val DATABASE_VERSION = 2
        private const val TABLE_MESSAGES = "chat_messages"
        private const val TABLE_TITLES = "conversation_titles"
        private const val COLUMN_ID = "_id"
        private const val COLUMN_CONVERSATION_ID = "conversation_id"
        private const val COLUMN_ROLE = "role"
        private const val COLUMN_CONTENT = "content"
        private const val COLUMN_CREATED_AT = "created_at"
        private const val COLUMN_TITLE = "title"
        private const val COLUMN_UPDATED_AT = "updated_at"
        private const val MAX_MESSAGE_CHARS = 40_000
    }
}
