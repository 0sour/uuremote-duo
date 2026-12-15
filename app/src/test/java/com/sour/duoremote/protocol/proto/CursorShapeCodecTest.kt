package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CursorShapeCodecTest {

    private val png = byteArrayOf(
        0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
    )

    @Test
    fun parsesCursorShapeHotspotAndPng() {
        val image = ProtoWriter().apply {
            integer(1, 14)
            integer(2, 15)
            integer(3, 48)
            integer(4, 48)
            message(5, png)
        }.toByteArray()
        val cursor = ProtoWriter().apply { message(2, image) }.toByteArray()
        val main = ProtoWriter().apply {
            integer(1, 1)
            integer(2, 123)
            message(15, cursor)
        }.toByteArray()

        val parsed = CursorShapeCodec.parseMain(main) as CursorMessage.Shape
        assertEquals(14, parsed.image.hotspotX)
        assertEquals(15, parsed.image.hotspotY)
        assertEquals(48, parsed.image.width)
        assertEquals(48, parsed.image.height)
        assertArrayEquals(png, parsed.image.png)
    }

    @Test
    fun stateOnlyCursorMessageHasNoImage() {
        val state = ProtoWriter().apply {
            message(1, ProtoWriter().apply { integer(3, -1) }.toByteArray())
        }.toByteArray()
        val main = ProtoWriter().apply { message(15, state) }.toByteArray()

        assertEquals(CursorMessage.State, CursorShapeCodec.parseMain(main))
    }

    @Test
    fun ignoresMessagesWithoutCursorField() {
        val main = ProtoWriter().apply {
            integer(1, 1)
            integer(2, 2)
        }.toByteArray()
        assertNull(CursorShapeCodec.parseMain(main))
    }
}
