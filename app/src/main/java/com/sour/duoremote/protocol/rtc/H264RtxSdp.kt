package com.sour.duoremote.protocol.rtc

/**
 * SDP offer munging for UU's receive-only WebRTC video section.
 *
 * The bundled WebRTC SDK does not advertise H.264/H.265 RTX in its receiver capabilities, so
 * [org.webrtc.VideoCodecPreferences] cannot negotiate it. The native receiver still builds
 * an RTX receive stream when the SDP contains `rtx/90000` with `apt=<primary-pt>`, so we add
 * it to the offer before `setLocalDescription`.
 *
 * Without RTX a single lost RTP packet leaves the frame assembler waiting for the missing
 * sequence number; later frames are head-of-line blocked until the ~3s keyframe timeout. That
 * matches the observed stalls: input keeps working, `packetsReceived` rises, `framesReceived`
 * stops, `packetsLost=0`, `nack=0`, and recovery waits for the next keyframe.
 */
object H264RtxSdp {

    private const val RTX_MIN = 96
    private const val RTX_MAX = 127

    /** Canonical H.265 receiver fmtp accepted by the host (matches doke69's working offer). */
    private const val H265_FMTP =
        "profile-id=1;tier-flag=0;level-id=123;tx-mode=SRST;sprop-max-don-diff=0"

    /** Returns [sdp] unchanged when there is no H.264 video section or RTX already exists. */
    fun addH264Rtx(sdp: String): String = addRtxFor(sdp, listOf("H264"))

    /** Prepares an offer for the requested codec. */
    fun prepareOffer(sdp: String, requestedCodec: String = VideoCodecPreferences.H264): String {
        val hasH265 = videoPayloadTypes(sdp, "H265").isNotEmpty()
        return if (hasH265) {
            addRtxFor(normalizeH265Fmtp(sdp), listOf("H265", "H264"))
        } else {
            addRtxFor(sdp, listOf("H264"))
        }
    }

    /** Adds an RTX payload for every listed codec payload type that lacks one. */
    fun addRtxFor(sdp: String, codecNames: List<String>): String {
        val newline = if (sdp.contains("\r\n")) "\r\n" else "\n"
        val lines = sdp.split(newline).toMutableList()
        val videoIndex = lines.indexOfFirst { it.startsWith("m=video ") }
        if (videoIndex < 0) return sdp
        val used = lines.mapNotNullTo(mutableSetOf()) { line ->
            Regex("^a=rtpmap:(\\d+) ").find(line)?.groupValues?.get(1)?.toIntOrNull()
        }
        lines.getOrNull(videoIndex)?.split(" ")?.drop(3)?.mapNotNullTo(used) { it.toIntOrNull() }

        for (codecName in codecNames) {
            val pts = lines.asSequence()
                .mapNotNull { line ->
                    Regex("^a=rtpmap:(\\d+) ${Regex.escape(codecName)}/90000$")
                        .find(line)
                        ?.groupValues
                        ?.get(1)
                        ?.toIntOrNull()
                }
                .filter { it in used }
                .toList()
            for (pt in pts) {
                val alreadyHasRtx = lines.any { line ->
                    Regex("^a=fmtp:(\\d+) apt=${Regex.escape(pt.toString())}(?:;|$)")
                        .containsMatchIn(line)
                }
                if (alreadyHasRtx) continue
                val rtxPt = (RTX_MIN..RTX_MAX).firstOrNull { it !in used } ?: continue
                used += rtxPt
                val parts = lines[videoIndex].split(" ").toMutableList()
                parts += rtxPt.toString()
                lines[videoIndex] = parts.joinToString(" ")
                val insertAt = lines.indexOfLast { it.startsWith("a=fmtp:$pt ") }
                    .let { if (it >= 0) it + 1 else videoIndex + 1 }
                lines.add(insertAt, "a=rtpmap:$rtxPt rtx/90000")
                lines.add(insertAt + 1, "a=fmtp:$rtxPt apt=$pt")
            }
        }
        return lines.joinToString(newline)
    }

    /** Rewrites H.265 fmtp to the single-layer Main/SRST profile the host accepts. */
    fun normalizeH265Fmtp(sdp: String): String {
        val newline = if (sdp.contains("\r\n")) "\r\n" else "\n"
        val lines = sdp.split(newline).toMutableList()
        val videoIndex = lines.indexOfFirst { it.startsWith("m=video ") }
        if (videoIndex < 0) return sdp
        val pts = lines.asSequence()
            .mapNotNull { line ->
                Regex("^a=rtpmap:(\\d+) H265/90000$")
                    .find(line)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull()
            }
            .toList()
        for (pt in pts) {
            val desired = "a=fmtp:$pt $H265_FMTP"
            val fmtpIndex = lines.indexOfFirst { it.startsWith("a=fmtp:$pt ") || it == "a=fmtp:$pt" }
            if (fmtpIndex >= 0) {
                lines[fmtpIndex] = desired
            } else {
                val rtpmapIndex = lines.indexOfFirst { it == "a=rtpmap:$pt H265/90000" }
                if (rtpmapIndex >= 0) lines.add(rtpmapIndex + 1, desired)
            }
        }
        return lines.joinToString(newline)
    }

    private fun videoPayloadTypes(sdp: String, codecName: String): List<Int> = sdp.lineSequence()
        .mapNotNull { line ->
            Regex("^a=rtpmap:(\\d+) ${Regex.escape(codecName)}/90000$")
                .find(line)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        }
        .toList()
}
