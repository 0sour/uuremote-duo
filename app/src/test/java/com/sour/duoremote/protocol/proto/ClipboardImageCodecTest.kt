package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardImageCodecTest {

    @Test
    fun encodesAndParsesFormatListAskAndDataBlocks() {
        val list = ClipboardImageCodec.parseIncoming(
            ClipboardImageCodec.encodeFormatList(1, 2, 77, listOf(13, 17)),
        ) as ClipboardIncoming.FormatList
        assertEquals(77L, list.id)
        assertEquals(listOf(13, 17), list.formatIds)

        val ask = ClipboardImageCodec.parseIncoming(
            ClipboardImageCodec.encodeFormatAsk(1, 2, 78, 17, "key-1"),
        ) as ClipboardIncoming.FormatAsk
        assertEquals(78L, ask.id)
        assertEquals(17, ask.formatId)
        assertEquals("key-1", ask.blockKey)

        val block = ClipboardImageCodec.parseIncoming(
            ClipboardImageCodec.encodeDataBlock(1, 2, 79, "key-1", 3, byteArrayOf(1, 2, 3)),
        ) as ClipboardIncoming.DataBlock
        assertEquals(79L, block.id)
        assertEquals("key-1", block.blockKey)
        assertEquals(3, block.blockId)
        assertArrayEquals(byteArrayOf(1, 2, 3), block.data)
    }

    @Test
    fun encodesAndParsesConfirmResponses() {
        val confirm = ClipboardImageCodec.parseIncoming(
            ClipboardImageCodec.encodeFormatConfirm(1, 2, 80, 1, "key-1", 4),
        ) as ClipboardIncoming.FormatConfirm
        assertEquals(80L, confirm.id)
        assertEquals(1, confirm.err)
        assertEquals("key-1", confirm.blockKey)
        assertEquals(4, confirm.blockCount)

        val blockConfirm = ClipboardImageCodec.parseIncoming(
            ClipboardImageCodec.encodeBlockConfirm(1, 2, 81, "key-1", 2, 1),
        ) as ClipboardIncoming.BlockConfirm
        assertEquals(81L, blockConfirm.id)
        assertEquals("key-1", blockConfirm.blockKey)
        assertEquals(2, blockConfirm.blockId)
        assertEquals(1, blockConfirm.err)

        assertNull(ClipboardImageCodec.parseIncoming(ClipboardCodec.encodeTextRequest(1, "text")))
        assertNull(ClipboardImageCodec.parseIncoming(ByteArray(0)))
    }

    @Test
    fun dibRoundTripPreservesArgbPixels() {
        val source = ClipboardImageCodec.ImageData(
            width = 2,
            height = 2,
            argb = intArrayOf(
                0xff112233.toInt(),
                0x80445566.toInt(),
                0xff778899.toInt(),
                0xffaabbcc.toInt(),
            ),
        )
        val dib = ClipboardImageCodec.imageToDib(source)
        assertNotNull(dib)
        assertEquals(124, dib!![0].toInt() and 0xff)
        val decoded = ClipboardImageCodec.dibToImage(dib)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.width)
        assertEquals(2, decoded.height)
        assertArrayEquals(source.argb, decoded.argb)
    }

    @Test
    fun decodes24BitBottomUpDibWithOpaqueAlpha() {
        val header = ByteArray(40)
        header[0] = 40
        header[4] = 2 // width = 2
        header[8] = 1 // height = 1 (bottom-up)
        header[12] = 1 // planes
        header[14] = 24 // bit count
        // compression 0 at 16
        // stride = 8 bytes for 2 pixels at 24bpp
        val pixels = byteArrayOf(
            0x33, 0x22, 0x11, // B G R -> 0xff112233
            0x66, 0x55, 0x44, // B G R -> 0xff445566
            0, 0,
        )
        val decoded = ClipboardImageCodec.dibToImage(header + pixels)
        assertNotNull(decoded)
        assertArrayEquals(
            intArrayOf(0xff112233.toInt(), 0xff445566.toInt()),
            decoded!!.argb,
        )
        assertTrue(decoded.width == 2 && decoded.height == 1)
    }

    @Test
    fun decodesUtf16LeWithTrailingNul() {
        val bytes = "你好A\u0000".encodeToByteArray()
        // encode as UTF-16LE manually
        val text = "你好A"
        val utf16 = ByteArray((text.length + 1) * 2)
        text.forEachIndexed { index, c ->
            utf16[index * 2] = (c.code and 0xff).toByte()
            utf16[index * 2 + 1] = ((c.code ushr 8) and 0xff).toByte()
        }
        assertEquals(text, ClipboardImageCodec.decodeUtf16Le(utf16))
        assertNull(ClipboardImageCodec.decodeUtf16Le(byteArrayOf(1)))
    }
}
