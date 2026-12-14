package com.sour.duoremote.protocol.rtc

import org.webrtc.RtpCapabilities

/**
 * Builds the offered H.264 list while keeping its RTX partner codecs.
 *
 * Passing only the `video/H264` capabilities to [org.webrtc.RtpTransceiver.setCodecPreferences]
 * removes every RTX codec from the offer. Without RTX the sender cannot retransmit a lost
 * RTP packet, so one dropped packet leaves an incomplete frame in the receiver's packet
 * buffer until its ~3 s wait expires; the decoder then requests a keyframe and video stalls
 * for about three seconds. Keep each H.264 payload type's RTX codec (`apt` parameter) next
 * to it.
 */
object VideoCodecPreferences {
    fun h264WithRtx(
        capabilities: List<RtpCapabilities.CodecCapability>,
    ): List<RtpCapabilities.CodecCapability> {
        val h264 = capabilities.filter {
            it.mimeType.equals("video/H264", ignoreCase = true) &&
                it.preferredPayloadType > 0
        }
        if (h264.isEmpty()) return emptyList()
        val h264PayloadTypes = h264.mapTo(HashSet()) { it.preferredPayloadType }
        val rtx = capabilities.filter { codec ->
            codec.mimeType.equals("video/rtx", ignoreCase = true) &&
                codec.parameters?.get("apt")?.toIntOrNull() in h264PayloadTypes
        }
        return h264 + rtx
    }
}
