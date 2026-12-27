package org.nayagram.mirahai.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Opt-in, on-device store for user-controlled Mirah AI memory notes. */
class MirahMemoryStore(context: Context) {
    data class MemoryNote(
        val id: String,
        val text: String,
        val createdAt: Long
    )

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _memoryEnabledFlow = MutableStateFlow(isMemoryEnabled())
    val memoryEnabledFlow: StateFlow<Boolean> = _memoryEnabledFlow.asStateFlow()

    private val _notesFlow = MutableStateFlow(loadNotesInternal())
    val notesFlow: StateFlow<List<MemoryNote>> = _notesFlow.asStateFlow()

    fun isMemoryEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setMemoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _memoryEnabledFlow.value = enabled
    }

    fun getNotes(): List<MemoryNote> = _notesFlow.value

    fun addNote(rawText: String, explicitSensitiveConsent: Boolean = false): MemoryPolicy.SaveResult {
        val current = _notesFlow.value
        val result = MemoryPolicy.validateMemoryNote(
            memoryEnabled = isMemoryEnabled(),
            existingCount = current.size,
            rawText = rawText,
            explicitSensitiveConsent = explicitSensitiveConsent
        )
        if (result is MemoryPolicy.SaveResult.Allowed) {
            val updated = listOf(
                MemoryNote(
                    id = UUID.randomUUID().toString(),
                    text = result.normalizedText,
                    createdAt = System.currentTimeMillis()
                )
            ) + current
            persistNotes(updated)
        }
        return result
    }

    fun deleteNote(noteId: String) {
        val updated = _notesFlow.value.filterNot { it.id == noteId }
        persistNotes(updated)
    }

    fun clearAll() {
        prefs.edit().remove(KEY_NOTES).apply()
        _notesFlow.value = emptyList()
    }

    fun buildPromptContext(): String {
        if (!isMemoryEnabled()) return ""
        val notes = _notesFlow.value
        if (notes.isEmpty()) return ""
        return notes.joinToString("\n") { "- ${it.text}" }
    }

    private fun loadNotesInternal(): List<MemoryNote> {
        val raw = prefs.getString(KEY_NOTES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<MemoryNote>>() {}.type
            gson.fromJson<List<MemoryNote>>(raw, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun persistNotes(notes: List<MemoryNote>) {
        prefs.edit().putString(KEY_NOTES, gson.toJson(notes)).apply()
        _notesFlow.value = notes
    }

    companion object {
        private const val PREFS_NAME = "mirah_user_memory"
        private const val KEY_ENABLED = "memory_enabled"
        private const val KEY_NOTES = "memory_notes_json"
    }
}
