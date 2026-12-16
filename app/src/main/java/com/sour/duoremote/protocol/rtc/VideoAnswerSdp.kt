package com.sour.duoremote.protocol.rtc

/**
 * Validates the host's SDP answer for the receive-only video m-line.
 *
 * H.265 requests keep H.264 as fallback in the offer, so an H.264 answer is accepted and
 * reported as a fallback. A rejected video m-line or an unsupported HEVC profile fails early
 * with a message the user can act on instead of a silent ICE timeout.
 */
object VideoAnswerSdp {

    /** Returns an error message when the answer is unusable, otherwise null. */
    fun validate(sdp: String, requestedCodec: String): String? {
        val lines = sdp.lineSequence().toList()
        val videoLine = lines.firstOrNull { it.startsWith("m=video ") }
        if (videoLine != null && videoLine.split(" ").getOrNull(1) == "0") {
            return "电脑拒绝了视频编码协商，请在设置中改用 H.264 后重连"
        }
        val h265Pts = lines.mapNotNull { line ->
            Regex("^a=rtpmap:(\\d+) H265/90000$")
                .find(line)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        }.toSet()
        val hasH265 = h265Pts.isNotEmpty() ||
            lines.any { it.startsWith("a=rtpmap:") && it.contains(" HEVC/") }
        val hasH264 = lines.any { it.startsWith("a=rtpmap:") && it.contains(" H264/") }
        if (!hasH265 && !hasH264) return "电脑未协商 H.264/H.265 视频编码"
        if (hasH265) {
            for (line in lines) {
                if (!line.startsWith("a=fmtp:")) continue
                val pt = line.removePrefix("a=fmtp:").substringBefore(' ').toIntOrNull() ?: continue
                if (pt !in h265Pts) continue
                val params = line.substringAfter(' ').split(';').mapNotNull {
                    val eq = it.indexOf('=')
                    if (eq <= 0) null else it.substring(0, eq).trim() to it.substring(eq + 1).trim()
                }.toMap()
                val profile = params["profile-id"]
                val txMode = params["tx-mode"]
                val don = params["sprop-max-don-diff"]
                if ((profile != null && profile != "1") ||
                    (txMode != null && txMode != "SRST") ||
                    (don != null && don != "0")
                ) {
                    return "电脑的 H.265 参数不兼容，请在设置中改用 H.264 后重连"
                }
            }
        }
        return null
    }

    /** "h265", "h264", or null when the answer contains neither. */
    fun negotiatedCodec(sdp: String): String? {
        val lines = sdp.lineSequence().toList()
        if (lines.any { it.startsWith("a=rtpmap:") && (it.contains(" H265/") || it.contains(" HEVC/")) }) {
            return VideoCodecPreferences.H265
        }
        if (lines.any { it.startsWith("a=rtpmap:") && it.contains(" H264/") }) {
            return VideoCodecPreferences.H264
        }
        return null
    }
}
