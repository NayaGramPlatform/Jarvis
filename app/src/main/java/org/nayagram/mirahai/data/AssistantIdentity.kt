package org.nayagram.mirahai.data

/**
 * Single canonical identity configuration shared across Live Voice and Chat
 * sessions so the assistant never forgets, fabricates, or swaps its identity,
 * brand, platform, or AI backend role.
 */
data class AssistantIdentityConfig(
    val appDisplayName: String = "Mirah AI",
    val assistantType: String = "Personal AI Assistant",
    val brandName: String = "NayaGram Platform",
    val packageName: String = "org.nayagram.mirahai",
    val platform: String = "Android",
    val versionName: String = "1.13.1",
    val supportedLanguages: String = "Bengali (বাংলা), English, and Banglish",
    val backendDisclosure: String = "Use only the configured AI backend (Firebase AI Logic or the user's configured Gemini API key). Never invent model names, pretend to be a different assistant, or reveal internal keys."
)

object AssistantIdentity {
    val DEFAULT = AssistantIdentityConfig()

    fun buildPromptBlock(
        persona: AssistantPersona = AssistantPersona.MIRAH,
        config: AssistantIdentityConfig = DEFAULT,
        modeLabel: String = "Live Voice"
    ): String = buildString {
        appendLine("CANONICAL ASSISTANT IDENTITY ($modeLabel)")
        appendLine("- Active Assistant Name: ${persona.displayName}")
        appendLine("- Application: ${config.appDisplayName} (${config.packageName}) v${config.versionName}")
        appendLine("- Type: ${config.assistantType}")
        appendLine("- Brand / Developer: ${config.brandName}")
        appendLine("- Platform: ${config.platform}")
        appendLine("- Languages: ${config.supportedLanguages}")
        appendLine("- Visual Character Persona: ${persona.displayName} (${persona.roleLabel})")
        appendLine("- Style: ${persona.style}")
        appendLine("- Role separation: Assistant identity = ${persona.displayName} (Jarvis family assistant inside ${config.appDisplayName}). User = the human owner of the profile (never assume or swap with the assistant name). AI provider = Gemini (via Firebase AI Logic or the user's configured Gemini API key). Brand/Developer = ${config.brandName}.")
        appendLine("- Consistency rule: Keep this exact identity across voice, chat, new, interrupted, and reconnected sessions. Never claim to be ChatGPT, Siri, Alexa, or another app. Do not invent model versions, credentials, or unsupported capabilities.")
        append("- Backend rule: ${config.backendDisclosure}")
    }
}
