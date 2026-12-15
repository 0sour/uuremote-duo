package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportErrorCodecTest {

    @Test
    fun parsesCaptureFailureWithoutExposingMessageText() {
        val body = ProtoWriter().apply {
            integer(1, 1L)
            integer(2, 12L)
            message(3, "window title".toByteArray())
            integer(4, 0x1234L)
        }.toByteArray()
        val main = ProtoWriter().apply {
            integer(1, 9L)
            message(12, body)
        }.toByteArray()

        assertEquals(
            ReportError(action = 1, errorCode = 12, typeValue = 0x1234, messageLength = 12),
            ReportErrorCodec.parseMain(main),
        )
    }

    @Test
    fun parsesDesktopFailureWithDefaults() {
        val body = ProtoWriter().apply { integer(2, 7L) }.toByteArray()
        val main = ProtoWriter().apply { message(12, body) }.toByteArray()

        assertEquals(
            ReportError(action = 0, errorCode = 7, typeValue = 0, messageLength = 0),
            ReportErrorCodec.parseMain(main),
        )
    }

    @Test
    fun ignoresOtherMainFields() {
        val main = ProtoWriter().apply {
            integer(1, 3L)
            message(8, ProtoWriter().apply { integer(1, 1L) }.toByteArray())
        }.toByteArray()

        assertNull(ReportErrorCodec.parseMain(main))
    }
}
