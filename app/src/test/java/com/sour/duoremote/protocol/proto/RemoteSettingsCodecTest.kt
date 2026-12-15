package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteSettingsCodecTest {

    @Test
    fun cursorSettingCarriesRequestIdAndCaptureFlag() {
        val bytes = RemoteSettingsCodec.encodeCursorSetting(
            seq = 7,
            timestamp = 1234,
            requestId = 42,
            capture = true,
        )

        assertEquals(7L, mainInteger(bytes, 1))
        assertEquals(1234L, mainInteger(bytes, 2))
        val rpc = ProtoLite.findMessage(bytes, RemoteSettingsCodec.MAIN_RPC_REQUEST)!!
        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(42L, ProtoLite.fields(header)!!.first { it.number == 1 }.value)
        val body = ProtoLite.findMessage(rpc, 5)!!
        assertEquals(1L, ProtoLite.fields(body)!!.first { it.number == 1 }.value)
    }

    @Test
    fun cursorSettingWritesExplicitFalse() {
        val bytes = RemoteSettingsCodec.encodeCursorSetting(1, 2, 3, capture = false)
        val rpc = ProtoLite.findMessage(bytes, RemoteSettingsCodec.MAIN_RPC_REQUEST)!!
        val body = ProtoLite.findMessage(rpc, 5)!!
        val field = ProtoLite.fields(body)!!.first { it.number == 1 && it.wire == 0 }
        assertEquals(0L, field.value)
    }

    @Test
    fun virtualMouseSwitchUsesFieldEleven() {
        val bytes = RemoteSettingsCodec.encodeVirtualMouseSwitch(1, 2, 9, enable = true)
        val rpc = ProtoLite.findMessage(bytes, RemoteSettingsCodec.MAIN_RPC_REQUEST)!!
        val body = ProtoLite.findMessage(rpc, 11)!!
        assertEquals(1L, ProtoLite.fields(body)!!.first { it.number == 1 }.value)
    }

    @Test
    fun parsesResponseHeaderAndBodyFields() {
        val header = ProtoWriter().apply { integer(1, 55) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(8, ProtoWriter().apply { integer(1, 0) }.toByteArray())
        }.toByteArray()
        val main = ProtoWriter().apply {
            integer(1, 1)
            integer(2, 2)
            message(22, rpc)
        }.toByteArray()

        assertEquals(
            RemoteSettingsCodec.RpcResponse(55, listOf(8)),
            RemoteSettingsCodec.parseResponse(main),
        )
    }

    @Test
    fun ignoresOtherMainFields() {
        val main = ProtoWriter().apply { integer(7, 1) }.toByteArray()
        assertNull(RemoteSettingsCodec.parseResponse(main))
    }

    private fun mainInteger(bytes: ByteArray, number: Int): Long =
        ProtoLite.fields(bytes)!!.first { it.number == number && it.wire == 0 }.value
}
