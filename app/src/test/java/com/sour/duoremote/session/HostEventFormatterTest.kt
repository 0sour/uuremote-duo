package com.sour.duoremote.session

import com.sour.duoremote.protocol.proto.CaptureSettingSync
import com.sour.duoremote.protocol.proto.PermissionState
import com.sour.duoremote.protocol.proto.ReportError
import com.sour.duoremote.protocol.proto.SecureDesktopState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostEventFormatterTest {

    @Test
    fun reportErrorNeverIncludesHostMessageText() {
        val text = HostEventFormatter.reportError(
            ReportError(action = 0, errorCode = 7, typeValue = 2, messageLength = 120),
        )
        assertEquals("电脑端采集异常（桌面 · 错误码 7）", text)
    }

    @Test
    fun captureSettingFormatsOnlyValidResolution() {
        assertNull(HostEventFormatter.captureSetting(CaptureSettingSync(60, 1, 0, 0, 0)))
        assertEquals(
            "电脑端画面：2560×1440 · 144 FPS · 4:4:4",
            HostEventFormatter.captureSetting(
                CaptureSettingSync(144, 1, 0, 2560, 1440, chromaFormat = 3),
            ),
        )
    }

    @Test
    fun secureDesktopEmitsOnLockTransitionsOnly() {
        assertEquals(
            "电脑端已进入锁屏 / 安全桌面",
            HostEventFormatter.secureDesktop(SecureDesktopState(true, false, null), false),
        )
        assertNull(HostEventFormatter.secureDesktop(SecureDesktopState(false, false, null), false))
        assertEquals(
            "电脑端已离开锁屏 / 安全桌面",
            HostEventFormatter.secureDesktop(SecureDesktopState(false, false, null), true),
        )
    }

    @Test
    fun permissionReportsBlockedAndRecoveredStates() {
        assertEquals(
            "电脑端未允许画面采集",
            HostEventFormatter.permission(PermissionState(false, false), null),
        )
        assertEquals(
            "电脑端画面当前不可见",
            HostEventFormatter.permission(PermissionState(true, false), null),
        )
        assertNull(
            HostEventFormatter.permission(
                PermissionState(true, true),
                PermissionState(true, true),
            ),
        )
        assertEquals(
            "电脑端已恢复画面采集",
            HostEventFormatter.permission(
                PermissionState(true, true),
                PermissionState(false, false),
            ),
        )
    }
}
