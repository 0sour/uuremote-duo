package com.sour.duoremote.protocol.proto

/**
 * Host capture failure report: `Main { 12: ReportError { 1: action, 2: error_code,
 * 3: error_msg, 4: type_value } }`.
 *
 * [action] is 0=desktop, 1=window, 2=MuMu, 3=hook. The error string is intentionally
 * represented by its length only: it can contain window titles or paths and must not
 * end up in a diagnostic log.
 */
data class ReportError(
    val action: Int,
    val errorCode: Int,
    val typeValue: Int,
    val messageLength: Int,
)

object ReportErrorCodec {

    fun parseMain(bytes: ByteArray): ReportError? {
        val body = ProtoLite.findMessage(bytes, 12) ?: return null
        var action = 0
        var errorCode = 0
        var typeValue = 0
        var messageLength = 0
        for (field in ProtoLite.fields(body) ?: return null) {
            when {
                field.number == 1 && field.wire == 0 -> action = field.value.toInt()
                field.number == 2 && field.wire == 0 -> errorCode = field.value.toInt()
                field.number == 3 && field.wire == 2 -> messageLength = field.bytes?.size ?: 0
                field.number == 4 && field.wire == 0 -> typeValue = field.value.toInt()
            }
        }
        return ReportError(action, errorCode, typeValue, messageLength)
    }
}
