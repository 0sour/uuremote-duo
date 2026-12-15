package com.sour.duoremote.protocol.signaling

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StreamerCapabilityTest {

    @Test
    fun sendsDisplayAndH264Capabilities() {
        val root = JsonParser.parseString(
            StreamerCapability.encode(
                localWidth = 1920,
                localHeight = 1080,
                width = 1920,
                height = 1080,
                fps = 60,
                quality = 3,
            ),
        ).asJsonObject

        val remote = root.getAsJsonArray("remote_display_info")[0].asJsonObject
        assertEquals(0, remote.get("id").asInt)
        assertEquals(1920, remote.get("width").asInt)
        assertEquals(1080, remote.get("height").asInt)
        assertEquals(60, remote.get("fps").asInt)
        assertEquals(-2, remote.get("hdr").asInt)
        assertEquals(0, remote.get("type").asInt)
        assertEquals(100, remote.get("dpi_scale").asInt)

        val local = root.getAsJsonArray("local_display_info")[0].asJsonObject
        assertEquals(remote, local)

        val codecs = root.getAsJsonArray("frame_quality_capability")
        assertEquals(2, codecs.size())
        val hd = codecs[0].asJsonObject
        assertEquals(1, hd.get("video_codec").asInt)
        assertEquals(1280, hd.get("max_width").asInt)
        assertEquals(720, hd.get("max_height").asInt)
        assertEquals(3, hd.get("max_frame_quality").asInt)
        val fullHd = codecs[1].asJsonObject
        assertEquals(1920, fullHd.get("max_width").asInt)
        assertEquals(1080, fullHd.get("max_height").asInt)

        // Advertising H.265 while the SDP only offers H.264 makes the host pick a
        // codec the client cannot decode.
        assertFalse(root.toString().contains("\"video_codec\":2"))
    }

    @Test
    fun keepsControllerDisplayPhysicalWhenStreamIs720p() {
        val root = JsonParser.parseString(
            StreamerCapability.encode(
                localWidth = 1920,
                localHeight = 1080,
                width = 1280,
                height = 720,
                fps = 30,
                quality = 3,
            ),
        ).asJsonObject

        val remote = root.getAsJsonArray("remote_display_info")[0].asJsonObject
        assertEquals(1280, remote.get("width").asInt)
        assertEquals(720, remote.get("height").asInt)
        val local = root.getAsJsonArray("local_display_info")[0].asJsonObject
        assertEquals(1920, local.get("width").asInt)
        assertEquals(1080, local.get("height").asInt)
    }
}
