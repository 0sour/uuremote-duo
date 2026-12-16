package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrivacyScreenCodecTest {

    @Test
    fun encodeWritesEnableFlagAndPrivacyMode() {
        val normal = PrivacyScreenCodec.encodeSetting(
            seq = 5,
            timestamp = 900,
            requestId = 33,
            mode = PrivacyScreenCodec.MODE_PRIVACY,
        )
        val rpc = ProtoLite.findMessage(normal, 21)!!
        assertEquals(listOf(1, 7), ProtoLite.fields(rpc)!!.map { it.number })
        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(33L, integerField(header, 1))
        val body = ProtoLite.fields(ProtoLite.findMessage(rpc, 7)!!)!!.associate { it.number to it.value }
        assertEquals(1L, body[1])
        assertEquals(2L, body[2])

        val off = PrivacyScreenCodec.encodeSetting(1, 2, 34, PrivacyScreenCodec.MODE_OFF)
        val offBody = ProtoLite.fields(
            ProtoLite.findMessage(ProtoLite.findMessage(off, 21)!!, 7)!!,
        )!!.associate { it.number to it.value }
        assertEquals(0L, offBody[1])
        assertEquals(1L, offBody[2])

        val screenOff = PrivacyScreenCodec.encodeSetting(1, 2, 35, PrivacyScreenCodec.MODE_SCREEN_OFF)
        val screenOffBody = ProtoLite.fields(
            ProtoLite.findMessage(ProtoLite.findMessage(screenOff, 21)!!, 7)!!,
        )!!.associate { it.number to it.value }
        assertEquals(1L, screenOffBody[1])
        assertEquals(3L, screenOffBody[2])
    }

    @Test
    fun parsesAckWithRequestedAndCurrentMode() {
        val main = responseMain(requestId = 71, errorCode = 0, requested = 2, current = 2)

        assertEquals(
            PrivacyRpcResponse(requestId = 71, errorCode = 0, requestedMode = 2, currentMode = 2),
            PrivacyScreenCodec.parseResponse(main),
        )
    }

    @Test
    fun parsesErrorAckAndIgnoresOtherRpcFamilies() {
        val main = responseMain(requestId = 72, errorCode = 5, requested = 3, current = 2)
        assertEquals(
            PrivacyRpcResponse(requestId = 72, errorCode = 5, requestedMode = 3, currentMode = 2),
            PrivacyScreenCodec.parseResponse(main),
        )
        val other = ProtoWriter().apply {
            message(1, ProtoWriter().apply { integer(1, 80L) }.toByteArray())
            message(22, ByteArray(0))
        }.toByteArray()
        val otherMain = ProtoWriter().apply { message(22, other) }.toByteArray()
        assertNull(PrivacyScreenCodec.parseResponse(otherMain))
        assertNull(PrivacyScreenCodec.parseResponse(ByteArray(0)))
    }

    private fun responseMain(requestId: Long, errorCode: Int, requested: Int, current: Int): ByteArray {
        val header = ProtoWriter().apply { integer(1, requestId) }.toByteArray()
        val body = ProtoWriter().apply {
            integer(1, errorCode.toLong())
            integer(2, requested.toLong())
            integer(3, current.toLong())
        }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(3, body)
        }.toByteArray()
        return ProtoWriter().apply {
            integer(1, 1L)
            integer(2, 2L)
            message(22, rpc)
        }.toByteArray()
    }

    private fun integerField(bytes: ByteArray, number: Int): Long =
        ProtoLite.fields(bytes)!!.first { it.number == number && it.wire == 0 }.value
}
