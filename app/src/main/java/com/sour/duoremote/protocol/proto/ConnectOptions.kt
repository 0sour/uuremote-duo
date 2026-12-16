package com.sour.duoremote.protocol.proto

/**
 * Minimal protobuf writer for com.remote.store.proto.Connect / Main.
 *
 * Reconstructed from the TV 3.5.0 protocol:
 *   Main { 1: 1, 2: -1, 3: Capture, 4: Decoder, 8: 2, 11: FeatureFlag }
 *   Capture { 1: fps-class, 2: quality, 3: 1, 4: 2, 5: Resolution, 6: Resolution }
 *   Decoder { 1: fps, 2: 1, 3: width, 4: height }
 *   Resolution { 1: width, 2: height }
 *
 * The control event prefixes these bytes with 0x04 on the wire.
 */
object ConnectOptions {

    const val CAPTURE_DESKTOP = 1
    const val CAPTURE_FILE_TRANSFER = 5

    fun encode(
        width: Int = 1920,
        height: Int = 1080,
        fps: Int = 60,
        quality: Int = 3,
        maxBitrateMbps: Int = 0,
        codec: String = "h264",
        trueColor: Boolean = false,
        hdr: Boolean = false,
        features: FeatureFlags = FeatureFlags(),
        captureType: Int = CAPTURE_DESKTOP,
        typeValue: Int = -1,
        /** The controller's own device ID, not the controlled PC's ID. */
        deviceId: String? = null,
        clientVersion: String = "4.46.0",
        /**
         * The controller's physical display size. CaptureParams field 5 describes the
         * controller panel, not the requested stream size; the host feeds it into its
         * display-layout initialization. Keeping it at the stream size (e.g. 720p) makes
         * the host start at the stale layout and switch resolution mid-session.
         */
        localWidth: Int = width,
        localHeight: Int = height,
    ): ByteArray {
        require(width in 16..7680 && height in 16..4320) { "Invalid resolution" }
        require(localWidth in 16..7680 && localHeight in 16..4320) { "Invalid local resolution" }
        require(fps in 1..240) { "Invalid fps" }
        require(quality in 0..10) { "Invalid quality" }
        require(maxBitrateMbps in 0..500) { "Invalid bitrate" }

        val requestedResolution = ProtoWriter().apply {
            integer(1, width.toLong())
            integer(2, height.toLong())
        }.toByteArray()
        val localResolution = ProtoWriter().apply {
            integer(1, localWidth.toLong())
            integer(2, localHeight.toLong())
        }.toByteArray()

        val capture = ProtoWriter().apply {
            integer(1, fpsClass(fps).toLong())
            integer(2, quality.toLong())
            integer(3, 1)
            // 4 = ChooseType_RESOLUTION. Always pin the requested size from fields 5/6;
            // the follow-local path (2) let the host reconfigure capture on its own.
            integer(4, 4)
            message(5, localResolution)
            message(6, requestedResolution)
            integer(7, (if (trueColor) 3 else 1).toLong())
            if (maxBitrateMbps > 0) integer(8, maxBitrateMbps.toLong())
            if (hdr) integer(9, 1)
            // Keep the host out of automatic frame-quality mode and pin the frame counter to the
            // requested cadence. doke69 sets these explicitly; omitting them lets the host
            // reconfigure video settings on its own.
            integer(10, 0)
            integer(11, fps.toLong())
        }.toByteArray()

        val codecTypes = buildList {
            // Offer the selected codec first; keep H.264 as a decoder fallback so a host
            // without HEVC can still negotiate H.264 when H.265 was requested.
            if (codec == "h265") add(2)
            add(1)
        }
        val chromaFormats = if (trueColor) listOf(3, 1) else listOf(1)
        val decoders = codecTypes.flatMap { codecType ->
            chromaFormats.map { chroma ->
                ProtoWriter().apply {
                    integer(1, fps.toLong())
                    integer(2, codecType.toLong())
                    integer(3, width.toLong())
                    integer(4, height.toLong())
                    integer(5, chroma.toLong())
                }.toByteArray()
            }
        }

        return ProtoWriter().apply {
            integer(1, captureType.toLong())
            integer(2, typeValue.toLong())
            message(3, capture)
            decoders.forEach { message(4, it) }
            integer(8, 2)
            if (!deviceId.isNullOrBlank()) text(9, deviceId)
            // 1 = ControlConnectType_NORMAL; the host uses the same field to distinguish
            // assistance sessions, which can gate display changes.
            integer(10, 1)
            message(11, features.encode())
            text(12, clientVersion)
        }.toByteArray()
    }

    /** fps enum on the wire: 30=1, 60=2, 90=3, 144=4. */
    private fun fpsClass(fps: Int): Int = when (fps) {
        30 -> 1
        60 -> 2
        90 -> 3
        144 -> 4
        else -> 2
    }
}
