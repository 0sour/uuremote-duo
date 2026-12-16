package com.sour.duoremote.protocol.api

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceListParserTest {

    @Test
    fun productionStatusAndNestedDeviceShapeAreParsedCorrectly() {
        val data = JsonParser.parseString(
            """
            {
              "my_binded_devices": [
                {
                  "device_id": "pc-offline",
                  "alias": "Offline PC",
                  "status": "DISCONNECTED",
                  "platform": 1,
                  "version_name": "4.46.0",
                  "controllable": true
                },
                {
                  "device": {
                    "device_id": "pc-online",
                    "alias": "Online Mac",
                    "status": "CONNECTED",
                    "platform": 4,
                    "version_name": "4.46.0",
                    "controllable": true
                  }
                },
                {
                  "device_id": "pc-not-controllable",
                  "alias": "Busy PC",
                  "status": "CONNECTED",
                  "platform": 1,
                  "controllable": false
                },
                {
                  "device_id": "self-device",
                  "alias": "This Device",
                  "status": "CONNECTED",
                  "platform": 2,
                  "controllable": true
                }
              ],
              "others_shared_devices": [
                {
                  "device_id": "shared-phone",
                  "alias": "Shared Phone",
                  "status": "CONNECTED",
                  "platform": 2,
                  "controllable": true
                }
              ]
            }
            """.trimIndent(),
        ).asJsonObject

        val devices = DeviceListParser.parse(data, "self-device")

        assertEquals(
            listOf("pc-offline", "pc-online", "pc-not-controllable", "shared-phone"),
            devices.map { it.id },
        )
        assertFalse(devices[0].online)
        assertTrue(devices[1].online)
        assertFalse(devices[2].online)
        assertTrue(devices[3].online)

        assertEquals("Windows", devices[0].os)
        assertEquals("macOS", devices[1].os)
        assertEquals("4.46.0", devices[1].version)
        assertEquals("Android", devices[3].os)
        assertFalse(devices[1].shared)
        assertTrue(devices[3].shared)
    }

    @Test
    fun legacyOnlineFlagAndStatusStringStillWork() {
        val data = JsonParser.parseString(
            """
            {
              "my_binded_devices": [
                {"device_id": "legacy-off", "alias": "Legacy", "online": false, "platform": 1},
                {"device_id": "legacy-on", "alias": "Legacy On", "online": true, "platform": 1},
                {"device_id": "string-online", "alias": "Online", "status": "online", "platform": 1}
              ]
            }
            """.trimIndent(),
        ).asJsonObject

        val devices = DeviceListParser.parse(data, null)

        assertEquals(listOf(false, true, true), devices.map { it.online })
        assertEquals("", devices[0].version)
    }
}
