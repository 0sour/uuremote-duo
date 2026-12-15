package com.sour.duoremote.protocol.proto

/** `Main { 15: SystemStateChange { 1: SecureDesktop { ... } } }` */
data class SecureDesktopState(
    val locked: Boolean,
    val sasShown: Boolean,
    val clientUiReady: Boolean?,
)

/** `Main { 15: SystemStateChange { 3: PermissionState { ... } } }` */
data class PermissionState(
    val videoCaptureAllowed: Boolean,
    val contentVisible: Boolean,
)

/**
 * The subset of host system-state notifications that can explain a black or frozen picture:
 * UAC/lock-screen secure desktop and capture permission. Cursor shapes are handled separately.
 */
object SystemStateCodec {

    fun parseSecureDesktop(bytes: ByteArray): SecureDesktopState? {
        val state = ProtoLite.findMessage(bytes, 15) ?: return null
        val body = ProtoLite.findMessage(state, 1) ?: return null
        var locked = false
        var sasShown = false
        var clientUiReady: Boolean? = null
        for (field in ProtoLite.fields(body) ?: return null) {
            if (field.wire != 0) continue
            when (field.number) {
                1 -> locked = field.value != 0L
                2 -> sasShown = field.value != 0L
                6 -> clientUiReady = field.value != 0L
            }
        }
        return SecureDesktopState(locked, sasShown, clientUiReady)
    }

    fun parsePermission(bytes: ByteArray): PermissionState? {
        val state = ProtoLite.findMessage(bytes, 15) ?: return null
        val body = ProtoLite.findMessage(state, 3) ?: return null
        var videoAllowed = false
        var contentVisible = false
        for (field in ProtoLite.fields(body) ?: return null) {
            if (field.wire != 0) continue
            when (field.number) {
                2 -> videoAllowed = field.value != 0L
                3 -> contentVisible = field.value != 0L
            }
        }
        return PermissionState(videoAllowed, contentVisible)
    }
}
