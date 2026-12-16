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
    fun h265RequestOffersH265FirstWithH264FallbackAndRtx() {
        val h264 = codec("video/H264", 102)
        val h264Rtx = codec("video/rtx", 103, apt = 102)
        val h265 = codec("video/H265", 104)
        val h265Rtx = codec("video/rtx", 105, apt = 104)

        val preferred = VideoCodecPreferences.withRtx(
            listOf(h264, h265, h264Rtx, h265Rtx),
            VideoCodecPreferences.H265,
        )

        assertEquals(listOf(104, 105, 102, 103), preferred.map { it.preferredPayloadType })
    }

    @Test
    fun h265RequestSynthesizesCapabilityWhenMissing() {
        val h264 = codec("video/H264", 102)
        val vp8 = codec("video/VP8", 96)

        val preferred = VideoCodecPreferences.withRtx(
            listOf(vp8, h264),
            VideoCodecPreferences.H265,
        )

        val names = preferred.map { it.name }
        assertEquals(listOf("H265", "H264"), names)
        val synthetic = preferred.first()
        assertEquals("video/H265", synthetic.mimeType)
        assertEquals(90000, synthetic.clockRate)
        assertEquals("1", synthetic.parameters["profile-id"])
        assertEquals("SRST", synthetic.parameters["tx-mode"])
    }

    @Test
    fun h264RequestNeverOffersH265() {
        val preferred = VideoCodecPreferences.withRtx(
            listOf(codec("video/H264", 102), codec("video/H265", 104)),
            VideoCodecPreferences.H264,
        )
        assertEquals(listOf("H264"), preferred.map { it.name })
    }

    @Test
    fun returnsEmptyWhenHostOnlyOffersOtherCodecs() {
        val preferred = VideoCodecPreferences.h264WithRtx(
            listOf(codec("video/VP8", 96), codec("video/rtx", 97, apt = 96)),
        )

        assertTrue(preferred.isEmpty())
    }
}
