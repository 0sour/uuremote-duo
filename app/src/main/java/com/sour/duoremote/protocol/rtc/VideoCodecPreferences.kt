package com.sour.duoremote.protocol.rtc

import org.webrtc.MediaStreamTrack
import org.webrtc.RtpCapabilities

/**
 * Builds the offered video codec list while keeping RTX partner codecs.
 *
 * Passing only primary codec capabilities to [org.webrtc.RtpTransceiver.setCodecPreferences]
 * removes every RTX codec from the offer. Without RTX the sender cannot retransmit a lost
 * RTP packet, so one dropped packet leaves an incomplete frame in the receiver's packet
 * buffer until its ~3 s wait expires; the decoder then requests a keyframe and video stalls
 * for about three seconds. Keep each primary payload type's RTX codec (`apt` parameter) next
 * to it.
 */
object VideoCodecPreferences {

    const val H264 = "h264"
    const val H265 = "h265"

    private val H265_PARAMETERS = mapOf(
        "profile-id" to "1",
        "tier-flag" to "0",
        "level-id" to "123",
        "tx-mode" to "SRST",
        "sprop-max-don-diff" to "0",
    )

    fun h264WithRtx(
        capabilities: List<RtpCapabilities.CodecCapability>,
    ): List<RtpCapabilities.CodecCapability> = withRtx(capabilities, H264)

    /**
     * Selects codecs matching [requestedCodec]. H.265 requests keep H.264 second in the list
     * so the host can still answer H.264 when it has no HEVC encoder; H.264 requests never
     * offer H.265.
     */
    fun withRtx(
        capabilities: List<RtpCapabilities.CodecCapability>,
        requestedCodec: String = H264,
    ): List<RtpCapabilities.CodecCapability> {
        val requested = if (requestedCodec == H265) H265 else H264
        val names = if (requested == H265) listOf("H265", "H264") else listOf("H264")
        val used = capabilities.mapNotNull { it.preferredPayloadType.takeIf { pt -> pt > 0 } }
            .toMutableSet()
        val result = ArrayList<RtpCapabilities.CodecCapability>()
        for (name in names) {
            var primary = capabilities.filter { isCodec(it, name) && it.preferredPayloadType > 0 }
            if (primary.isEmpty() && name == "H265") {
                val pt = (96..127).firstOrNull { it !in used } ?: continue
                used += pt
                primary = listOf(syntheticH265(pt))
            }
            if (primary.isEmpty()) continue
            result += primary
            val payloadTypes = primary.mapTo(HashSet()) { it.preferredPayloadType }
            capabilities.filterTo(result) { codec ->
                codec.mimeType.equals("video/rtx", ignoreCase = true) &&
                    codec.parameters?.get("apt")?.toIntOrNull() in payloadTypes
            }
        }
        return result
    }

    private fun isCodec(codec: RtpCapabilities.CodecCapability, name: String): Boolean {
        val mime = codec.mimeType
        return mime.equals("video/$name", ignoreCase = true) ||
            (name == "H265" && mime.equals("video/HEVC", ignoreCase = true))
    }

    private fun syntheticH265(payloadType: Int) = RtpCapabilities.CodecCapability().apply {
        mimeType = "video/H265"
        name = "H265"
        preferredPayloadType = payloadType
        kind = MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
        clockRate = 90000
        parameters = H265_PARAMETERS.toMutableMap()
    }
}
