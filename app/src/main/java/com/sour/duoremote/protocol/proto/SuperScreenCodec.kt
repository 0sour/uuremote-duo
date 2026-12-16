package com.sour.duoremote.protocol.proto

/**
 * Super-screen RPCs in the `Main 21/22` family.
 *
 * Enter request:
 *   Main { 1: seq, 2: timestamp, 21: RpcRequest {
 *     1: RequestHeader { 1: request_id }
 *     26: EnterSuperScreenRequest {
 *       1: reason (1 = manual)
 *       2: ScreenResolution { 1: width, 2: height }
 *       3: dpi_scale
 *     }
 *   } }
 *
 * Quit request:
 *   Main { 1: seq, 2: timestamp, 21: RpcRequest {
 *     1: RequestHeader { 1: request_id }
 *     14: QuitSuperScreenRequest {}
 *   } }
 *
 * Response:
 *   Main { 22: RpcResponse {
 *     1: ResponseHeader { 1: request_id }
 *     22: EnterSuperScreenResponse { 1: error_code }
 *     10: QuitSuperScreenResponse { 1: error_code }
 *   } }
 */
data class SuperRpcResponse(
    val requestId: Long,
    val isEnter: Boolean,
    val errorCode: Int,
)

data class VideoTrackRpcResponse(
    val requestId: Long,
    val errorCode: Int,
)

object SuperScreenCodec {

    const val MAIN_RPC_REQUEST = 21
    const val MAIN_RPC_RESPONSE = 22

    private const val RPC_HEADER = 1
    private const val RPC_QUIT_SUPER_SCREEN = 14
    private const val RPC_ENTER_SUPER_SCREEN = 26
    private const val RPC_CAPTURE_SETTING = 2
    private const val RPC_CREATE_VIRTUAL_DISPLAY = 12
    private const val RPC_REMOVE_VIRTUAL_DISPLAY = 13
    private const val RPC_SEND_VIDEO_TRACK = 15
    private const val RESPONSE_QUIT_SUPER_SCREEN = 10
    private const val RESPONSE_SEND_VIDEO_TRACK = 11
    private const val RESPONSE_ENTER_SUPER_SCREEN = 22
    private const val ENTER_REASON_MANUAL = 1L

    fun encodeEnter(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        width: Int,
        height: Int,
        dpi: Int,
    ): ByteArray {
        val resolution = ProtoWriter().apply {
            integer(1, width.toLong())
            integer(2, height.toLong())
        }.toByteArray()
        val body = ProtoWriter().apply {
            integer(1, ENTER_REASON_MANUAL)
            message(2, resolution)
            integer(3, dpi.toLong())
        }.toByteArray()
        return encodeRequest(seq, timestamp, requestId, RPC_ENTER_SUPER_SCREEN, body)
    }

    fun encodeQuit(seq: Long, timestamp: Long, requestId: Long): ByteArray =
        encodeRequest(seq, timestamp, requestId, RPC_QUIT_SUPER_SCREEN, ByteArray(0))

    /**
     * `CaptureSettingRequest` (RpcRequest field 2) full snapshot used to resize the
     * active super screen and change its DPI/refresh rate without losing quality.
     */
    fun encodeCaptureSetting(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        screenId: Int,
        fps: Int,
        quality: Int,
        cursorCapture: Boolean,
        width: Int,
        height: Int,
        resolutionType: Int,
        dpi: Int,
        bitrateMbps: Int,
        chromaFormat: Int = 1,
        enableHdr: Boolean = false,
        codecType: Int = 1,
    ): ByteArray {
        val fpsEnum = when (fps) {
            30 -> 1
            60 -> 2
            90 -> 3
            144 -> 4
            else -> 0
        }
        val body = ProtoWriter().apply {
            integer(1, fpsEnum.toLong())
            integer(2, quality.toLong())
            if (cursorCapture) integer(3, 1L)
            integer(4, screenId.toLong())
            if (width > 0 && height > 0) {
                integer(5, width.toLong())
                integer(6, height.toLong())
            }
            integer(7, chromaFormat.toLong())
            if (bitrateMbps > 0) integer(8, bitrateMbps.toLong())
            if (dpi > 0) integer(9, dpi.toLong())
            integer(10, resolutionType.toLong())
            if (enableHdr) integer(11, 1L)
            integer(13, codecType.toLong())
            integer(18, fps.toLong())
        }.toByteArray()
        return encodeRequest(seq, timestamp, requestId, RPC_CAPTURE_SETTING, body)
    }

    /** RpcRequest field 12: create virtual displays; repeat [count] 16:9-ish hints. */
    fun encodeCreateVirtualDisplay(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        width: Int,
        height: Int,
        count: Int = 1,
    ): ByteArray {
        val resolution = ProtoWriter().apply {
            integer(1, width.toLong())
            integer(2, height.toLong())
        }.toByteArray()
        val body = ProtoWriter().apply {
            repeat(count.coerceIn(1, 4)) { message(1, resolution) }
            integer(2, count.toLong())
        }.toByteArray()
        return encodeRequest(seq, timestamp, requestId, RPC_CREATE_VIRTUAL_DISPLAY, body)
    }

    /** RpcRequest field 13: remove one or more virtual screens by screen id. */
    fun encodeRemoveVirtualDisplay(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        screenIds: List<Int>,
    ): ByteArray {
        val body = ProtoWriter().apply {
            screenIds.forEach { integer(1, it.toLong()) }
        }.toByteArray()
        return encodeRequest(seq, timestamp, requestId, RPC_REMOVE_VIRTUAL_DISPLAY, body)
    }

    /**
     * `CaptureSettingRequest` selecting a different remote screen (`screen_id` only,
     * resolution_type=0 so the host switches capture without resizing the display).
     */
    fun encodeSelectScreen(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        screenId: Int,
        fps: Int,
        quality: Int,
        cursorCapture: Boolean,
        bitrateMbps: Int,
        chromaFormat: Int = 1,
        enableHdr: Boolean = false,
        codecType: Int = 1,
    ): ByteArray = encodeCaptureSetting(
        seq = seq,
        timestamp = timestamp,
        requestId = requestId,
        screenId = screenId,
        fps = fps,
        quality = quality,
        cursorCapture = cursorCapture,
        width = 0,
        height = 0,
        resolutionType = 0,
        dpi = 0,
        bitrateMbps = bitrateMbps,
        chromaFormat = chromaFormat,
        enableHdr = enableHdr,
        codecType = codecType,
    )

    private fun encodeRequest(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        bodyField: Int,
        body: ByteArray,
    ): ByteArray {
        val header = ProtoWriter().apply { integer(1, requestId) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(RPC_HEADER, header)
            message(bodyField, body)
        }.toByteArray()
        return ProtoWriter().apply {
            integer(1, seq)
            integer(2, timestamp)
            message(MAIN_RPC_REQUEST, rpc)
        }.toByteArray()
    }

    /** RpcResponse for create/remove virtual display (body fields 8/9 carry error_code in field 1). */
    data class VirtualDisplayRpcResponse(
        val requestId: Long,
        val isCreate: Boolean,
        val errorCode: Int,
    )

    fun parseVirtualDisplayResponse(bytes: ByteArray): VirtualDisplayRpcResponse? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_RESPONSE) ?: return null
        val fields = ProtoLite.fields(rpc) ?: return null
        val header = fields.firstOrNull { it.number == RPC_HEADER && it.wire == 2 }?.bytes ?: return null
        val requestId = ProtoLite.fields(header)
            ?.firstOrNull { it.number == 1 && it.wire == 0 }?.value ?: return null
        val create = fields.firstOrNull { it.number == 8 && it.wire == 2 }
        val remove = fields.firstOrNull { it.number == 9 && it.wire == 2 }
        val body = create ?: remove ?: return null
        val errorCode = body.bytes?.let { ProtoLite.fields(it) }
            ?.firstOrNull { it.number == 1 && it.wire == 0 }?.value?.toInt() ?: 0
        return VirtualDisplayRpcResponse(requestId, create != null, errorCode)
    }

    /** `SendVideoTrackRequest` (RpcRequest field 15): select the WebRTC video track of a screen. */
    fun encodeSendVideoTrack(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        trackIndices: List<Int>,
    ): ByteArray {
        val body = ProtoWriter().apply {
            trackIndices.forEach { integer(1, it.toLong()) }
        }.toByteArray()
        return encodeRequest(seq, timestamp, requestId, RPC_SEND_VIDEO_TRACK, body)
    }

    /** Parses `SendVideoTrackResponse` (Main 22 RpcResponse field 11). */
    fun parseVideoTrackResponse(bytes: ByteArray): VideoTrackRpcResponse? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_RESPONSE) ?: return null
        val fields = ProtoLite.fields(rpc) ?: return null
        val header = fields.firstOrNull { it.number == RPC_HEADER && it.wire == 2 }?.bytes ?: return null
        val requestId = ProtoLite.fields(header)
            ?.firstOrNull { it.number == 1 && it.wire == 0 }?.value ?: return null
        val body = fields.firstOrNull { it.number == RESPONSE_SEND_VIDEO_TRACK && it.wire == 2 }
            ?.bytes ?: return null
        val errorCode = ProtoLite.fields(body)
            ?.firstOrNull { it.number == 1 && it.wire == 0 }?.value?.toInt() ?: 0
        return VideoTrackRpcResponse(requestId, errorCode)
    }

    /** Returns the parsed super-screen response, or null for other Main 22 traffic. */
    fun parseResponse(bytes: ByteArray): SuperRpcResponse? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_RESPONSE) ?: return null
        val fields = ProtoLite.fields(rpc) ?: return null
        val header = fields.firstOrNull { it.number == RPC_HEADER && it.wire == 2 }?.bytes
            ?: return null
        val requestId = ProtoLite.fields(header)
            ?.firstOrNull { it.number == 1 && it.wire == 0 }
            ?.value
            ?: return null
        val enter = fields.firstOrNull { it.number == RESPONSE_ENTER_SUPER_SCREEN && it.wire == 2 }
        val quit = fields.firstOrNull { it.number == RESPONSE_QUIT_SUPER_SCREEN && it.wire == 2 }
        val body = enter ?: quit ?: return null
        val errorCode = body.bytes
            ?.let { ProtoLite.fields(it) }
            ?.firstOrNull { it.number == 1 && it.wire == 0 }
            ?.value
            ?.toInt()
            ?: 0
        return SuperRpcResponse(
            requestId = requestId,
            isEnter = enter != null,
            errorCode = errorCode,
        )
    }
}
