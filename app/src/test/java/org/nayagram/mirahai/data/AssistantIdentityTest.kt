package org.nayagram.mirahai.data

import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.firebase.FirebaseGeminiClient
import org.nayagram.mirahai.live.PromptBuilder

class AssistantIdentityTest {
    @Test
    fun canonicalIdentityIsConsistentAcrossVoiceAndChatPrompts() {
        val voice = PromptBuilder.build(
            userName = "Rahim",
            language = "auto",
            persona = AssistantPersona.MIRAH
        )
        val chat = FirebaseGeminiClient.buildChatSystemPrompt(
            userName = "Rahim",
            languagePreference = "auto",
            persona = AssistantPersona.MIRAH
        )
        listOf(
            "CANONICAL ASSISTANT IDENTITY",
            "Active Assistant Name: MIRAH AI",
            "Mirah AI (org.nayagram.mirahai) v1.1.0",
            "NayaGram Platform",
            "Personal AI Assistant",
            "Never claim to be ChatGPT, Siri, Alexa"
        ).forEach { expected ->
            assertTrue("Voice prompt missing '$expected'", voice.contains(expected))
            assertTrue("Chat prompt missing '$expected'", chat.contains(expected))
        }
    }

    @Test
    fun personaSwitchUpdatesCanonicalIdentityInBothModes() {
        val voice = PromptBuilder.build(userName = "", language = "en", persona = AssistantPersona.AZIR)
        val chat = FirebaseGeminiClient.buildChatSystemPrompt(persona = AssistantPersona.AZIR)
        assertTrue(voice.contains("Active Assistant Name: AZIR AI"))
        assertTrue(chat.contains("Active Assistant Name: AZIR AI"))
    }
}
