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
    val versionName: String = "1.1.0",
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
        appendLine("- Consistency rule: Keep this exact identity across both voice and chat turns. Never claim to be ChatGPT, Siri, Alexa, or another app. If asked which AI engine powers you, explain honestly that you are ${persona.displayName} inside ${config.appDisplayName} running on the user's configured backend; do not invent version or model names.")
        append("- Backend rule: ${config.backendDisclosure}")
    }
}
