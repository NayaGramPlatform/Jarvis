package org.nayagram.mirahai.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseLiveToolSchemasTest {

    @Test
    fun specsAndDeclarationsMatchLegacyToolDeclarationsExactly() {
        val legacyArray = ToolDeclarations.buildFunctionDeclarations()
        val specs = FirebaseLiveToolSchemas.buildSpecs()
        val declarations = FirebaseLiveToolSchemas.buildDeclarations()

        assertEquals("Tool count must match 24", 24, legacyArray.size())
        assertEquals("Spec count must match legacy", legacyArray.size(), specs.size)
        assertEquals("Declaration count must match spec count", specs.size, declarations.size)
        assertEquals("Tool wrapper count must be 1", 1, FirebaseLiveToolSchemas.buildTools().size)

        val specsByName = specs.associateBy { it.name }

        for (i in 0 until legacyArray.size()) {
            val legacyObj = legacyArray[i].asJsonObject
            val name = legacyObj.get("name").asString
            val desc = legacyObj.get("description").asString

            val spec = specsByName[name]
            assertTrue("Missing Firebase tool spec for $name", spec != null)
            assertEquals("Description mismatch for $name", desc, spec!!.description)

            val legacyParams = legacyObj.getAsJsonObject("parameters")
            val legacyProps = legacyParams?.getAsJsonObject("properties")
            val expectedParamNames = legacyProps?.keySet()?.toSet() ?: emptySet()
            assertEquals("Parameter keys mismatch for $name", expectedParamNames, spec.parameters.keys)

            expectedParamNames.forEach { paramName ->
                val legacyProp = legacyProps!!.getAsJsonObject(paramName)
                val actualProp = spec.parameters.getValue(paramName)
                assertEquals(
                    "Type mismatch for $name.$paramName",
                    legacyProp.get("type").asString,
                    actualProp.type
                )
                assertEquals(
                    "Description mismatch for $name.$paramName",
                    legacyProp.get("description").asString,
                    actualProp.description
                )
                val legacyEnum = legacyProp.getAsJsonArray("enum")?.map { it.asString }
                assertEquals(
                    "Enum mismatch for $name.$paramName",
                    legacyEnum,
                    actualProp.enumValues
                )
            }

            val expectedRequired = legacyParams?.getAsJsonArray("required")
                ?.map { it.asString }
                ?.toSet()
                ?: emptySet()
            assertEquals("Required parameters mismatch for $name", expectedRequired, spec.required.toSet())
            assertEquals(
                "Optional parameters mismatch for $name",
                expectedParamNames - expectedRequired,
                spec.optionalParameters.toSet()
            )
        }
    }

    @Test
    fun setVoiceDeclaresAllEightBuiltInVoices() {
        val setVoice = FirebaseLiveToolSchemas.buildSpecs().first { it.name == "set_voice" }
        assertEquals(
            listOf("Aoede", "Charon", "Kore", "Fenrir", "Puck", "Leda", "Orus", "Zephyr"),
            setVoice.parameters.getValue("name").enumValues
        )
    }
}
