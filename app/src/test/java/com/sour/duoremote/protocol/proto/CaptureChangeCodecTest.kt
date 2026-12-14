package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureChangeCodecTest {

    @Test
    fun parsesWindowCaptureWithHwndAndDescription() {
        val body = ProtoWriter().apply {
            integer(1, CaptureChange.TYPE_WINDOW.toLong())
            integer(2, 0x1234L)
            message(3, "Chrome".toByteArray())
        }.toByteArray()
        val main = ProtoWriter().apply {
            integer(1, 7L)
            integer(2, 99L)
            message(8, body)
        }.toByteArray()

        assertEquals(
            CaptureChange(CaptureChange.TYPE_WINDOW, 0x1234, "Chrome"),
            CaptureChangeCodec.parseMain(main),
        )
    }

    @Test
    fun parsesDesktopWithoutOptionalFields() {
        val body = ProtoWriter().apply {
            integer(1, CaptureChange.TYPE_DESKTOP.toLong())
        }.toByteArray()
        val main = ProtoWriter().apply { message(8, body) }.toByteArray()

        assertEquals(
            CaptureChange(CaptureChange.TYPE_DESKTOP, 0, ""),
            CaptureChangeCodec.parseMain(main),
        )
    }

    @Test
    fun ignoresMessagesWithoutCaptureChange() {
        val main = ProtoWriter().apply {
            integer(1, 7L)
            message(15, ProtoWriter().apply { integer(1, 1L) }.toByteArray())
        }.toByteArray()

        assertNull(CaptureChangeCodec.parseMain(main))
    }

    @Test
    fun rejectsCaptureChangeWithoutType() {
        val body = ProtoWriter().apply { integer(2, 3L) }.toByteArray()
        val main = ProtoWriter().apply { message(8, body) }.toByteArray()

        assertNull(CaptureChangeCodec.parseMain(main))
    }
}
