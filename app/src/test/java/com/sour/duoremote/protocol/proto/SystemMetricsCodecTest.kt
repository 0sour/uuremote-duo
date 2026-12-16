package com.sour.duoremote.protocol.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SystemMetricsCodecTest {

    @Test
    fun encodesGeneralRequestWithMetricIds() {
        val bytes = SystemMetricsCodec.encodeGeneralRequest(seq = 7, timestamp = 99)
        val main = ProtoLite.findMessage(bytes, 13)!!
        val ids = ProtoLite.fields(main)!!.filter { it.number == 1 && it.wire == 0 }.map { it.value }
        assertEquals(listOf(1L, 2L), ids)
    }

    @Test
    fun parsesGeneralMetrics() {
        val general = ProtoWriter().apply {
            integer(1, 1L)
            integer(2, 2L)
            integer(3, 11L)
        }.toByteArray()
        val metrics = ProtoWriter().apply {
            integer(1, 1L)
            message(3, general)
        }.toByteArray()
        val main = ProtoWriter().apply { message(13, metrics) }.toByteArray()

        assertEquals(HostGeneralMetrics(true, 2, 11), SystemMetricsCodec.parseGeneral(main))
        assertNull(SystemMetricsCodec.parseGeneral(ByteArray(0)))
    }
}
