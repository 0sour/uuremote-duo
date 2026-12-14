package com.sour.duoremote.protocol.rtc

/**
 * Adds an H.264 RTX payload to a local SDP offer.
 *
 * The bundled WebRTC SDK does not advertise H.264 RTX in its receiver capabilities, so
 * [org.webrtc.VideoCodecPreferences] cannot negotiate it. The native receiver still builds an
 * RTX receive stream when the SDP contains `rtx/90000` with `apt=<h264-pt>`, so we add it to
 * the offer before `setLocalDescription`.
 *
 * Without RTX a single lost RTP packet leaves the frame assembler waiting for the missing
 * sequence number; later frames are head-of-line blocked until the ~3s keyframe timeout. That
 * matches the observed stalls: input keeps working, `packetsReceived` rises, `framesReceived`
 * stops, `packetsLost=0`, `nack=0`, and recovery waits for the next keyframe.
 */
object H264RtxSdp {

    private const val RTX_MIN = 96
    private const val RTX_MAX = 127

    /** Returns [sdp] unchanged when there is no H.264 video section or RTX already exists. */
    fun addH264Rtx(sdp: String): String {
        val newline = if (sdp.contains("\r\n")) "\r\n" else "\n"
        val lines = sdp.split(newline).toMutableList()
        val videoIndex = lines.indexOfFirst { it.startsWith("m=video ") }
        if (videoIndex < 0) return sdp

        val videoLine = lines[videoIndex]
        val parts = videoLine.split(" ")
        if (parts.size < 4) return sdp
        val used = parts.drop(3).mapNotNull { it.toIntOrNull() }.toMutableSet()
        lines.mapNotNullTo(used) { line ->
            Regex("^a=rtpmap:(\\d+) ").find(line)?.groupValues?.get(1)?.toIntOrNull()
        }

        val h264Pt = lines.asSequence()
            .mapNotNull { line ->
                val match = Regex("^a=rtpmap:(\\d+) H264/90000$").find(line)
                match?.groupValues?.get(1)?.toIntOrNull()
            }
            .firstOrNull { it in used }
            ?: return sdp

        val alreadyHasRtx = lines.any { line ->
            line.startsWith("a=fmtp:") && line.contains("apt=$h264Pt")
        }
        if (alreadyHasRtx) return sdp

        val rtxPt = (RTX_MIN..RTX_MAX).firstOrNull { it !in used } ?: return sdp
        val insertAt = lines.indexOfLast { it.startsWith("a=fmtp:$h264Pt ") }
            .let { if (it >= 0) it + 1 else videoIndex + 1 }

        lines[videoIndex] = (parts + rtxPt.toString()).joinToString(" ")
        lines.add(insertAt, "a=rtpmap:$rtxPt rtx/90000")
        lines.add(insertAt + 1, "a=fmtp:$rtxPt apt=$h264Pt")
        return lines.joinToString(newline)
    }
}
