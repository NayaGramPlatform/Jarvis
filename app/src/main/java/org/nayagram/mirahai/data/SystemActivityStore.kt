package org.nayagram.mirahai.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

enum class ActivityCategory(val label: String) {
    VOICE("Voice"),
    ACTION("Action"),
    PERMISSION("Permission"),
    RECOVERY("Recovery"),
    BROWSER("Browser"),
    CAMERA("Camera"),
    PROFILE("Profile"),
    SYSTEM("System")
}

enum class ActivityStatus(val label: String) {
    STARTED("Started"),
    WAITING_CONFIRMATION("Waiting for confirmation"),
    RECOVERING("Recovering"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
    INFO("Info")
}

/**
 * Concise, privacy-safe summary of a real application event shown in the
 * Real-Time System Activity Panel. Never holds raw prompts, private messages,
 * API keys, passwords, OTPs, or hidden model reasoning.
 */
data class SystemActivityEvent(
    val id: Long,
    val timestampMs: Long,
    val category: ActivityCategory,
    val status: ActivityStatus,
    val title: String,
    val detail: String = ""
)

object ActivityEventSanitizer {
    private val API_KEY_REGEX = Regex("""(AIza[0-9A-Za-z_\-]{12,}|ghp_[0-9A-Za-z]{12,}|github_pat_[0-9A-Za-z_]{12,}|sk-[0-9A-Za-z_\-]{12,})""")
    private val SENSITIVE_KV_REGEX = Regex("""(?i)\b(password|passwd|passcode|pin|otp|cvv|cvc|token|secret|api[_\s]?key)\b\s*[:=]\s*\S+""")
    private val CARD_REGEX = Regex("""\b(?:\d[ -]*?){13,19}\b""")

    fun sanitize(raw: String?, maxChars: Int = 140): String {
        val text = raw
            .orEmpty()
            .replace(API_KEY_REGEX, "[redacted]")
            .replace(SENSITIVE_KV_REGEX, "$1=[redacted]")
            .replace(CARD_REGEX, "[redacted-number]")
            .replace(Regex("""\s+"""), " ")
            .filterNot { it.isISOControl() }
            .trim()
        return if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"
    }
}

/** Bounded thread-safe in-memory feed of real Mirah AI events. */
class SystemActivityStore(private val maxEvents: Int = DEFAULT_MAX_EVENTS) {
    private val idCounter = AtomicLong(1L)
    private val lock = Any()
    private val _events = MutableStateFlow<List<SystemActivityEvent>>(emptyList())
    val eventsFlow: StateFlow<List<SystemActivityEvent>> = _events.asStateFlow()

    fun record(
        category: ActivityCategory,
        status: ActivityStatus,
        title: String,
        detail: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ): SystemActivityEvent {
        val event = SystemActivityEvent(
            id = idCounter.getAndIncrement(),
            timestampMs = timestampMs,
            category = category,
            status = status,
            title = ActivityEventSanitizer.sanitize(title, maxChars = 72).ifBlank { category.label },
            detail = ActivityEventSanitizer.sanitize(detail, maxChars = 140)
        )
        synchronized(lock) {
            val updated = ArrayList<SystemActivityEvent>(minOf(_events.value.size + 1, maxEvents))
            updated.add(event)
            for (existing in _events.value) {
                if (updated.size >= maxEvents) break
                updated.add(existing)
            }
            _events.value = updated
        }
        return event
    }

    fun snapshot(): List<SystemActivityEvent> = _events.value

    fun clear() {
        synchronized(lock) {
            _events.value = emptyList()
        }
    }

    companion object {
        const val DEFAULT_MAX_EVENTS = 60
    }
}
