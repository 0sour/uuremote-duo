package com.sour.duoremote.protocol.proto

/**
 * Privacy screen / screen protection RPC (`Main 21/22` field 7 / response field 3).
 *
 * Request:
 *   Main { 1: seq, 2: timestamp, 21: RpcRequest {
 *     1: RequestHeader { 1: request_id }
 *     7: PrivateScreenSettingRequest {
 *       1: enable (mode != off)
 *       2: privacy_type
 *     }
 *   } }
 *
 * `privacy_type`: 1 = off (PS_NOT_SET), 2 = normal privacy (PS_NORMAL_PRIVACY),
 * 3 = enhanced privacy / host screen off (PS_ENHANCED_PRIVACY).
 *
 * Response:
 *   Main { 22: RpcResponse {
 *     1: ResponseHeader { 1: request_id }
 *     3: PrivateScreenSettingResponse { 1: error_code, 2: req_privacy_type, 3: cur_privacy_type }
 *   } }
 */
data class PrivacyRpcResponse(
    val requestId: Long,
    val errorCode: Int,
    val requestedMode: Int,
    val currentMode: Int,
)

object PrivacyScreenCodec {

    const val MODE_OFF = 1
    const val MODE_PRIVACY = 2
    const val MODE_SCREEN_OFF = 3

    const val MAIN_RPC_REQUEST = 21
    const val MAIN_RPC_RESPONSE = 22

    private const val RPC_HEADER = 1
    private const val RPC_PRIVACY_SCREEN = 7
    private const val RESPONSE_PRIVACY_SCREEN = 3

    fun encodeSetting(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        mode: Int,
    ): ByteArray {
        require(mode in MODE_OFF..MODE_SCREEN_OFF) { "invalid privacy mode" }
        val body = ProtoWriter().apply {
            integer(1, if (mode != MODE_OFF) 1L else 0L)
            integer(2, mode.toLong())
        }.toByteArray()
        val header = ProtoWriter().apply { integer(1, requestId) }.toByteArray()
        val rpc = ProtoWriter().apply {
            message(RPC_HEADER, header)
            message(RPC_PRIVACY_SCREEN, body)
        }.toByteArray()
        return ProtoWriter().apply {
            integer(1, seq)
            integer(2, timestamp)
            message(MAIN_RPC_REQUEST, rpc)
        }.toByteArray()
    }

    fun parseResponse(bytes: ByteArray): PrivacyRpcResponse? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_RESPONSE) ?: return null
        val fields = ProtoLite.fields(rpc) ?: return null
        val header = fields.firstOrNull { it.number == RPC_HEADER && it.wire == 2 }?.bytes
            ?: return null
        val requestId = ProtoLite.fields(header)
            ?.firstOrNull { it.number == 1 && it.wire == 0 }
            ?.value
            ?: return null
        val body = fields.firstOrNull { it.number == RESPONSE_PRIVACY_SCREEN && it.wire == 2 }?.bytes
            ?: return null
        var errorCode = 0
        var requested = 0
        var current = 0
        for (field in ProtoLite.fields(body) ?: return null) {
            if (field.wire != 0) continue
            when (field.number) {
                1 -> errorCode = field.value.toInt()
                2 -> requested = field.value.toInt()
                3 -> current = field.value.toInt()
            }
        }
        return PrivacyRpcResponse(
            requestId = requestId,
            errorCode = errorCode,
            requestedMode = requested,
            currentMode = current,
        )
    }
}
