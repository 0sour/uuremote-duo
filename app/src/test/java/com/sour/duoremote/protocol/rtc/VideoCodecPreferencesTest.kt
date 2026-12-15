package com.sour.duoremote.protocol.rtc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.webrtc.MediaStreamTrack
import org.webrtc.RtpCapabilities

class VideoCodecPreferencesTest {

    private fun codec(
        mime: String,
        pt: Int,
        apt: Int? = null,
    ) = RtpCapabilities.CodecCapability().apply {
        mimeType = mime
        name = mime.substringAfter('/')
        preferredPayloadType = pt
        kind = MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
        clockRate = 90000
        parameters = apt?.let { mutableMapOf("apt" to it.toString()) } ?: mutableMapOf()
    }

    @Test
    fun keepsH264AndItsRtxButDropsOtherVideoCodecs() {
        val vp8 = codec("video/VP8", 96)
        val vp8Rtx = codec("video/rtx", 97, apt = 96)
        val h264 = codec("video/H264", 102)
        val h264Rtx = codec("video/rtx", 103, apt = 102)
        val av1 = codec("video/AV1", 45)

        val preferred = VideoCodecPreferences.h264WithRtx(
            listOf(vp8, vp8Rtx, h264, h264Rtx, av1),
        )

        assertEquals(listOf(102, 103), preferred.map { it.preferredPayloadType })
    }

    @Test
    fun keepsEveryH264ProfileAndItsRtxPartner() {
        val h264a = codec("video/H264", 102)
        val h264aRtx = codec("video/rtx", 103, apt = 102)
        val h264b = codec("video/H264", 104)
        val h264bRtx = codec("video/rtx", 105, apt = 104)

        val preferred = VideoCodecPreferences.h264WithRtx(
            listOf(h264a, h264b, h264aRtx, h264bRtx),
        )

        assertEquals(listOf(102, 104, 103, 105), preferred.map { it.preferredPayloadType })
    }

    @Test
    fun dropsRtxWithoutMatchingPayloadType() {
        val h264 = codec("video/H264", 102)
        val orphanRtx = codec("video/rtx", 105, apt = 104)
        val malformedRtx = codec("video/rtx", 106, apt = null)

        val preferred = VideoCodecPreferences.h264WithRtx(listOf(h264, orphanRtx, malformedRtx))

        assertEquals(listOf(102), preferred.map { it.preferredPayloadType })
    }

    @Test
    fun returnsEmptyWhenHostOnlyOffersOtherCodecs() {
        val preferred = VideoCodecPreferences.h264WithRtx(
            listOf(codec("video/VP8", 96), codec("video/rtx", 97, apt = 96)),
        )

        assertTrue(preferred.isEmpty())
    }
}
