package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SuperScreenCodecTest {

    @Test
    fun encodeEnterWritesReasonResolutionAndDpi() {
        val bytes = SuperScreenCodec.encodeEnter(
            seq = 7,
            timestamp = 1234,
            requestId = 42,
            width = 2560,
            height = 1600,
            dpi = 120,
        )

        assertEquals(7L, integerField(bytes, 1))
        assertEquals(1234L, integerField(bytes, 2))

        val rpc = ProtoLite.findMessage(bytes, 21)!!
        assertEquals(listOf(1, 26), ProtoLite.fields(rpc)!!.map { it.number })

        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(42L, integerField(header, 1))

        val enter = ProtoLite.findMessage(rpc, 26)!!
        assertEquals(listOf(1, 2, 3), ProtoLite.fields(enter)!!.map { it.number })
        assertEquals(1L, integerField(enter, 1))

        val resolution = ProtoLite.findMessage(enter, 2)!!
        assertEquals(listOf(1, 2), ProtoLite.fields(resolution)!!.map { it.number })
        assertEquals(2560L, integerField(resolution, 1))
        assertEquals(1600L, integerField(resolution, 2))
        assertEquals(120L, integerField(enter, 3))
    }

    @Test
    fun encodeQuitWritesEmptyBodyFieldFourteen() {
        val bytes = SuperScreenCodec.encodeQuit(seq = 1, timestamp = 2, requestId = 9)

        assertEquals(1L, integerField(bytes, 1))
        assertEquals(2L, integerField(bytes, 2))

        val rpc = ProtoLite.findMessage(bytes, 21)!!
        assertEquals(listOf(1, 14), ProtoLite.fields(rpc)!!.map { it.number })

        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(9L, integerField(header, 1))

        val quit = ProtoLite.findMessage(rpc, 14)
        assertNotNull(quit)
        assertEquals(0, quit!!.size)
    }

    @Test
    fun parsesEnterSuperScreenResponse() {
        val main = responseMain(requestId = 55, bodyField = 22, errorCode = 0)

        assertEquals(
            SuperRpcResponse(requestId = 55, isEnter = true, errorCode = 0),
            SuperScreenCodec.parseResponse(main),
        )
    }

    @Test
    fun parsesQuitSuperScreenResponse() {
        val main = responseMain(requestId = 12, bodyField = 10, errorCode = 3)

        assertEquals(
            SuperRpcResponse(requestId = 12, isEnter = false, errorCode = 3),
            SuperScreenCodec.parseResponse(main),
        )
    }

    @Test
    fun missingErrorCodeDefaultsToZero() {
        val header = ProtoWriter().apply { integer(1, 77) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(22, ByteArray(0))
        }.toByteArray()
        val main = ProtoWriter().apply { message(22, rpc) }.toByteArray()

        assertEquals(
            SuperRpcResponse(requestId = 77, isEnter = true, errorCode = 0),
            SuperScreenCodec.parseResponse(main),
        )
    }

    @Test
    fun ignoresNonSuperResponses() {
        val header = ProtoWriter().apply { integer(1, 88) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(8, ByteArray(0))
        }.toByteArray()
        val main = ProtoWriter().apply { message(22, rpc) }.toByteArray()

        assertNull(SuperScreenCodec.parseResponse(main))
    }

    @Test
    fun returnsNullWhenResponseMissing() {
        val otherMain = ProtoWriter().apply {
            integer(1, 1)
            integer(2, 2)
        }.toByteArray()
        assertNull(SuperScreenCodec.parseResponse(otherMain))

        val headerOnly = ProtoWriter().apply {
            message(1, ProtoWriter().apply { integer(1, 5) }.toByteArray())
        }.toByteArray()
        val mainHeaderOnly = ProtoWriter().apply { message(22, headerOnly) }.toByteArray()
        assertNull(SuperScreenCodec.parseResponse(mainHeaderOnly))
    }


    private fun responseMain(requestId: Long, bodyField: Int, errorCode: Int): ByteArray {
        val header = ProtoWriter().apply { integer(1, requestId) }.toByteArray()
        val body = ProtoWriter().apply { integer(1, errorCode.toLong()) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(1, header)
            message(bodyField, body)
        }.toByteArray()
        return ProtoWriter().apply {
            integer(1, 1)
            integer(2, 2)
            message(22, rpc)
        }.toByteArray()
    }

    @Test
    fun encodesVideoTrackRequestAndParsesResponse() {
        val bytes = SuperScreenCodec.encodeSendVideoTrack(
            seq = 5,
            timestamp = 100,
            requestId = 21,
            trackIndices = listOf(2),
        )
        val rpc = ProtoLite.findMessage(bytes, 21)!!
        assertEquals(listOf(1, 15), ProtoLite.fields(rpc)!!.map { it.number })
        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(21L, integerField(header, 1))
        val body = ProtoLite.fields(ProtoLite.findMessage(rpc, 15)!!)!!
        assertEquals(listOf(1 to 2L), body.filter { it.number == 1 }.map { it.number to it.value })

        val response = responseMain(requestId = 21, bodyField = 11, errorCode = 0)
        assertEquals(VideoTrackRpcResponse(21, 0), SuperScreenCodec.parseVideoTrackResponse(response))
        assertNull(SuperScreenCodec.parseVideoTrackResponse(responseMain(1, 22, 0)))
    }

    @Test
    fun encodeCreateVirtualDisplayWritesResolutionAndCount() {
        val bytes = SuperScreenCodec.encodeCreateVirtualDisplay(
            seq = 3,
            timestamp = 99,
            requestId = 17,
            width = 1920,
            height = 1080,
            count = 2,
        )

        val rpc = ProtoLite.findMessage(bytes, 21)!!
        assertEquals(listOf(1, 12), ProtoLite.fields(rpc)!!.map { it.number })
        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(17L, integerField(header, 1))

        val body = ProtoLite.findMessage(rpc, 12)!!
        val resolutions = ProtoLite.fields(body)!!.filter { it.number == 1 && it.wire == 2 }
        assertEquals(2, resolutions.size)
        val resolution = ProtoLite.fields(resolutions.first().bytes!!)!!
        assertEquals(1920L, resolution.first { it.number == 1 }.value)
        assertEquals(1080L, resolution.first { it.number == 2 }.value)
        assertEquals(2L, integerField(body, 2))
    }

    @Test
    fun encodeRemoveVirtualDisplayWritesScreenIds() {
        val bytes = SuperScreenCodec.encodeRemoveVirtualDisplay(
            seq = 4,
            timestamp = 100,
            requestId = 18,
            screenIds = listOf(7, 9),
        )

        val rpc = ProtoLite.findMessage(bytes, 21)!!
        assertEquals(listOf(1, 13), ProtoLite.fields(rpc)!!.map { it.number })
        val header = ProtoLite.findMessage(rpc, 1)!!
        assertEquals(18L, integerField(header, 1))

        val body = ProtoLite.findMessage(rpc, 13)!!
        val ids = ProtoLite.fields(body)!!.filter { it.number == 1 && it.wire == 0 }.map { it.value }
        assertEquals(listOf(7L, 9L), ids)
    }

    @Test
    fun parsesVirtualDisplayResponses() {
        val create = responseMain(requestId = 71, bodyField = 8, errorCode = 0)
        assertEquals(
            SuperScreenCodec.VirtualDisplayRpcResponse(
                requestId = 71,
                isCreate = true,
                errorCode = 0,
            ),
            SuperScreenCodec.parseVirtualDisplayResponse(create),
        )

        val remove = responseMain(requestId = 72, bodyField = 9, errorCode = 5)
        assertEquals(
            SuperScreenCodec.VirtualDisplayRpcResponse(
                requestId = 72,
                isCreate = false,
                errorCode = 5,
            ),
            SuperScreenCodec.parseVirtualDisplayResponse(remove),
        )
        assertNull(SuperScreenCodec.parseVirtualDisplayResponse(responseMain(1, 22, 0)))
        assertNull(SuperScreenCodec.parseVirtualDisplayResponse(ByteArray(0)))
    }

    @Test
    fun encodeCaptureSettingCarriesCodecChromaAndHdr() {
        val bytes = SuperScreenCodec.encodeCaptureSetting(
            seq = 1,
            timestamp = 2,
            requestId = 3,
            screenId = 4,
            fps = 60,
            quality = 3,
            cursorCapture = true,
            width = 1920,
            height = 1080,
            resolutionType = 4,
            dpi = 125,
            bitrateMbps = 50,
            chromaFormat = 3,
            enableHdr = true,
            codecType = 2,
        )
        val rpc = ProtoLite.findMessage(bytes, 21)!!
        val body = ProtoLite.findMessage(rpc, 2)!!
        assertEquals(3L, integerField(body, 7))
        assertEquals(1L, integerField(body, 11))
        assertEquals(2L, integerField(body, 13))
        assertEquals(125L, integerField(body, 9))
        assertEquals(50L, integerField(body, 8))
    }

    private fun integerField(bytes: ByteArray, number: Int): Long =
        ProtoLite.fields(bytes)!!.first { it.number == number && it.wire == 0 }.value
}
