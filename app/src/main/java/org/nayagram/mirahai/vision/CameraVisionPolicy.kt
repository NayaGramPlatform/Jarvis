package org.nayagram.mirahai.vision

import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona
import java.util.Locale

/**
 * Pure JVM policy, truthful lifecycle states, stale-result guard, voice-camera routing,
 * & prompt helpers for Mirah AI's Camera Vision screen (Phases 13, 22 & 23).
 *
 * Guarantees:
 * - Explicit privacy disclosure (frames are sent ONLY when the user triggers Capture & Ask).
 * - Never pretends a preview frame was analyzed or mixes stale capture results.
 * - Strict separation of observed facts vs inferred interpretations vs uncertain details.
 * - Consistent persona identity across Mirah AI, Maya AI, and Azir AI.
 */
object CameraVisionPolicy {

    data class QuickPrompt(val label: String, val query: String, val isBengali: Boolean)

    enum class VisionStatus(val englishLabel: String, val bengaliLabel: String) {
        PERMISSION_NEEDED("CAMERA PERMISSION REQUIRED", "ক্যামেরা অনুমতি প্রয়োজন"),
        INITIALIZING("Starting camera…", "ক্যামেরা চালু হচ্ছে…"),
        PREVIEW_READY("CAMERA READY", "ক্যামেরা প্রস্তুত · প্রিভিউ (Ask ট্যাপ করুন)"),
        CAPTURING("CAPTURING IMAGE", "ছবি তোলা হচ্ছে…"),
        IMAGE_CAPTURED("IMAGE CAPTURED", "ছবি তোলা হয়েছে"),
        SENDING("SENDING TO GEMINI", "Gemini-তে পাঠানো হচ্ছে…"),
        ANALYZING("ANALYZING IMAGE", "ছবি বিশ্লেষণ হচ্ছে…"),
        ANALYSIS_COMPLETED("ANALYSIS COMPLETE", "বিশ্লেষণ সম্পন্ন"),
        ANALYSIS_FAILED("ANALYSIS FAILED", "বিশ্লেষণ ব্যর্থ"),
        NETWORK_UNAVAILABLE("NETWORK UNAVAILABLE", "ইন্টারনেট সংযোগ নেই"),
        NO_USABLE_IMAGE("No usable image", "ব্যবহারযোগ্য ছবি পাওয়া যায়নি"),
        PAUSED("Camera paused", "ক্যামেরা বিরতি")
    }

    /** Redacted request metadata safe to show in UI & Activity Log (never contains keys or image bytes). */
    data class VisionRequestMeta(
        val captureSeqId: Long = 0L,
        val timestampMs: Long = 0L,
        val lensLabel: String = "",
        val mimeType: String = "image/jpeg",
        val widthPx: Int = 0,
        val heightPx: Int = 0,
        val imageBytes: Int = 0,
        val modelUsed: String = "",
        val httpCode: Int? = null,
        val latencyMs: Long = 0L,
        val triedModels: List<String> = emptyList()
    ) {
        fun formatCompactSummary(): String = buildString {
            if (captureSeqId > 0L) append("#$captureSeqId")
            if (widthPx > 0 && heightPx > 0) {
                if (isNotEmpty()) append(" · ")
                append("${widthPx}×$heightPx")
            }
            if (imageBytes > 0) {
                if (isNotEmpty()) append(" · ")
                val kb = (imageBytes / 1024).coerceAtLeast(1)
                append("${kb}KB $mimeType")
            }
            if (modelUsed.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(modelUsed)
            }
            if (httpCode != null) {
                if (isNotEmpty()) append(" · ")
                append("HTTP $httpCode")
            }
            if (latencyMs > 0L) {
                if (isNotEmpty()) append(" · ")
                append("${latencyMs}ms")
            }
        }
    }

    const val MAX_IMAGE_DIMENSION_PX = 1024
    const val JPEG_QUALITY = 80
    const val PRIVACY_NOTICE =
        "Camera stays on-device until you tap Capture & Ask. Only the single captured snapshot is sent to Gemini AI for analysis."

    val QUICK_PROMPTS: List<QuickPrompt> = listOf(
        QuickPrompt("এটি কী?", "এই ছবিতে কী দেখা যাচ্ছে সংক্ষেপে স্পষ্ট করে বলো।", true),
        QuickPrompt("লেখা পড়ুন", "এই ছবিতে থাকা সব লেখা হুবহু পড়ে দাও।", true),
        QuickPrompt("ব্যাখ্যা করুন", "ছবিটি দেখে যা স্পষ্ট বোঝা যাচ্ছে এবং যা অনুমান করা হচ্ছে আলাদা করে ব্যাখ্যা করো।", true),
        QuickPrompt("What is this?", "Briefly describe what is clearly visible in this photo.", false),
        QuickPrompt("Read text", "Read and transcribe all clearly visible text in this image accurately.", false),
        QuickPrompt("Describe scene", "Describe this scene, clearly separating observed facts from anything uncertain.", false)
    )

    /** Returns true when an async vision response no longer matches the active capture/camera state. */
    fun isStaleCaptureResult(
        activeSeqId: Long,
        resultSeqId: Long,
        cameraActive: Boolean
    ): Boolean = !cameraActive || resultSeqId <= 0L || resultSeqId != activeSeqId

    /** Returns true when an `open_app` target refers to the system Camera app. */
    fun isCameraAppName(appName: String): Boolean {
        val clean = appName.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return false
        return clean == "camera" ||
            clean == "cam" ||
            clean.contains("camera") ||
            clean.contains("ক্যামেরা")
    }

    fun formatStatusLabel(
        status: VisionStatus,
        captureSeqId: Long,
        preferBengali: Boolean
    ): String {
        val base = if (preferBengali) status.bengaliLabel else status.englishLabel
        return if (status == VisionStatus.ANALYSIS_COMPLETED && captureSeqId > 0L) {
            "$base · #$captureSeqId"
        } else {
            base
        }
    }

    fun buildSystemPrompt(persona: AssistantPersona = AssistantPersona.MIRAH): String = buildString {
        appendLine(AssistantIdentity.buildPromptBlock(persona = persona, modeLabel = "Camera Vision"))
        appendLine()
        appendLine("CAMERA VISION ACCURACY RULES")
        appendLine("- Answer ONLY based on the single newly captured image attached to this request. Ignore any earlier scenes or assumptions.")
        appendLine("- Answer clearly in the same language as the user's question (Bengali or English).")
        appendLine("- Clearly distinguish:")
        appendLine("  1. Observed: directly and clearly visible in the photo.")
        appendLine("  2. Inferred: likely meaning or context based on what is visible.")
        appendLine("  3. Uncertain: blurry, cut off, dark, or unreadable details — say honestly that you cannot confirm.")
        appendLine("- Never hallucinate hidden text, brand names, prices, medical diagnoses, or identities.")
        append("- Keep answers crisp, helpful, and easy to scan on a phone screen.")
    }

    fun normalizeUserQuery(raw: String, preferBengali: Boolean): String {
        val cleaned = raw.trim()
        if (cleaned.isNotEmpty()) return cleaned
        return if (preferBengali) {
            "এই ছবিতে কী দেখা যাচ্ছে স্পষ্ট করে বলো।"
        } else {
            "Describe what is clearly visible in this image."
        }
    }

    fun sanitizeVisionResponse(raw: String): String {
        val cleaned = raw.trim()
        return if (cleaned.isNotEmpty()) {
            cleaned
        } else {
            "Could not clearly analyze this image. Try better lighting or hold the camera steady."
        }
    }

    const val PROVIDER_DIRECT_GEMINI = "DirectGeminiREST"
    private val TRACE_API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_\-]{20,}""")
    private val TRACE_BEARER_REGEX = Regex("""(?i)bearer\s+[A-Za-z0-9._\-]+""")

    enum class VisionStage {
        CAPTURE_START,
        IMAGE_ENCODED,
        REQUEST_SENDING,
        RESPONSE_RECEIVED,
        REQUEST_FAILED,
        CANCELLED,
        NETWORK_BLOCKED,
        NO_USABLE_IMAGE
    }

    /**
     * Redacted, secret-free structured trace entry for Camera Vision requests (Phase 24).
     * Never stores API keys, authorization headers, or raw image bytes.
     */
    data class VisionTraceEntry(
        val requestId: String,
        val timestampMs: Long,
        val provider: String = PROVIDER_DIRECT_GEMINI,
        val model: String = "",
        val httpStatus: Int? = null,
        val requestStage: VisionStage,
        val responseStage: VisionStage? = null,
        val imageBytes: Int = 0,
        val mimeType: String = "image/jpeg",
        val latencyMs: Long = 0L,
        val sanitizedError: String = ""
    ) {
        fun toSafeLogLine(): String {
            val safeErr = sanitizeTraceText(sanitizedError).take(140)
            return buildString {
                append("req=").append(requestId)
                append(" ts=").append(timestampMs)
                append(" provider=").append(provider)
                if (model.isNotBlank()) append(" model=").append(model)
                if (httpStatus != null) append(" http=").append(httpStatus)
                append(" reqStage=").append(requestStage.name)
                if (responseStage != null) append(" respStage=").append(responseStage.name)
                if (imageBytes > 0) append(" bytes=").append(imageBytes).append(" mime=").append(mimeType)
                if (latencyMs > 0L) append(" ms=").append(latencyMs)
                if (safeErr.isNotBlank()) append(" err=").append(safeErr)
            }
        }
    }

    fun sanitizeTraceText(raw: String): String = raw
        .replace(TRACE_API_KEY_REGEX, "[REDACTED_KEY]")
        .replace(TRACE_BEARER_REGEX, "Bearer [REDACTED]")
        .replace("\n", " ")
        .replace("\r", " ")
        .trim()

    /** Bounded thread-safe ring buffer of safe Vision diagnostic trace records. */
    class VisionTraceLog(private val maxEntries: Int = 20) {
        private val lock = Any()
        private val entries = ArrayDeque<VisionTraceEntry>()

        fun record(entry: VisionTraceEntry): VisionTraceEntry {
            val safe = entry.copy(sanitizedError = sanitizeTraceText(entry.sanitizedError).take(160))
            synchronized(lock) {
                if (entries.size >= maxEntries) entries.removeFirst()
                entries.addLast(safe)
            }
            return safe
        }

        fun snapshot(): List<VisionTraceEntry> = synchronized(lock) { entries.toList() }

        fun latestSummary(): String = synchronized(lock) { entries.lastOrNull()?.toSafeLogLine().orEmpty() }

        fun clear() {
            synchronized(lock) { entries.clear() }
        }
    }
}
