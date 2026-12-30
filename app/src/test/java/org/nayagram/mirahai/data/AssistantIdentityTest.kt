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
            persona = AssistantPersona.MIRAH,
            userSkillsContext = "Prefer full Bengali stories."
        )
        val chat = FirebaseGeminiClient.buildChatSystemPrompt(
            userName = "Rahim",
            languagePreference = "auto",
            persona = AssistantPersona.MIRAH,
            userSkillsContext = "Prefer full Bengali stories."
        )
        listOf(
            "CANONICAL ASSISTANT IDENTITY",
            "Active Assistant Name: MIRAH AI",
            "Mirah AI (org.nayagram.mirahai) v1.10.1",
            "NayaGram Platform",
            "Personal AI Assistant",
            "AI provider = Gemini",
            "Never claim to be ChatGPT, Siri, Alexa",
            "Prefer full Bengali stories."
        ).forEach { expected ->
            assertTrue("Voice prompt missing '$expected'", voice.contains(expected))
            assertTrue("Chat prompt missing '$expected'", chat.contains(expected))
        }
        assertTrue("Voice prompt must explicitly allow full stories", voice.contains("COMPLETE, engaging, rich response"))
        assertTrue("Chat prompt must explicitly allow full stories", chat.contains("complete beginning-to-end answer"))
    }

    @Test
    fun personaSwitchUpdatesCanonicalIdentityInBothModes() {
        val voice = PromptBuilder.build(userName = "", language = "en", persona = AssistantPersona.AZIR)
        val chat = FirebaseGeminiClient.buildChatSystemPrompt(persona = AssistantPersona.AZIR)
        assertTrue(voice.contains("Active Assistant Name: AZIR AI"))
        assertTrue(chat.contains("Active Assistant Name: AZIR AI"))
    }

    @Test
    fun enforcesUserVsAssistantSeparationAndPreservesBengaliName() {
        val bnName = MemoryPolicy.sanitizeUserName("রহিম উদ্দিন")
        assertTrue(bnName == "রহিম উদ্দিন")

        val voiceSet = PromptBuilder.build(userName = bnName, language = "bn", persona = AssistantPersona.MIRAH)
        val chatSet = FirebaseGeminiClient.buildChatSystemPrompt(userName = bnName, languagePreference = "bn", persona = AssistantPersona.MIRAH)
        assertTrue(voiceSet.contains("User = the human owner of the profile"))
        assertTrue(voiceSet.contains("রহিম উদ্দিন"))
        assertTrue(chatSet.contains("distinct from assistant identity"))
        assertTrue(chatSet.contains("রহিম উদ্দিন"))

        val voiceBlank = PromptBuilder.build(userName = "", language = "auto", persona = AssistantPersona.MIRAH)
        val chatBlank = FirebaseGeminiClient.buildChatSystemPrompt(userName = "", languagePreference = "auto", persona = AssistantPersona.MIRAH)
        assertTrue(voiceBlank.contains("do not invent or guess the user's name"))
        assertTrue(chatBlank.contains("do not invent or guess the user's name"))
    }
}
