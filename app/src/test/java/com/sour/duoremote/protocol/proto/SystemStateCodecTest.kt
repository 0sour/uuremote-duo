package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SystemStateCodecTest {

    @Test
    fun parsesSecureDesktopState() {
        val sd = ProtoWriter().apply {
            integer(1, 1L)
            integer(2, 0L)
            integer(6, 1L)
        }.toByteArray()
        val state = ProtoWriter().apply { message(1, sd) }.toByteArray()
        val main = ProtoWriter().apply { message(15, state) }.toByteArray()

        assertEquals(
            SecureDesktopState(locked = true, sasShown = false, clientUiReady = true),
            SystemStateCodec.parseSecureDesktop(main),
        )
    }

    @Test
    fun parsesPermissionState() {
        val permission = ProtoWriter().apply {
            integer(2, 1L)
            integer(3, 0L)
        }.toByteArray()
        val state = ProtoWriter().apply { message(3, permission) }.toByteArray()
        val main = ProtoWriter().apply { message(15, state) }.toByteArray()

        assertEquals(
            PermissionState(videoCaptureAllowed = true, contentVisible = false),
            SystemStateCodec.parsePermission(main),
        )
    }

    @Test
    fun ignoresCursorAndOtherMessages() {
        val cursor = ProtoWriter().apply { integer(1, 1L) }.toByteArray()
        val state = ProtoWriter().apply { message(2, cursor) }.toByteArray()
        val main = ProtoWriter().apply { message(15, state) }.toByteArray()

        assertNull(SystemStateCodec.parseSecureDesktop(main))
        assertNull(SystemStateCodec.parsePermission(main))
    }
}
