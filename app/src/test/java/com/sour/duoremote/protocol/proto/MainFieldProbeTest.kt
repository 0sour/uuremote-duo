package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Test

class MainFieldProbeTest {

    @Test
    fun reportsOnlyCaptureOrCodecRelatedFields() {
        val main = ProtoWriter().apply {
            integer(1, 7L)
            integer(2, 99L)
            message(7, ProtoWriter().apply { integer(1, 1L) }.toByteArray())
            message(15, ProtoWriter().apply { message(2, ByteArray(0)) }.toByteArray())
            message(18, ByteArray(1))
            message(25, ByteArray(2))
        }.toByteArray()

        assertEquals(listOf(7, 18), MainFieldProbe.interestingFields(main))
    }

    @Test
    fun returnsEmptyForInputOnlyMessages() {
        val main = ProtoWriter().apply {
            integer(1, 7L)
            message(20, ByteArray(1))
        }.toByteArray()

        assertEquals(emptyList<Int>(), MainFieldProbe.interestingFields(main))
    }
}
