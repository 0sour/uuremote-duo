package com.sour.duoremote.ui.streaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSettingsStateTest {

    @Test
    fun exposesHostActionsWithSimpleActionNumbers() {
        val state = StreamSettingsState("test")
        val host = state.categories.first { it.id == "host" }
        val actions = host.rows.filter { it.action == StreamSettingAction.HOST_ACTION }
        assertEquals(listOf(2, 13, 10, 9, 12), actions.map { it.arg })
        val timer = host.rows.first { it.action == StreamSettingAction.SHUTDOWN_TIMER }
        assertEquals(listOf("关闭", "30 分钟", "1 小时", "2 小时"), timer.options)
    }

    @Test
    fun syncShutdownMirrorsSelectedCountdown() {
        val state = StreamSettingsState("test")
        state.syncShutdown(120)
        val row = state.categories.first { it.id == "host" }.rows.first { it.title == "定时关机" }
        assertEquals(3, row.selected)
        assertTrue(row.desc.contains("2 小时"))

        state.syncShutdown(0)
        val cleared = state.categories.first { it.id == "host" }.rows.first { it.title == "定时关机" }
        assertEquals(0, cleared.selected)
    }

    @Test
    fun syncHostInfoShowsGeneralMetrics() {
        val state = StreamSettingsState("test")
        state.syncHostInfo(
            com.sour.duoremote.protocol.proto.HostGeneralMetrics(
                supportTouch = true,
                systemSoundSupport = 0,
                winOsVersion = 11,
            ),
        )
        val row = state.categories.first { it.id == "host" }.rows.first { it.title == "主机信息" }
        assertEquals("Windows 版本码 11 · 触屏", row.value)
    }

    @Test
    fun syncPrivacyMirrorsHostConfirmedMode() {
        val state = StreamSettingsState("test")
        state.syncPrivacy(mode = 2, known = true, pending = false, notice = "已开启隐私保护")
        val row = state.categories.first { it.id == "security" }.rows.first { it.title == "防窥屏" }
        assertEquals(1, row.selected)
        assertEquals("已开启隐私保护", row.desc)
    }

    @Test
    fun syncsCodecTrueColorAndHdrIntoPictureRows() {
        val state = StreamSettingsState("test")
        state.syncFrom(
            StreamingUiState(),
            com.sour.duoremote.data.DuoSettings(
                codec = "h265",
                trueColor = true,
                hdr = true,
            ),
        )
        val picture = state.categories.first { it.id == "picture" }
        val codec = picture.rows.first { it.title == "视频编码" }
        assertEquals(1, codec.selected)
        assertEquals(StreamSettingAction.CODEC, codec.action)
        assertTrue(picture.rows.first { it.title == "真彩 4:4:4" }.on)
        assertTrue(picture.rows.first { it.title == "HDR" }.on)
    }
}
