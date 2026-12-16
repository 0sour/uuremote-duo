package com.sour.duoremote.session

import com.sour.duoremote.protocol.proto.CaptureSettingSync
import com.sour.duoremote.protocol.proto.PermissionState
import com.sour.duoremote.protocol.proto.ReportError
import com.sour.duoremote.protocol.proto.SecureDesktopState

/** A host-side event safe to surface in the UI (never carries raw host error strings). */
data class HostNotice(
    val id: Long,
    val text: String,
    val warning: Boolean = false,
)

/** Formats host protocol notifications into short, privacy-safe UI strings. */
object HostEventFormatter {
    fun reportError(error: ReportError): String {
        val surface = when (error.action) {
            0 -> "桌面"
            1 -> "窗口"
            2 -> "MuMu"
            3 -> "Hook"
            else -> "桌面"
        }
        return "电脑端采集异常（$surface · 错误码 ${error.errorCode}）"
    }

    fun captureSetting(sync: CaptureSettingSync): String? {
        if (sync.width <= 0 || sync.height <= 0) return null
        return buildString {
            append("电脑端画面：${sync.width}×${sync.height}")
            if (sync.fps > 0) append(" · ${sync.fps} FPS")
            if (sync.chromaFormat == 3) append(" · 4:4:4")
        }
    }

    fun secureDesktop(state: SecureDesktopState, previousLocked: Boolean?): String? = when {
        state.locked -> "电脑端已进入锁屏 / 安全桌面"
        previousLocked == true -> "电脑端已离开锁屏 / 安全桌面"
        else -> null
    }

    fun permission(state: PermissionState, previous: PermissionState?): String? = when {
        !state.videoCaptureAllowed -> "电脑端未允许画面采集"
        !state.contentVisible -> "电脑端画面当前不可见"
        previous != null && (!previous.videoCaptureAllowed || !previous.contentVisible) ->
            "电脑端已恢复画面采集"

        else -> null
    }
}
