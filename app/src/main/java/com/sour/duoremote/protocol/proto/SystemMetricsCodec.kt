package com.sour.duoremote.protocol.proto

/** `Main { 13: SystemMetrics { 1: metrics[], 2: response, 3: GeneralMetric } }` */
data class HostGeneralMetrics(
    val supportTouch: Boolean,
    val systemSoundSupport: Int,
    val winOsVersion: Int,
)

/**
 * Host general system metrics request/response (`Main 13`). The official client sends an empty
 * metrics list asking for GENERAL and SETTING after protocol ready; we only consume GENERAL.
 */
object SystemMetricsCodec {

    private const val MAIN_SYSTEM_METRICS = 13

    fun encodeGeneralRequest(seq: Long, timestamp: Long): ByteArray =
        ProtoWriter().apply {
            integer(1, seq)
            integer(2, timestamp)
            val metrics = ProtoWriter().apply {
                integer(1, 1L) // METRIC_GENERAL
                integer(1, 2L) // METRIC_SETTING
            }.toByteArray()
            message(MAIN_SYSTEM_METRICS, metrics)
        }.toByteArray()

    fun parseGeneral(bytes: ByteArray): HostGeneralMetrics? {
        val metrics = ProtoLite.findMessage(bytes, MAIN_SYSTEM_METRICS) ?: return null
        val general = ProtoLite.findMessage(metrics, 3) ?: return null
        var supportTouch = false
        var sound = 0
        var winOs = 0
        for (field in ProtoLite.fields(general).orEmpty()) {
            if (field.wire != 0) continue
            when (field.number) {
                1 -> supportTouch = field.value != 0L
                2 -> sound = field.value.toInt()
                3 -> winOs = field.value.toInt()
            }
        }
        return HostGeneralMetrics(supportTouch, sound, winOs)
    }
}
