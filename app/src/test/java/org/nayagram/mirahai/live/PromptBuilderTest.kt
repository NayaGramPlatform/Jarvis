package org.nayagram.mirahai.live

import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.data.AssistantPersona

class PromptBuilderTest {

    @Test
    fun promptUsesSelectedPersonaIdentityAndVoiceStyle() {
        val prompt = PromptBuilder.build(
            userName = "Test",
            language = "English",
            persona = AssistantPersona.AZIR
        )

        assertTrue(prompt.contains("You are AZIR AI"))
        assertTrue(prompt.contains(AssistantPersona.AZIR.style))
    }

    @Test
    fun promptExplainsExactOneTimeTrustedConfirmationForConsequentialActions() {
        val prompt = PromptBuilder.build(userName = "", language = "auto")

        assertTrue(prompt.contains("visible, one-time confirmation dialog"))
        assertTrue(prompt.contains("If approval is declined or expires"))
        assertTrue(prompt.contains("Never treat spoken acknowledgement"))
        assertTrue(prompt.contains("Never repeat a tool call while its approval is pending"))
    }

    @Test
    fun promptSeparatesToolAcknowledgementFromVerifiedTaskCompletion() {
        val prompt = PromptBuilder.build(userName = "", language = "auto")

        assertTrue(prompt.contains("screen_changed=true is not by itself proof"))
        assertTrue(prompt.contains("operation was accepted or dispatched"))
        assertTrue(prompt.contains("Never repeat a consequential action just because its outcome is uncertain"))
        assertTrue(prompt.contains("task-loop marker, never proof of completion"))
    }

    @Test
    fun promptReusesExistingSignedInSessionsWithoutRequestingUnnecessaryCredentials() {
        val prompt = PromptBuilder.build(userName = "", language = "auto")

        assertTrue(prompt.contains("Reuse the user's existing signed-in app session"))
        assertTrue(prompt.contains("Do not ask the user to log in again"))
        assertTrue(prompt.contains("session-expired"))
        assertTrue(prompt.contains("resume from the current screen"))
        assertTrue(prompt.contains("dedicated API/OAuth integration only when"))
        assertTrue(prompt.contains("does not grant permission to send messages"))
    }

    @Test
    fun promptSupportsBanglaEnglishAndBanglishAndPreservesAllPersonas() {
        val mirahPrompt = PromptBuilder.build(userName = "", language = "auto", persona = AssistantPersona.MIRAH)
        val mayaPrompt = PromptBuilder.build(userName = "", language = "auto", persona = AssistantPersona.JARIF)
        val azirPrompt = PromptBuilder.build(userName = "", language = "auto", persona = AssistantPersona.AZIR)

        assertTrue(mirahPrompt.contains("You are MIRAH AI"))
        assertTrue(mayaPrompt.contains("You are MAYA AI"))
        assertTrue(azirPrompt.contains("You are AZIR AI"))
        assertTrue(mirahPrompt.contains("Bengali (বাংলা)"))
        assertTrue(mirahPrompt.contains("Banglish"))
    }

    @Test
    fun promptIncludesRecentConversationContinuityAndHumanTone() {
        val prompt = PromptBuilder.build(
            userName = "রহিম",
            language = "bn",
            persona = AssistantPersona.MIRAH,
            recentConversation = "User: আমাকে একটি গল্প বলছিলেন\nAssistant: হ্যাঁ, আমি রাজপুত্রের গল্প বলছিলাম"
        )
        assertTrue(prompt.contains("রাজপুত্রের গল্প"))
        assertTrue(prompt.contains("Continuity rule"))
        assertTrue(prompt.contains("genuinely human, warm"))
    }
}
