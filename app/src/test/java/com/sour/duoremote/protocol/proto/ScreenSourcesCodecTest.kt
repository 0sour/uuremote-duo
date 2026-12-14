package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenSourcesCodecTest {

    @Test
    fun parsesSourceIdsAndCurrentScreen() {
        val first = ProtoWriter().apply { integer(1, 0L) }.toByteArray()
        val second = ProtoWriter().apply { integer(1, 1L) }.toByteArray()
        val screens = ProtoWriter().apply {
            message(1, first)
            message(1, second)
            integer(2, 1L)
        }.toByteArray()
        val main = ProtoWriter().apply { message(7, screens) }.toByteArray()

        assertEquals(ScreenSources(listOf(0, 1), current = 1), ScreenSourcesCodec.parseMain(main))
    }

    @Test
    fun ignoresOtherMainFields() {
        val main = ProtoWriter().apply {
            message(8, ProtoWriter().apply { integer(1, 0L) }.toByteArray())
        }.toByteArray()

        assertNull(ScreenSourcesCodec.parseMain(main))
    }
}
