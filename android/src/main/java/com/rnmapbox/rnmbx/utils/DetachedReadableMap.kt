package com.rnmapbox.rnmbx.utils

import com.facebook.react.bridge.JavaOnlyArray
import com.facebook.react.bridge.JavaOnlyMap
import com.facebook.react.bridge.ReadableMap
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Keeps a React prop map without keeping the ReadableNativeMap it came in.
 *
 * Reading a nested value of a ReadableNativeMap/Array creates a wrapper holding a native copy of
 * that value's whole subtree, and the parent caches the wrapper. A traversed map therefore holds
 * every value roughly once per level it is nested at (style values are wrapped in
 * `{type, value}` maps, so expressions nest deep), plus a Java wrapper per map and array.
 * A layer kept its style map for its whole lifetime, so a large expression cost tens of MB.
 *
 * JSON is the compact form to keep; [fromJson] gives a Java-only map with the same contents
 * (numbers as Double, as a ReadableNativeMap reports them) for one read.
 */
object DetachedReadableMap {
    fun toJson(map: ReadableMap): String = ConvertUtils.toJsonObject(map).toString()

    fun fromJson(json: String): JavaOnlyMap = toMap(JsonParser.parseString(json).asJsonObject)

    private fun toMap(obj: JsonObject): JavaOnlyMap {
        val result = JavaOnlyMap()
        for ((key, value) in obj.entrySet()) {
            when {
                value == null || value.isJsonNull -> result.putNull(key)
                value.isJsonObject -> result.putMap(key, toMap(value.asJsonObject))
                value.isJsonArray -> result.putArray(key, toArray(value.asJsonArray))
                else -> {
                    val primitive = value.asJsonPrimitive
                    when {
                        primitive.isBoolean -> result.putBoolean(key, primitive.asBoolean)
                        primitive.isNumber -> result.putDouble(key, primitive.asDouble)
                        else -> result.putString(key, primitive.asString)
                    }
                }
            }
        }
        return result
    }

    private fun toArray(array: JsonArray): JavaOnlyArray {
        val result = JavaOnlyArray()
        for (value: JsonElement? in array) {
            when {
                value == null || value.isJsonNull -> result.pushNull()
                value.isJsonObject -> result.pushMap(toMap(value.asJsonObject))
                value.isJsonArray -> result.pushArray(toArray(value.asJsonArray))
                else -> {
                    val primitive = value.asJsonPrimitive
                    when {
                        primitive.isBoolean -> result.pushBoolean(primitive.asBoolean)
                        primitive.isNumber -> result.pushDouble(primitive.asDouble)
                        else -> result.pushString(primitive.asString)
                    }
                }
            }
        }
        return result
    }
}
