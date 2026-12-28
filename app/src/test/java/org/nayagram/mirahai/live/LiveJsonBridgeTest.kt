package org.nayagram.mirahai.live

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveJsonBridgeTest {

    @Test
    fun toFunctionResponsePayload_preservesNestedTypesAndBengaliText() {
        val gson = JsonObject().apply {
            addProperty("ok", true)
            addProperty("step", 3)
            addProperty("message", "আসসালামু আলাইকুম — কাজ সম্পন্ন হয়েছে")
            add("items", JsonArray().apply { add("a"); add("b") })
        }

        val kx = LiveJsonBridge.toFunctionResponsePayload(gson)
        val result = kx["result"]!!.jsonObject

        assertTrue(result["ok"]!!.jsonPrimitive.boolean)
        assertEquals(3, result["step"]!!.jsonPrimitive.int)
        assertEquals("আসসালামু আলাইকুম — কাজ সম্পন্ন হয়েছে", result["message"]!!.jsonPrimitive.content)
        assertEquals(2, result["items"]!!.jsonArray.size)
    }

    @Test
    fun toGsonObject_handlesNullAndMapArgs() {
        val empty = LiveJsonBridge.toGsonObject(null as kotlinx.serialization.json.JsonObject?)
        assertEquals(0, empty.size())

        val fromMap = LiveJsonBridge.toGsonObject(
            mapOf("label" to "খুঁজুন", "number" to 2, "submit" to true)
        )
        assertEquals("খুঁজুন", fromMap.get("label").asString)
        assertEquals(2, fromMap.get("number").asInt)
        assertTrue(fromMap.get("submit").asBoolean)
    }
}
