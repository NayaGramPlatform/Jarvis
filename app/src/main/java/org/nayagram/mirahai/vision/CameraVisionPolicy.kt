package org.nayagram.mirahai.vision

import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona

/**
 * Pure JVM policy & prompt helpers for Mirah AI's Camera Vision screen (Phase 13).
 *
 * Guarantees:
 * - Explicit privacy disclosure (frames are sent ONLY when the user taps Capture & Ask).
 * - Strict separation of observed facts vs inferred interpretations vs uncertain details.
 * - Consistent persona identity across Mirah AI, Maya AI, and Azir AI.
 * - Ready-to-tap Bengali & English quick prompts.
 */
object CameraVisionPolicy {

    data class QuickPrompt(val label: String, val query: String, val isBengali: Boolean)

    const val MAX_IMAGE_DIMENSION_PX = 1024
    const val JPEG_QUALITY = 75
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

    fun buildSystemPrompt(persona: AssistantPersona = AssistantPersona.MIRAH): String = buildString {
        appendLine(AssistantIdentity.buildPromptBlock(persona = persona, modeLabel = "Camera Vision"))
        appendLine()
        appendLine("CAMERA VISION ACCURACY RULES")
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
}
