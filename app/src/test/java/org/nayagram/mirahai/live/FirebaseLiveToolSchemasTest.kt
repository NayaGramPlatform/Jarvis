package org.nayagram.mirahai.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseLiveToolSchemasTest {

    @Test
    fun declarationsMatchLegacyToolDeclarationsExactly() {
        val legacyArray = ToolDeclarations.buildFunctionDeclarations()
        val firebaseDecls = FirebaseLiveToolSchemas.buildDeclarations()

        assertEquals("Tool count must match 1:1", 16, legacyArray.size())
        assertEquals("Firebase tool count must match legacy", legacyArray.size(), firebaseDecls.size)

        val firebaseByName = firebaseDecls.associateBy { it.name }

        for (i in 0 until legacyArray.size()) {
            val legacyObj = legacyArray[i].asJsonObject
            val name = legacyObj.get("name").asString
            val desc = legacyObj.get("description").asString

            val fbDecl = firebaseByName[name]
            assertTrue("Missing Firebase declaration for $name", fbDecl != null)
            assertEquals("Description mismatch for $name", desc, fbDecl!!.description)

            val legacyParams = legacyObj.getAsJsonObject("parameters")
            val legacyProps = legacyParams?.getAsJsonObject("properties")
            val expectedParamNames = legacyProps?.keySet()?.toSet() ?: emptySet()
            assertEquals("Parameter keys mismatch for $name", expectedParamNames, fbDecl.parameters.keys)

            val expectedRequired = legacyParams?.getAsJsonArray("required")
                ?.map { it.asString }
                ?.toSet()
                ?: emptySet()
            val expectedOptional = expectedParamNames - expectedRequired
            assertEquals(
                "Optional parameters mismatch for $name",
                expectedOptional,
                fbDecl.optionalParameters.toSet()
            )
        }
    }

    @Test
    fun setVoiceDeclaresAllEightBuiltInVoices() {
        val setVoice = FirebaseLiveToolSchemas.buildDeclarations().first { it.name == "set_voice" }
        val voiceSchema = setVoice.parameters.getValue("name")
        assertEquals(
            listOf("Aoede", "Charon", "Kore", "Fenrir", "Puck", "Leda", "Orus", "Zephyr"),
            voiceSchema.enum
        )
    }
}
