package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AssistantPersonaTest {

    @Test
    fun mirahAiIsFirstInPersonaList() {
        assertEquals(AssistantPersona.MIRAH, AssistantPersona.entries.first())
    }

    @Test
    fun exposesTheThreeExpectedCharacterNamesAndVoiceProfiles() {
        assertEquals("AZIR AI", AssistantPersona.AZIR.displayName)
        assertEquals("Fenrir", AssistantPersona.AZIR.voiceName)
        assertEquals("MALE ASSISTANT", AssistantPersona.AZIR.roleLabel)
        assertEquals("MIRAH AI", AssistantPersona.MIRAH.displayName)
        assertEquals("Kore", AssistantPersona.MIRAH.voiceName)
        assertEquals("FEMALE ASSISTANT", AssistantPersona.MIRAH.roleLabel)
        assertEquals("MAYA AI", AssistantPersona.JARIF.displayName)
        assertEquals("Aoede", AssistantPersona.JARIF.voiceName)
        assertEquals("FEMALE ASSISTANT", AssistantPersona.JARIF.roleLabel)
    }

    @Test
    fun preservesPreviouslySavedPersonaIdsAfterMayaRename() {
        assertEquals(AssistantPersona.JARIF, AssistantPersona.fromId("JARIF"))
        assertEquals(AssistantPersona.JARIF, AssistantPersona.fromId("jarif"))
        assertEquals(AssistantPersona.AZIR, AssistantPersona.fromId("AZIR"))
        assertEquals(AssistantPersona.MIRAH, AssistantPersona.fromId("MIRAH"))
    }

    @Test
    fun unknownPersonaIdsFallBackToMirah() {
        assertEquals(AssistantPersona.MIRAH, AssistantPersona.fromId("unknown"))
        assertEquals(AssistantPersona.MIRAH, AssistantPersona.fromId(null))
    }

    @Test
    fun allThreeCharactersHaveDistinctDisplayNamesAndVoices() {
        val personas = AssistantPersona.values()
        assertEquals(3, personas.size)
        assertEquals(3, personas.map { it.displayName }.distinct().size)
        assertEquals(3, personas.map { it.voiceName }.distinct().size)
        assertNotEquals(AssistantPersona.MIRAH.voiceName, AssistantPersona.JARIF.voiceName)
    }
}
