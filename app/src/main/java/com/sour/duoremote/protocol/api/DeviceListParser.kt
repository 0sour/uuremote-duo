// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.protocol.api

import com.google.gson.JsonObject

/**
 * Parses the production `/api/v1/device/list` payload.
 *
 * Production devices carry `status` (`CONNECTED` / `DISCONNECTED`) and `controllable`, not the
 * old fixture's `online` flag; `platform` is 1=Windows, 2=Android, 3=iOS, 4=macOS, 5=TV.
 * Some deployments wrap the device in a `device` object, so both shapes are accepted.
 */
internal object DeviceListParser {
    fun parse(data: JsonObject, ownDeviceId: String?): List<UuApiClient.Device> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<UuApiClient.Device>()
        for ((key, shared) in listOf("my_binded_devices" to false, "others_shared_devices" to true)) {
            val array = data.get(key)?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            array.forEach { element ->
                if (!element.isJsonObject) return@forEach
                val wrapper = element.asJsonObject
                val nested = wrapper.get("device")?.takeIf { it.isJsonObject }?.asJsonObject
                val item = nested ?: wrapper
                val id = item.stringOrNull("device_id") ?: return@forEach
                if (id == ownDeviceId || !seen.add(id)) return@forEach

                val status = item.stringOrNull("status")
                val controllable = item.booleanOrNull("controllable")
                val legacyOnline = item.booleanOrNull("online")
                val connected = when {
                    status != null -> status.equals("CONNECTED", ignoreCase = true) ||
                        status.equals("online", ignoreCase = true)

                    legacyOnline != null -> legacyOnline
                    else -> false
                }
                val online = connected && controllable != false
                val platformLabel = when (item.intOrNull("platform")) {
                    1 -> "Windows"
                    2 -> "Android"
                    3 -> "iOS"
                    4 -> "macOS"
                    5 -> "TV"
                    else -> null
                }
                result += UuApiClient.Device(
                    id = id,
                    name = item.stringOrNull("alias")
                        ?: item.stringOrNull("device_name")
                        ?: item.stringOrNull("name")
                        ?: "我的电脑",
                    online = online,
                    os = item.stringOrNull("system_name")
                        ?: item.stringOrNull("os")
                        ?: platformLabel
                        ?: "UU 云设备",
                    version = item.stringOrNull("version_name")
                        ?: item.stringOrNull("version")
                        ?: "",
                    raw = item,
                    shared = shared,
                )
            }
        }
        return result
    }

    private fun JsonObject.stringOrNull(name: String): String? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return runCatching { value.asString }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.booleanOrNull(name: String): Boolean? {
        val value = get(name) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        val primitive = value.asJsonPrimitive
        return when {
            primitive.isBoolean -> primitive.asBoolean
            primitive.isString -> when (primitive.asString.trim().lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }

            else -> null
        }
    }

    private fun JsonObject.intOrNull(name: String): Int? {
        val value = get(name) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asInt }.getOrNull()
    }
}
