package com.sour.duoremote.ui.settings

import com.sour.duoremote.BuildConfig
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.ui.home.DeviceSort
import com.sour.duoremote.ui.host.ScreenMode
import com.sour.duoremote.ui.host.SingleHost
import com.sour.duoremote.ui.input.GamepadMode
import com.sour.duoremote.ui.input.GamepadStyle

enum class SettingsCategory(val label: String) {
    PICTURE("画面"),
    SCREEN("屏幕"),
    SUPER("超级屏"),
    PERIPHERAL("外设"),
    SECURITY("安全"),
    NETWORK("网络"),
    APPEARANCE("外观"),
    ABOUT("关于"),
}

internal data class SettingChoice(
    val label: String,
    val selected: Boolean,
    /** Requires a paid plan; the shell marks it and blocks free accounts. */
    val vip: Boolean = false,
    val apply: () -> Unit,
)

internal data class SettingRow(
    val title: String,
    val description: String,
    val value: String,
    val action: () -> Unit,
    val adjust: ((Int) -> Unit)? = null,
    val danger: Boolean = false,
    val enabled: Boolean = true,
    val tag: String? = null,
    /** Discrete values offered by the shell's confirm-key picker. */
    val choices: List<SettingChoice>? = null,
)

internal fun settingsRows(
    category: SettingsCategory,
    settings: DuoSettings,
    onChange: (DuoSettings) -> Unit,
    onRestoreDefaults: () -> Unit,
    updateStatus: String? = null,
    onCheckUpdate: (() -> Unit)? = null,
): List<SettingRow> {
    fun row(
        title: String,
        description: String,
        value: String,
        enabled: Boolean = true,
        danger: Boolean = false,
        tag: String? = null,
        adjust: ((Int) -> Unit)? = null,
        action: (() -> Unit)? = null,
        choices: List<SettingChoice>? = null,
    ): SettingRow {
        val effectiveAdjust = adjust
        val effectiveAction: () -> Unit = action ?: { effectiveAdjust?.invoke(1) }
        return SettingRow(
            title = title,
            description = description,
            value = value,
            enabled = enabled,
            danger = danger,
            tag = tag,
            action = effectiveAction,
            adjust = effectiveAdjust,
            choices = choices,
        )
    }

    /** Cycles values for the legacy screens and exposes the same values to the picker. */
    fun <T> pick(
        values: List<T>,
        current: T,
        label: (T) -> String,
        vip: (T) -> Boolean = { false },
        apply: (T) -> Unit,
    ): Pair<(Int) -> Unit, List<SettingChoice>> {
        val index = values.indexOf(current).let { if (it < 0) 0 else it }
        val adjust: (Int) -> Unit = { delta ->
            val step = if (delta == 0) 1 else delta
            apply(values[(index + step + values.size) % values.size])
        }
        val choices = values.map { value ->
            SettingChoice(
                label = label(value),
                selected = value == current,
                vip = vip(value),
            ) { apply(value) }
        }
        return adjust to choices
    }

    fun <T> choiceRow(
        title: String,
        description: String,
        value: String,
        values: List<T>,
        current: T,
        label: (T) -> String,
        vip: (T) -> Boolean = { false },
        apply: (T) -> Unit,
    ): SettingRow {
        val (adjust, choices) = pick(values, current, label, vip, apply)
        return row(title, description, value, adjust = adjust, choices = choices)
    }

    fun boolRow(
        title: String,
        description: String,
        current: Boolean,
        vip: Boolean = false,
        apply: (Boolean) -> Unit,
    ): SettingRow = choiceRow(
        title = title,
        description = description,
        value = if (current) "开" else "关",
        values = listOf(true, false),
        current = current,
        label = { if (it) "开" else "关" },
        vip = { vip },
        apply = apply,
    )

    fun boolToggle(current: Boolean, apply: (Boolean) -> Unit): (Int) -> Unit = {
        apply(!current)
    }

    return when (category) {
        SettingsCategory.PICTURE -> listOf(
            choiceRow(
                "分辨率",
                "1080p / 720p",
                SettingOptions.resolutionLabel(settings.resolution),
                SettingOptions.resolutions,
                settings.resolution,
                SettingOptions::resolutionLabel,
            ) { onChange(settings.copy(resolution = it)) },
            choiceRow(
                "帧率",
                "30 / 60 / 90 / 144 FPS；高帧率需主机支持",
                SettingOptions.fpsLabel(settings.fps),
                SettingOptions.fps,
                settings.fps,
                SettingOptions::fpsLabel,
                vip = { it > 30 },
            ) { onChange(settings.copy(fps = it)) },
            choiceRow(
                "画质",
                "流畅 / 清晰 / 高清 / 原画",
                SettingOptions.qualityLabel(settings.quality),
                SettingOptions.qualities,
                settings.quality,
                SettingOptions::qualityLabel,
                vip = { it == "bluray" },
            ) { onChange(settings.copy(quality = it)) },
            choiceRow(
                "码率上限",
                "自动或 20–500 Mbps；高码率需网络支持",
                SettingOptions.bitrateLabel(settings.bitrateMbps),
                SettingOptions.bitrates,
                settings.bitrateMbps,
                SettingOptions::bitrateLabel,
                vip = { it > 0 },
            ) { onChange(settings.copy(bitrateMbps = it)) },
            choiceRow(
                "视频编码",
                "H.265 更省带宽；设备不支持时自动回退 H.264，重连后生效",
                if (settings.codec == "h265") "H.265" else "H.264",
                listOf("h264", "h265"),
                if (settings.codec == "h265") "h265" else "h264",
                { if (it == "h265") "H.265" else "H.264" },
            ) { onChange(settings.copy(codec = it)) },
            boolRow(
                "真彩 4:4:4",
                "请求 4:4:4 色度；需电脑与设备支持，VIP/SVIP 权益，重连后生效",
                settings.trueColor,
                vip = true,
            ) { onChange(settings.copy(trueColor = it)) },
            boolRow(
                "HDR",
                "请求 10-bit HDR 采集；需电脑与 HDR 显示支持，VIP/SVIP 权益，重连后生效",
                settings.hdr,
                vip = true,
            ) { onChange(settings.copy(hdr = it)) },
            choiceRow(
                "画面缩放",
                "适应 / 铺满 / 原始比例",
                SettingOptions.scaleLabel(settings.videoScale),
                SettingOptions.scales,
                settings.videoScale,
                SettingOptions::scaleLabel,
            ) { onChange(settings.copy(videoScale = it)) },
            boolRow(
                "上屏状态胶囊",
                "串流时在上屏显示实时分辨率、帧率和延迟",
                settings.osdEnabled,
            ) { onChange(settings.copy(osdEnabled = it)) },
            choiceRow(
                "上屏状态胶囊位置",
                "串流时上屏 OSD 的显示角落",
                SettingOptions.osdPositionLabel(settings.osdPosition),
                SettingOptions.osdPositions,
                settings.osdPosition,
                SettingOptions::osdPositionLabel,
            ) { onChange(settings.copy(osdPosition = it)) },
            choiceRow(
                "上屏状态胶囊透明度",
                "串流时上屏 OSD 的整体不透明度",
                SettingOptions.osdOpacityLabel(settings.osdOpacity),
                SettingOptions.osdOpacities,
                settings.osdOpacity,
                SettingOptions::osdOpacityLabel,
            ) { onChange(settings.copy(osdOpacity = it)) },
        )

        SettingsCategory.SCREEN -> listOf(
            choiceRow(
                "屏幕模式",
                "自动：有下屏用双屏，无下屏用单屏",
                screenModeLabel(settings.screenMode),
                ScreenMode.entries,
                settings.screenMode,
                ::screenModeLabel,
            ) { onChange(settings.copy(screenMode = it)) },
            choiceRow(
                "单屏宿主",
                "单屏模式下使用哪块屏",
                singleHostLabel(settings.singleHost),
                SingleHost.entries,
                settings.singleHost,
                ::singleHostLabel,
            ) { onChange(settings.copy(singleHost = it)) },
            boolRow(
                "后台小窗",
                "单屏串流时按 Home 进入画中画",
                settings.pipOnBackground,
            ) { onChange(settings.copy(pipOnBackground = it)) },
            boolRow(
                "串流时保持常亮",
                "防止上下屏在串流时自动息屏",
                settings.keepScreenOn,
            ) { onChange(settings.copy(keepScreenOn = it)) },
            choiceRow(
                "显示方向（本地旋转）",
                "副屏倒置时本地旋转画面；切换时画面缩放自动设为适应",
                SettingOptions.orientationLabel(settings.screenOrientation),
                SettingOptions.screenOrientations,
                settings.screenOrientation,
                SettingOptions::orientationLabel,
            ) { onChange(settings.copy(screenOrientation = it, videoScale = "fit")) },
            choiceRow(
                "设备排序",
                "主页与设备管理页的列表顺序",
                DeviceSort.fromStorage(settings.deviceSort).label,
                DeviceSort.entries,
                DeviceSort.fromStorage(settings.deviceSort),
                { it.label },
            ) { onChange(settings.copy(deviceSort = it.storage)) },
        )

        SettingsCategory.SUPER -> listOf(
            choiceRow(
                "分辨率",
                "超级屏分辨率；跟随当前屏幕最安全（VIP/SVIP 权益）",
                superScreenResolutionLabel(settings.superScreenResolution),
                listOf("follow", "1920x1080", "2560x1440", "3840x2160"),
                settings.superScreenResolution,
                ::superScreenResolutionLabel,
                vip = { true },
            ) { onChange(settings.copy(superScreenResolution = it)) },
            choiceRow(
                "缩放",
                "超级屏 DPI 缩放比例（VIP/SVIP 权益）",
                "${settings.superScreenScale}%",
                listOf(100, 125, 150, 175, 200),
                settings.superScreenScale,
                { "$it%" },
                vip = { true },
            ) { onChange(settings.copy(superScreenScale = it)) },
            row(
                "开启方式",
                "在串流中通过本地菜单「超级屏」开关进入/退出",
                "串流内",
                enabled = false,
                tag = "说明",
            ),
        )

        SettingsCategory.PERIPHERAL -> listOf(
            choiceRow(
                "手柄风格",
                "需与系统「手柄风格」保持一致",
                gamepadStyleLabel(settings.gamepadStyle),
                GamepadStyle.entries,
                settings.gamepadStyle,
                ::gamepadStyleLabel,
            ) { onChange(settings.copy(gamepadStyle = it)) },
            choiceRow(
                "手柄模式",
                "直连电脑走 gpd_*；桌面 / FPS / 模拟器在本机转成键鼠 RPC",
                GamepadMode.fromSettings(
                    settings.gamepadPassthrough,
                    settings.gamepadEmulation,
                ).label,
                GamepadMode.entries,
                GamepadMode.fromSettings(
                    settings.gamepadPassthrough,
                    settings.gamepadEmulation,
                ),
                { it.label },
            ) { mode ->
                onChange(
                    settings.copy(
                        gamepadPassthrough = mode.passthrough,
                        gamepadEmulation = mode.emulation,
                    ),
                )
            },
            boolRow(
                "振动",
                "远端 gpd_vibration",
                settings.vibration,
            ) { onChange(settings.copy(vibration = it)) },
            choiceRow(
                "摇杆死区",
                "中心不动区，默认 16%",
                SettingOptions.deadzoneLabel(settings.gamepadDeadzone),
                SettingOptions.deadzones,
                settings.gamepadDeadzone,
                SettingOptions::deadzoneLabel,
            ) { onChange(settings.copy(gamepadDeadzone = it)) },
            boolRow(
                "左摇杆 Y 反向",
                "仅影响远端直通",
                settings.invertLeftY,
            ) { onChange(settings.copy(invertLeftY = it)) },
            boolRow(
                "右摇杆 Y 反向",
                "仅影响远端直通",
                settings.invertRightY,
            ) { onChange(settings.copy(invertRightY = it)) },
            choiceRow(
                "触摸板灵敏度",
                "0.6×–2.5×，触摸板相对光标速度",
                SettingOptions.sensitivityLabel(settings.touchpadSensitivity),
                SettingOptions.sensitivities,
                settings.touchpadSensitivity,
                SettingOptions::sensitivityLabel,
            ) { onChange(settings.copy(touchpadSensitivity = it)) },
            choiceRow(
                "上屏输入",
                "串流画布接收的输入；双屏默认关闭防误触，单屏同样生效",
                when (settings.screenInput) {
                    "touch" -> "触屏"
                    "touchpad" -> "触摸板"
                    else -> "关闭"
                },
                listOf("off", "touch", "touchpad"),
                settings.screenInput,
                {
                    when (it) {
                        "touch" -> "触屏"
                        "touchpad" -> "触摸板"
                        else -> "关闭"
                    }
                },
            ) { onChange(settings.copy(screenInput = it)) },
            boolRow(
                "三指点按开键盘",
                "触摸板三指轻点展开键盘；可与系统手势冲突",
                settings.threeFingerKeyboard,
            ) { onChange(settings.copy(threeFingerKeyboard = it)) },
            boolRow(
                "音频输出",
                "播放电脑声音",
                settings.audio,
            ) { onChange(settings.copy(audio = it)) },
        )

        SettingsCategory.SECURITY -> listOf(
            boolRow(
                "剪贴板同步",
                "文字与图片双向同步；默认关闭",
                settings.clipboardSync,
            ) { onChange(settings.copy(clipboardSync = it)) },
            row(
                "仅观看",
                "本机不发送键鼠、手柄和文字；保持到手动关闭",
                if (settings.viewOnly) "开" else "关",
                danger = settings.viewOnly,
                adjust = boolToggle(settings.viewOnly) { onChange(settings.copy(viewOnly = it)) },
                choices = listOf(
                    SettingChoice("开", settings.viewOnly) { onChange(settings.copy(viewOnly = true)) },
                    SettingChoice("关", !settings.viewOnly) { onChange(settings.copy(viewOnly = false)) },
                ),
            ),
            boolRow(
                "断开后锁屏",
                "断开连接时锁定被控端电脑（需主机支持）",
                settings.lockOnDisconnect,
            ) { onChange(settings.copy(lockOnDisconnect = it)) },
            row(
                "防窥屏",
                "在串流内「串流设置 → 安全」切换隐私保护/关闭显示屏",
                "串流内",
                enabled = false,
                tag = "串流内",
            ),
        )

        SettingsCategory.NETWORK -> listOf(
            boolRow(
                "诊断统计",
                "默认开启：详情页显示 FPS/码率/RTT 与事件流；状态胶囊始终显示",
                settings.diagnostics,
            ) { onChange(settings.copy(diagnostics = it)) },
            boolRow(
                "自动重连",
                "网络中断后尝试恢复",
                settings.autoReconnect,
            ) { onChange(settings.copy(autoReconnect = it)) },
            row(
                "连接方式",
                "P2P 优先，失败后走中继",
                "自动",
                enabled = false,
                tag = "只读",
            ),
        )

        SettingsCategory.APPEARANCE -> listOf(
            choiceRow(
                "主题",
                "深色 / 浅色 / 跟随系统；视频画布与自制键盘键帽保持深色对比",
                themeLabel(settings.theme),
                listOf("dark", "light", "system"),
                settings.theme,
                ::themeLabel,
            ) { onChange(settings.copy(theme = it)) },
            choiceRow(
                "焦点环",
                "白色或纯青色",
                if (settings.focusRingStyle == "cyan") "纯青色" else "白色",
                listOf("white", "cyan"),
                settings.focusRingStyle,
                { if (it == "cyan") "纯青色" else "白色" },
            ) { onChange(settings.copy(focusRingStyle = it)) },
            boolRow(
                "触感反馈",
                "按键触感",
                settings.hapticFeedback,
            ) { onChange(settings.copy(hapticFeedback = it)) },
            boolRow(
                "按键音",
                "按键提示音",
                settings.soundFeedback,
            ) { onChange(settings.copy(soundFeedback = it)) },
        )

        SettingsCategory.ABOUT -> listOf(
            row(
                "版本",
                "DuoRemote 非官方客户端",
                BuildConfig.VERSION_NAME,
                enabled = false,
                tag = "只读",
            ),
            row(
                "许可证",
                "开源许可证",
                "GPL-3.0",
                enabled = false,
                tag = "只读",
            ),
            row(
                "签名材料",
                "已加密保存；不会写入日志",
                "已保存",
                enabled = false,
                tag = "只读",
            ),
            row(
                "检查更新",
                "检查国内源与 GitHub 上的最新版本",
                updateStatus ?: "检查",
                enabled = onCheckUpdate != null,
                action = onCheckUpdate,
            ),
            boolRow(
                "打开应用时自动检查更新",
                "启动后静默检查；发现新版本在左侧栏提示",
                settings.autoCheckUpdate,
            ) { onChange(settings.copy(autoCheckUpdate = it)) },
            row(
                "恢复默认",
                "不清除登录态、签名材料和设备列表",
                "恢复",
                danger = true,
                action = onRestoreDefaults,
            ),
        )
    }
}

private fun superScreenResolutionLabel(value: String): String = when (value) {
    "1920x1080" -> "1920×1080"
    "2560x1440" -> "2560×1440"
    "3840x2160" -> "3840×2160"
    else -> "跟随当前屏"
}

private fun screenModeLabel(value: ScreenMode): String = when (value) {
    ScreenMode.AUTO -> "自动"
    ScreenMode.DUAL -> "双屏"
    ScreenMode.SINGLE -> "单屏"
}

private fun singleHostLabel(value: SingleHost): String = when (value) {
    SingleHost.AUTO -> "自动"
    SingleHost.TOP -> "上屏"
    SingleHost.BOTTOM -> "下屏"
}

private fun gamepadStyleLabel(value: GamepadStyle): String = when (value) {
    GamepadStyle.XBOX -> "Xbox 模式"
    GamepadStyle.RETRO -> "Retro 模式"
}

private fun themeLabel(value: String): String = when (value) {
    "light" -> "浅色"
    "system" -> "跟随系统"
    else -> "深色"
}
