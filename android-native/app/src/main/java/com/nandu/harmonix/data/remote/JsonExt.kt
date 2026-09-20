package com.nandu.harmonix.data.remote

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Terse, null-safe navigation over kotlinx [JsonElement] trees — mirrors the
 * Dart dynamic-map access (`r['more_info']?['album']?.toString()`) used across
 * the ported music sources. Every accessor returns null rather than throwing.
 */

/** Child object at [key], or null. */
fun JsonElement?.obj(key: String): JsonObject? =
    (this as? JsonObject)?.get(key) as? JsonObject

/** Child array at [key], or null. */
fun JsonElement?.arr(key: String): JsonArray? =
    (this as? JsonObject)?.get(key) as? JsonArray

/** String content at [key] (any primitive coerced to its string form), or null. */
fun JsonElement?.str(key: String): String? {
    val v = (this as? JsonObject)?.get(key) ?: return null
    if (v is JsonNull) return null
    return (v as? JsonPrimitive)?.contentOrNull
}

/** Int at [key], parsed from number or string, or null. */
fun JsonElement?.int(key: String): Int? = str(key)?.trim()?.toIntOrNull()

/** Long at [key], parsed from number or string, or null. */
fun JsonElement?.long(key: String): Long? = str(key)?.trim()?.toLongOrNull()

/** This element as a plain string (primitive content), or null. */
fun JsonElement?.asStr(): String? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.contentOrNull
}

/** This element as a [JsonObject], or null. */
fun JsonElement?.asObj(): JsonObject? = this as? JsonObject

/** This element as a [JsonArray], or empty list. */
fun JsonElement?.asArr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
