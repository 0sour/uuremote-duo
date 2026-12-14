package com.sour.duoremote.protocol.proto

/**
 * Control-channel RPCs from the official `Main 21/22` family.
 *
 * The official client uses these to change capture behaviour after the session is up:
 *
 *   Main { 21: RpcRequest {
 *     1: RequestHeader { 1: request_id }
 *     5: CursorSettingRequest { 1: cursor_capture }
 *     11: VirtualMouseSwitchRequest { 1: enable }
 *   } }
 *
 * Both requests live in the same oneof (`p237qb.T5` in the official APK), so a request
 * carries exactly one of them. The response is a `Main 22` message with only a
 * `ResponseHeader { 1: request_id }` for these two families.
 *
 * Cursor **position** is not part of any of these messages: the host only sends shape,
 * hotspot and cursor type. The official client keeps the pointer position locally.
 */
object RemoteSettingsCodec {

    const val MAIN_RPC_REQUEST = 21
    const val MAIN_RPC_RESPONSE = 22

    private const val RPC_HEADER = 1
    private const val RPC_CURSOR_SETTING = 5
    private const val RPC_VIRTUAL_MOUSE = 11

    /** `CursorSettingRequest { cursor_capture }`; pass false to stop compositing the host cursor. */
    fun encodeCursorSetting(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        capture: Boolean,
    ): ByteArray = encodeRequest(
        seq = seq,
        timestamp = timestamp,
        requestId = requestId,
        bodyField = RPC_CURSOR_SETTING,
        body = ProtoWriter().apply { integer(1, if (capture) 1 else 0) }.toByteArray(),
    )

    /** `VirtualMouseSwitchRequest { enable }`; only send after the host advertised the feature. */
    fun encodeVirtualMouseSwitch(
        seq: Long,
        timestamp: Long,
        requestId: Long,
        enable: Boolean,
    ): ByteArray = encodeRequest(
        seq = seq,
        timestamp = timestamp,
        requestId = requestId,
        bodyField = RPC_VIRTUAL_MOUSE,
        body = ProtoWriter().apply { integer(1, if (enable) 1 else 0) }.toByteArray(),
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

    /** Returns the request id and the response body fields present, or null for other Main 22 traffic. */
    fun parseResponse(bytes: ByteArray): RpcResponse? {
        val rpc = ProtoLite.findMessage(bytes, MAIN_RPC_RESPONSE) ?: return null
        val fields = ProtoLite.fields(rpc) ?: return null
        val header = fields.firstOrNull { it.number == RPC_HEADER && it.wire == 2 }?.bytes
            ?: return null
        val requestId = ProtoLite.fields(header)
            ?.firstOrNull { it.number == 1 && it.wire == 0 }
            ?.value
            ?: return null
        val bodyFields = fields.mapNotNull { field ->
            if (field.number == RPC_HEADER) null else field.number
        }
        return RpcResponse(requestId, bodyFields)
    }

    data class RpcResponse(
        val requestId: Long,
        /** Non-header oneof field numbers; 5/11 are our request families, others belong to file/clipboard. */
        val bodyFields: List<Int>,
    )
}
