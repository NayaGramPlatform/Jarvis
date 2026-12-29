package org.nayagram.mirahai.data

/**
 * Configurable Home Control modules supporting drag-and-drop reordering,
 * visibility toggles, compact/regular sizing, and persistent serialization.
 */
enum class DashboardModuleId(
    val title: String,
    val subtitle: String,
    val defaultVisible: Boolean = true
) {
    CHARACTER_PANEL("Character Panel", "Mirah AI portrait & live stage", true),
    SYSTEM_STATUS("System Status", "Voice state, active waveform & task status", true),
    VOICE_ORBIT("Voice Orbit", "Interactive 3D orbital voice core", true),
    AI_CONNECTION("AI Connection Status", "Connected provider & vault lock summary", true),
    QUICK_ACTIONS("Quick Actions", "Assistants, Chat, Themes & Profile row", true),
    FREQUENT_CONTROLS("Frequently Used Controls", "Neural Memory 3D brain & voice switcher", true);

    companion object {
        fun fromId(raw: String): DashboardModuleId? =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
    }
}

data class DashboardModuleState(
    val id: DashboardModuleId,
    val visible: Boolean = id.defaultVisible,
    val compact: Boolean = false
)

object DashboardLayoutSerializer {
    fun defaultLayout(): List<DashboardModuleState> =
        DashboardModuleId.entries.map { DashboardModuleState(id = it, visible = it.defaultVisible, compact = false) }

    fun encode(items: List<DashboardModuleState>): String =
        items.joinToString(";") { "${it.id.name}:${if (it.visible) 1 else 0}:${if (it.compact) 1 else 0}" }

    fun decode(raw: String?): List<DashboardModuleState> {
        if (raw.isNullOrBlank()) return defaultLayout()
        val parsed = LinkedHashMap<DashboardModuleId, DashboardModuleState>()
        raw.split(';').forEach { token ->
            val parts = token.split(':')
            if (parts.isNotEmpty()) {
                val id = DashboardModuleId.fromId(parts[0]) ?: return@forEach
                val visible = parts.getOrNull(1)?.let { it != "0" } ?: id.defaultVisible
                val compact = parts.getOrNull(2)?.let { it == "1" } ?: false
                parsed[id] = DashboardModuleState(id, visible, compact)
            }
        }
        // Guarantee all modules exist even across app upgrades.
        DashboardModuleId.entries.forEach { id ->
            parsed.putIfAbsent(id, DashboardModuleState(id))
        }
        return parsed.values.toList()
    }

    fun moveItem(items: List<DashboardModuleState>, fromIndex: Int, toIndex: Int): List<DashboardModuleState> {
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }
}
