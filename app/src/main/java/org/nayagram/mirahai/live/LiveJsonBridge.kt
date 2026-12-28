package org.nayagram.mirahai.live

import com.google.gson.JsonObject as GsonJsonObject
import com.google.gson.JsonParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject as KxJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Pure-Kotlin bridge between Gson `JsonObject` (used by `ToolDispatcher` and
 * `GeminiLiveClient`) and `kotlinx.serialization.json.JsonObject` (used by
 * Firebase AI Logic `FunctionCallPart` and `FunctionResponsePart`).
 */
object LiveJsonBridge {

    fun toFunctionResponsePayload(gsonResult: GsonJsonObject): KxJsonObject {
        val wrapper = GsonJsonObject().apply { add("result", gsonResult) }
        return Json.parseToJsonElement(wrapper.toString()).jsonObject
    }

    fun toGsonObject(kxArgs: KxJsonObject?): GsonJsonObject {
        if (kxArgs == null || kxArgs.isEmpty()) return GsonJsonObject()
        return runCatching {
            val parsed = JsonParser.parseString(kxArgs.toString())
            if (parsed.isJsonObject) parsed.asJsonObject else GsonJsonObject()
        }.getOrElse { GsonJsonObject() }
    }

    fun toGsonObject(argsMap: Map<String, Any?>?): GsonJsonObject {
        if (argsMap.isNullOrEmpty()) return GsonJsonObject()
        return runCatching {
            val raw = com.google.gson.Gson().toJson(argsMap)
            val parsed = JsonParser.parseString(raw)
            if (parsed.isJsonObject) parsed.asJsonObject else GsonJsonObject()
        }.getOrElse { GsonJsonObject() }
    }
}
