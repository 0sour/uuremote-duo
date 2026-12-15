package com.sour.duoremote.protocol.rtc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class H264RtxSdpTest {

    private val offer = listOf(
        "v=0",
        "m=video 9 UDP/TLS/RTP/SAVPF 96 97 102 103",
        "a=rtpmap:96 VP8/90000",
        "a=rtpmap:97 rtx/90000",
        "a=fmtp:97 apt=96",
        "a=rtpmap:102 H264/90000",
        "a=rtcp-fb:102 nack",
        "a=fmtp:102 level-asymmetry-allowed=1;packetization-mode=1",
        "a=rtpmap:103 H265/90000",
    ).joinToString("\r\n")

    @Test
    fun addsRtxPayloadAndFmtp() {
        val out = H264RtxSdp.addH264Rtx(offer)
        val rtxPt = Regex("a=fmtp:(\\d+) apt=102").find(out)!!.groupValues[1]
        assertTrue(out.contains("m=video 9 UDP/TLS/RTP/SAVPF 96 97 102 103 $rtxPt"))
        assertTrue(out.contains("a=fmtp:$rtxPt apt=102"))
    }

    @Test
    fun preservesCrLf() {
        val out = H264RtxSdp.addH264Rtx(offer)
        assertTrue(out.contains("\r\n"))
        assertFalse(out.contains("\n\n"))
    }

    @Test
    fun leavesSdpWithoutH264Alone() {
        val sdp = "v=0\r\nm=video 9 UDP/TLS/RTP/SAVPF 96\r\na=rtpmap:96 VP8/90000"
        assertEquals(sdp, H264RtxSdp.addH264Rtx(sdp))
    }

    @Test
    fun doesNotAddSecondRtx() {
        val once = H264RtxSdp.addH264Rtx(offer)
        assertEquals(once, H264RtxSdp.addH264Rtx(once))
    }

    @Test
    fun skipsPayloadTypesAlreadyInUse() {
        val crowded = listOf(
            "m=video 9 UDP/TLS/RTP/SAVPF 96 97 98 99 100 101 102 103 104",
            "a=rtpmap:96 VP8/90000",
            "a=rtpmap:97 rtx/90000",
            "a=rtpmap:98 VP9/90000",
            "a=rtpmap:99 VP9/90000",
            "a=rtpmap:100 VP9/90000",
            "a=rtpmap:101 AV1/90000",
            "a=rtpmap:102 H264/90000",
            "a=rtpmap:103 AV1/90000",
            "a=rtpmap:104 H265/90000",
        ).joinToString("\n")
        val out = H264RtxSdp.addH264Rtx(crowded)
        assertTrue(out.contains("a=rtpmap:105 rtx/90000"))
    }
}
