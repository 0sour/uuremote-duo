package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ConnectOptionsTest {

    @Test
    fun encodesExpectedTopLevelShape() {
        val top = fields(ConnectOptions.encode(width = 1920, height = 1080, fps = 60, quality = 3))

        assertEquals(1uL, top.single(1).long)
        assertEquals(ULong.MAX_VALUE, top.single(2).long)
        assertEquals(2uL, top.single(8).long)
        assertEquals(1uL, top.single(10).long)
        assertEquals("4.46.0", String(top.single(12).bytes))

        val capture = fields(top.single(3).bytes)
        assertEquals(2uL, capture.single(1).long)
        assertEquals(3uL, capture.single(2).long)
        assertEquals(1uL, capture.single(3).long)
        assertEquals(4uL, capture.single(4).long)
        assertEquals(0uL, capture.single(10).long)
        assertEquals(60uL, capture.single(11).long)
        val resolution = fields(capture.single(5).bytes)
        assertEquals(1920uL, resolution.single(1).long)
        assertEquals(1080uL, resolution.single(2).long)

        val decoder = fields(top.single(4).bytes)
        assertEquals(60uL, decoder.single(1).long)
        assertEquals(1uL, decoder.single(2).long)
        assertEquals(1920uL, decoder.single(3).long)
        assertEquals(1080uL, decoder.single(4).long)
    }

    @Test
    fun sendsH265HdrAndTrueColorFields() {
        val top = fields(
            ConnectOptions.encode(
                width = 1920,
                height = 1080,
                fps = 60,
                codec = "h265",
                trueColor = true,
                hdr = true,
            ),
        )
        val capture = fields(top.single(3).bytes)
        assertEquals(3uL, capture.single(7).long)
        assertEquals(1uL, capture.single(9).long)

        val decoders = top.filter { it.number == 4 }.map { fields(it.bytes) }
        assertEquals(listOf(2uL, 2uL, 1uL, 1uL), decoders.map { it.single(2).long })
        assertEquals(listOf(3uL, 1uL, 3uL, 1uL), decoders.map { it.single(5).long })
        assertEquals(listOf(60uL, 60uL, 60uL, 60uL), decoders.map { it.single(1).long })
    }

    @Test
    fun defaultsToH264SdrAnd420Chroma() {
        val top = fields(ConnectOptions.encode())
        val capture = fields(top.single(3).bytes)
        assertEquals(1uL, capture.single(7).long)
        assertTrue(capture.none { it.number == 9 })
        val decoders = top.filter { it.number == 4 }.map { fields(it.bytes) }
        assertEquals(1, decoders.size)
        assertEquals(1uL, decoders.single().single(2).long)
        assertEquals(1uL, decoders.single().single(5).long)
    }

    @Test
    fun sendsControllerDeviceId() {
        val top = fields(ConnectOptions.encode(deviceId = "abcdef0123456789"))

        assertEquals("abcdef0123456789", String(top.single(9).bytes))
    }

    @Test
    fun keepsLocalResolutionSeparateFromStreamResolution() {
        val top = fields(
            ConnectOptions.encode(
                width = 1280,
                height = 720,
                localWidth = 1920,
                localHeight = 1080,
            ),
        )
        val capture = fields(top.single(3).bytes)
        val local = fields(capture.single(5).bytes)
        val requested = fields(capture.single(6).bytes)

        assertEquals(1920uL, local.single(1).long)
        assertEquals(1080uL, local.single(2).long)
        assertEquals(1280uL, requested.single(1).long)
        assertEquals(720uL, requested.single(2).long)
    }

    @Test
    fun encodesFileTransferCaptureType() {
        val top = fields(
            ConnectOptions.encode(
                captureType = ConnectOptions.CAPTURE_FILE_TRANSFER,
                typeValue = 0,
            ),
        )
        assertEquals(5uL, top.single(1).long)
        assertEquals(0uL, top.single(2).long)
    }

    @Test
    fun usesThirtyFpsClass() {
        val top = fields(ConnectOptions.encode(width = 1280, height = 720, fps = 30, quality = 2))
        val capture = fields(top.single(3).bytes)
        assertEquals(1uL, capture.single(1).long)
        assertEquals(2uL, capture.single(2).long)
        assertEquals(4uL, capture.single(4).long)
        assertEquals(1280uL, fields(capture.single(6).bytes).single(1).long)
    }

    @Test
    fun sendsBitrateCapWithExplicitResolution() {
        val top = fields(
            ConnectOptions.encode(
                width = 1920,
                height = 1080,
                fps = 60,
                quality = 3,
                maxBitrateMbps = 50,
            ),
        )
        val capture = fields(top.single(3).bytes)
        assertEquals(4uL, capture.single(4).long)
        assertEquals(50uL, capture.single(8).long)
    }

    @Test
    fun advertisesFileTransferAndClipboardFeatures() {
        val top = fields(ConnectOptions.encode())
        val flags = fields(top.single(11).bytes)
        assertEquals(4uL, flags.single(1).long)
        assertEquals(3uL, flags.single(2).long)
        assertEquals(2uL, flags.single(6).long)
        assertEquals(2uL, flags.single(7).long)
        assertEquals(3uL, flags.single(8).long)
    }

    @Test
    fun omitsBitrateWhenAutomatic() {
        val capture = fields(fields(ConnectOptions.encode(maxBitrateMbps = 0)).single(3).bytes)
        assertTrue(capture.none { it.number == 8 })
    }

    @Test
    fun mapsNinetyAndOneFortyFourFps() {
        assertEquals(
            3uL,
            fields(fields(ConnectOptions.encode(fps = 90)).single(3).bytes).single(1).long,
        )
        assertEquals(
            4uL,
            fields(fields(ConnectOptions.encode(fps = 144)).single(3).bytes).single(1).long,
        )
    }

    @Test
    fun rejectsUnsupportedValues() {
        listOf(
            { ConnectOptions.encode(width = -1, height = 1080, fps = 60, quality = 3) },
            { ConnectOptions.encode(width = 1920, height = 1080, fps = 0, quality = 3) },
            { ConnectOptions.encode(width = 1920, height = 1080, fps = 60, quality = 99) },
        ).forEach { block ->
            try {
                block()
                fail("Expected rejection")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotEmpty())
            }
        }
    }

    private data class Field(
        val number: Int,
        val wire: Int,
        val long: ULong = 0uL,
        val bytes: ByteArray = ByteArray(0),
    )

    private fun fields(data: ByteArray): List<Field> {
        val output = ArrayList<Field>()
        var offset = 0
        while (offset < data.size) {
            val (tag, tagLength) = readVarint(data, offset)
            offset += tagLength
            val number = (tag shr 3).toInt()
            val wire = (tag and 7uL).toInt()
            assertTrue(number > 0)
            when (wire) {
                0 -> {
                    val (value, length) = readVarint(data, offset)
                    offset += length
                    output += Field(number, wire, long = value)
                }

                2 -> {
                    val (length, lengthBytes) = readVarint(data, offset)
                    offset += lengthBytes
                    val size = length.toInt()
                    assertTrue(offset + size <= data.size)
                    output += Field(number, wire, bytes = data.copyOfRange(offset, offset + size))
                    offset += size
                }

                else -> error("Unexpected wire type $wire")
            }
        }
        return output
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<ULong, Int> {
        var value = 0uL
        var shift = 0
        var offset = start
        while (offset < data.size && shift <= 63) {
            val byte = data[offset++].toInt() and 0xff
            value = value or ((byte and 0x7f).toULong() shl shift)
            if (byte and 0x80 == 0) return value to (offset - start)
            shift += 7
        }
        error("Truncated varint")
    }

    private fun List<Field>.single(number: Int): Field {
        val fields = filter { it.number == number }
        assertEquals("field $number count", 1, fields.size)
        return fields.single()
    }
}
