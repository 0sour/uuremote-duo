package com.sour.duoremote.protocol.rtc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAnswerSdpTest {

    private val h265Answer = listOf(
        "v=0",
        "m=video 9 UDP/TLS/RTP/SAVPF 104 105",
        "a=rtpmap:104 H265/90000",
        "a=fmtp:104 profile-id=1;tier-flag=0;level-id=120;tx-mode=SRST;sprop-max-don-diff=0",
        "a=rtpmap:105 rtx/90000",
        "a=fmtp:105 apt=104",
    ).joinToString("\r\n")

    private val h264Answer = listOf(
        "v=0",
        "m=video 9 UDP/TLS/RTP/SAVPF 102 103",
        "a=rtpmap:102 H264/90000",
        "a=fmtp:102 level-asymmetry-allowed=1;packetization-mode=1;profile-level-id=42e01f",
        "a=rtpmap:103 rtx/90000",
        "a=fmtp:103 apt=102",
    ).joinToString("\r\n")

    @Test
    fun acceptsMainProfileH265Answer() {
        assertNull(VideoAnswerSdp.validate(h265Answer, VideoCodecPreferences.H265))
        assertEquals(VideoCodecPreferences.H265, VideoAnswerSdp.negotiatedCodec(h265Answer))
    }

    @Test
    fun acceptsH264FallbackWhenH265WasRequested() {
        assertNull(VideoAnswerSdp.validate(h264Answer, VideoCodecPreferences.H265))
        assertEquals(VideoCodecPreferences.H264, VideoAnswerSdp.negotiatedCodec(h264Answer))
    }

    @Test
    fun rejectsPortZeroVideoAnswer() {
        val rejected = "v=0\r\nm=video 0 UDP/TLS/RTP/SAVPF 104\r\na=rtpmap:104 H265/90000"
        val error = VideoAnswerSdp.validate(rejected, VideoCodecPreferences.H265)
        assertNotNull(error)
        assertTrue(error!!.contains("H.264"))
    }

    @Test
    fun rejectsIncompatibleH265Profile() {
        val bad = h265Answer.replace("profile-id=1", "profile-id=2")
        val error = VideoAnswerSdp.validate(bad, VideoCodecPreferences.H265)
        assertNotNull(error)
        assertTrue(error!!.contains("H.265"))
    }

    @Test
    fun rejectsAnswerWithoutVideoCodec() {
        val error = VideoAnswerSdp.validate(
            "v=0\r\nm=video 9 UDP/TLS/RTP/SAVPF 96\r\na=rtpmap:96 VP8/90000",
            VideoCodecPreferences.H264,
        )
        assertNotNull(error)
        assertNull(VideoAnswerSdp.negotiatedCodec("v=0\r\na=rtpmap:96 VP8/90000"))
    }
}
