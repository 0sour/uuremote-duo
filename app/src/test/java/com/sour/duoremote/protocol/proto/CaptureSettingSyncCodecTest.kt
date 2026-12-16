package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureSettingSyncCodecTest {

    @Test
    fun parsesFpsQualityAndResolution() {
        val body = ProtoWriter().apply {
            integer(1, 2L)
            integer(2, 3L)
            integer(5, 1920L)
            integer(6, 1080L)
            integer(7, 4L)
            integer(9, 2560L)
            integer(10, 1440L)
        }.toByteArray()
        val main = ProtoWriter().apply {
            integer(1, 4L)
            message(25, body)
        }.toByteArray()

        assertEquals(
            CaptureSettingSync(
                fps = 2,
                quality = 3,
                resolutionType = 4,
                width = 1920,
                height = 1080,
            ),
            CaptureSettingSyncCodec.parseMain(main),
        )
    }

    @Test
    fun parsesChromaBitrateAndDpi() {
        val body = ProtoWriter().apply {
            integer(1, 2L)
            integer(2, 3L)
            integer(3, 3L)
            integer(4, 50_000_000L)
            integer(5, 1920L)
            integer(6, 1080L)
            integer(7, 4L)
            integer(8, 125L)
        }.toByteArray()
        val main = ProtoWriter().apply {
            integer(1, 4L)
            message(25, body)
        }.toByteArray()

        assertEquals(
            CaptureSettingSync(
                fps = 2,
                quality = 3,
                resolutionType = 4,
                width = 1920,
                height = 1080,
                chromaFormat = 3,
                bitrateMbps = 50_000_000,
                dpiScale = 125,
            ),
            CaptureSettingSyncCodec.parseMain(main),
        )
    }

    @Test
    fun ignoresMessagesWithoutCaptureSettingSync() {
        val main = ProtoWriter().apply {
            integer(1, 4L)
            message(8, ProtoWriter().apply { integer(1, 1L) }.toByteArray())
        }.toByteArray()

        assertNull(CaptureSettingSyncCodec.parseMain(main))
    }
}
