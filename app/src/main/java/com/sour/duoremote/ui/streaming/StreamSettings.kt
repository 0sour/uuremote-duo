package com.sour.duoremote.ui.streaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.protocol.proto.HostGeneralMetrics
import com.sour.duoremote.ui.settings.SettingOptions
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.input.GamepadMode
import com.sour.duoremote.ui.input.GamepadStyle
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.theme.DuoMonoStyle
import kotlin.math.roundToInt

enum class StreamSettingType { SEG, SWITCH, VALUE, FIXED }

enum class StreamSettingTag { VIP, RECONNECT, FIXED }

enum class StreamSettingAction {
    NONE,
    FPS,
    QUALITY,
    RESOLUTION,
    BITRATE,
    CODEC,
    TRUE_COLOR,
    HDR,
    INPUT,
    KEYBOARD,
    MUTE,
    SCALE,
    ORIENTATION,
    GAMEPAD_MODE,
    GAMEPAD_STYLE,
    DEADZONE,
    SENSITIVITY,
    VIBRATION,
    VIEW_ONLY,
    CLIPBOARD,
    SOUND,
    DRAG_LOCK,
    KEEP_SCREEN_ON,
    OSD_ENABLED,
    OSD_POSITION,
    OSD_OPACITY,
    THREE_FINGER,
    AUTO_RECONNECT,
    DIAGNOSTICS,
    INVERT_LEFT_Y,
    INVERT_RIGHT_Y,
    HAPTIC_FEEDBACK,
    PRIVACY,
    AUTO_LOCK,
    HOST_ACTION,
    SHUTDOWN_TIMER,
    HELP,
}

data class StreamSettingRow(
    val title: String,
    val desc: String,
    val type: StreamSettingType,
    val options: List<String> = emptyList(),
    val selected: Int = 0,
    val on: Boolean = false,
    val value: String = "",
    val range: Int = 0,
    val tag: StreamSettingTag? = null,
    /** Shows a VIP badge and blocks free accounts; unknown membership stays permissive. */
    val vip: Boolean = false,
    val action: StreamSettingAction = StreamSettingAction.NONE,
    val danger: Boolean = false,
    /** SimpleAction action number for HOST_ACTION rows. */
    val arg: Int = 0,
)

data class StreamSettingCategory(
    val id: String,
    val title: String,
    val sub: String,
    val desc: String,
    val icon: ImageVector,
    val rows: List<StreamSettingRow>,
)

class StreamSettingsState(private val version: String = "") {
    var categories by mutableStateOf(defaultCategories(version))
        private set
    var categoryId by mutableStateOf<String?>(null)

    val current: StreamSettingCategory?
        get() = categories.firstOrNull { it.id == categoryId }

    fun updateRow(
        catId: String,
        index: Int,
        transform: (StreamSettingRow) -> StreamSettingRow,
    ) {
        categories = categories.map { cat ->
            if (cat.id != catId) {
                cat
            } else {
                cat.copy(
                    rows = cat.rows.mapIndexed { rowIndex, row ->
                        if (rowIndex == index) transform(row) else row
                    },
                )
            }
        }
    }

    fun reset() {
        categories = defaultCategories(version)
    }

    fun syncFrom(ui: StreamingUiState, settings: DuoSettings, member: MemberState? = null) {
        val effective = member?.effective(settings) ?: settings
        val resolution = if (effective.resolution == "1280x720") "1280×720" else "1920×1080"
        updateByTitle("picture", "分辨率") {
            it.copy(value = resolution, desc = "当前 $resolution · 16:9")
        }
        setSeg(
            "picture",
            "画质",
            SettingOptions.qualities.indexOf(effective.quality).let { if (it < 0) 1 else it },
        )
        val bitrate = SettingOptions.bitrateLabel(effective.bitrateMbps)
        updateByTitle("picture", "码率上限") {
            it.copy(value = bitrate, desc = "当前 $bitrate")
        }
        setSeg(
            "picture",
            "帧率",
            SettingOptions.fps.indexOf(effective.fps).coerceAtLeast(0),
        )
        setSeg("picture", "视频编码", if (effective.codec == "h265") 1 else 0)
        setSwitch("picture", "真彩 4:4:4", effective.trueColor)
        setSwitch("picture", "HDR", effective.hdr)
        setSeg(
            "display",
            "画面缩放",
            SettingOptions.scales.indexOf(settings.videoScale).coerceAtLeast(0),
        )
        setSwitch("display", "串流时保持常亮", settings.keepScreenOn)
        setSwitch("display", "上屏状态胶囊", settings.osdEnabled)
        setSeg(
            "display",
            "上屏状态胶囊位置",
            SettingOptions.osdPositions.indexOf(settings.osdPosition).coerceAtLeast(0),
        )
        setSeg(
            "display",
            "上屏状态胶囊透明度",
            SettingOptions.osdOpacities.indexOf(settings.osdOpacity).coerceAtLeast(0),
        )
        setSeg(
            "display",
            "显示方向（本地旋转）",
            SettingOptions.screenOrientations.indexOf(settings.screenOrientation).coerceAtLeast(0),
        )
        setSeg(
            "gamepad",
            "手柄模式",
            GamepadMode.fromSettings(settings.gamepadPassthrough, settings.gamepadEmulation).ordinal,
        )
        setSeg("gamepad", "手柄风格", if (settings.gamepadStyle == GamepadStyle.RETRO) 1 else 0)
        setSeg(
            "gamepad",
            "摇杆死区",
            SettingOptions.deadzones.minByOrNull { kotlin.math.abs(it - settings.gamepadDeadzone) }
                ?.let { SettingOptions.deadzones.indexOf(it) } ?: 1,
        )
        setSwitch("gamepad", "左摇杆 Y 反向", settings.invertLeftY)
        setSwitch("gamepad", "右摇杆 Y 反向", settings.invertRightY)
        setSwitch("gamepad", "振动", settings.vibration)
        setSeg(
            "touchpad",
            "上屏输入",
            ScreenInputMode.fromStorage(settings.screenInput).ordinal,
        )
        setSeg(
            "touchpad",
            "触摸板灵敏度",
            SettingOptions.nearestSensitivityIndex(settings.touchpadSensitivity),
        )
        setSwitch("touchpad", "拖拽锁", ui.dragLock)
        setSwitch("touchpad", "三指点按开键盘", settings.threeFingerKeyboard)
        setSeg("touchpad", "键盘模式", ui.kbMode.ordinal)
        val muted = !settings.audio || ui.muted
        updateByTitle("sound", "音频输出") {
            it.copy(selected = if (muted) 1 else 0, desc = if (muted) "当前已静音" else "使用设备扬声器")
        }
        setSwitch("sound", "按键音", settings.soundFeedback)
        setSwitch("sound", "触感反馈", settings.hapticFeedback)
        setSwitch("network", "自动重连", settings.autoReconnect)
        setSwitch("network", "诊断统计", settings.diagnostics)
        setSwitch("security", "仅观看", settings.viewOnly)
        setSwitch("security", "剪贴板同步", settings.clipboardSync)
        setSwitch("security", "断开后锁屏", settings.lockOnDisconnect)
        updateByTitle("security", "防窥屏") {
            it.copy(desc = "防窥：隐私保护 / 关闭被控端显示屏")
        }
    }

    /** Mirrors Main 13 host general metrics into the read-only host info row. */
    fun syncHostInfo(metrics: HostGeneralMetrics?) {
        val value = if (metrics == null) {
            "—"
        } else {
            buildString {
                append("Windows 版本码 ").append(metrics.winOsVersion)
                if (metrics.supportTouch) append(" · 触屏")
                if (metrics.systemSoundSupport != 0) append(" · 声音支持 ${metrics.systemSoundSupport}")
            }
        }
        updateByTitle("host", "主机信息") { it.copy(value = value) }
    }

    /** Mirrors the local scheduled-shutdown countdown into the host category row. */
    fun syncShutdown(minutes: Int) {
        val selected = when (minutes) {
            30 -> 1
            60 -> 2
            120 -> 3
            else -> 0
        }
        val desc = when (minutes) {
            30, 60, 120 -> "将在 ${if (minutes == 60) "1 小时" else if (minutes == 120) "2 小时" else "$minutes 分钟"}后发送关机请求（需保持连接）"
            else -> "本机倒计时发送关机请求；需保持连接"
        }
        updateByTitle("host", "定时关机") {
            it.copy(selected = selected, desc = desc)
        }
    }

    /** Mirrors the host-confirmed privacy mode and request state into the security row. */
    fun syncPrivacy(mode: Int, known: Boolean, pending: Boolean, notice: String?) {
        val selected = (mode.coerceIn(1, 3)) - 1
        val desc = when {
            pending -> "正在等待电脑确认屏幕保护模式…"
            !notice.isNullOrBlank() -> notice
            known -> "当前由电脑端确认"
            else -> "防窥：隐私保护 / 关闭被控端显示屏"
        }
        updateByTitle("security", "防窥屏") {
            it.copy(selected = selected, desc = desc)
        }
    }

    private fun setSeg(catId: String, title: String, selected: Int) {
        updateByTitle(catId, title) { it.copy(selected = selected.coerceIn(0, (it.options.size - 1).coerceAtLeast(0))) }
    }

    private fun setSwitch(catId: String, title: String, on: Boolean) {
        updateByTitle(catId, title) { it.copy(on = on) }
    }

    private fun updateByTitle(catId: String, title: String, transform: (StreamSettingRow) -> StreamSettingRow) {
        val cat = categories.firstOrNull { it.id == catId } ?: return
        val index = cat.rows.indexOfFirst { it.title == title }
        if (index >= 0) updateRow(catId, index, transform)
    }
}

private fun defaultCategories(version: String): List<StreamSettingCategory> = listOf(
    StreamSettingCategory(
        "picture", "画面", "分辨率 · 帧率 · 编码",
        "调整画质、帧率与编码；画面和帧率改动在重连后生效。",
        Icons.Outlined.BarChart,
        listOf(
            StreamSettingRow("分辨率", "当前 1920×1080 · 16:9", StreamSettingType.VALUE, value = "1920×1080", tag = StreamSettingTag.RECONNECT, action = StreamSettingAction.RESOLUTION),
            StreamSettingRow("画质", "越高越清晰，占用更多带宽", StreamSettingType.SEG, options = SettingOptions.qualities.map { SettingOptions.qualityLabel(it) }, selected = 1, tag = StreamSettingTag.VIP, action = StreamSettingAction.QUALITY),
            StreamSettingRow("码率上限", "当前 自动 · 自适应", StreamSettingType.VALUE, value = "自动", tag = StreamSettingTag.VIP, action = StreamSettingAction.BITRATE),
            StreamSettingRow("帧率", "高帧率需要更多带宽", StreamSettingType.SEG, options = listOf("30", "60", "90", "144"), selected = 1, tag = StreamSettingTag.VIP, action = StreamSettingAction.FPS),
            StreamSettingRow("视频编码", "H.265 更省带宽；设备不支持时自动回退 H.264，重连后生效", StreamSettingType.SEG, options = listOf("H.264", "H.265"), selected = 0, tag = StreamSettingTag.RECONNECT, action = StreamSettingAction.CODEC),
            StreamSettingRow("真彩 4:4:4", "4:4:4 色度；需电脑与设备支持，VIP/SVIP 权益，重连后生效", StreamSettingType.SWITCH, tag = StreamSettingTag.RECONNECT, vip = true, action = StreamSettingAction.TRUE_COLOR),
            StreamSettingRow("HDR", "10-bit HDR 采集；需电脑与 HDR 支持，VIP/SVIP 权益，重连后生效", StreamSettingType.SWITCH, tag = StreamSettingTag.RECONNECT, vip = true, action = StreamSettingAction.HDR),
            StreamSettingRow("解码", "本机硬件解码（MediaCodec）", StreamSettingType.FIXED, value = "硬件"),
        ),
    ),
    StreamSettingCategory(
        "display", "显示", "缩放 · 胶囊 · 常亮",
        "画面缩放、上屏状态胶囊与常亮策略。",
        Icons.Outlined.DesktopWindows,
        listOf(
            StreamSettingRow("画面缩放", "适应会保留黑边，填充会裁切", StreamSettingType.SEG, options = listOf("适应", "填充", "原始"), selected = 0, action = StreamSettingAction.SCALE),
            StreamSettingRow("串流时保持常亮", "防止上下屏息屏", StreamSettingType.SWITCH, on = true, action = StreamSettingAction.KEEP_SCREEN_ON),
            StreamSettingRow(
                "上屏状态胶囊",
                "关闭后隐藏上屏只读 OSD",
                StreamSettingType.SWITCH,
                on = true,
                action = StreamSettingAction.OSD_ENABLED,
            ),
            StreamSettingRow(
                "上屏状态胶囊位置",
                "上屏只读 OSD 的显示角落",
                StreamSettingType.SEG,
                options = listOf("左上", "右上", "左下", "右下"),
                selected = 0,
                action = StreamSettingAction.OSD_POSITION,
            ),
            StreamSettingRow(
                "上屏状态胶囊透明度",
                "上屏只读 OSD 的整体不透明度",
                StreamSettingType.SEG,
                options = listOf("100%", "80%", "60%", "40%"),
                selected = 0,
                action = StreamSettingAction.OSD_OPACITY,
            ),
            StreamSettingRow(
                "显示方向（本地旋转）",
                "副屏倒置时本地旋转画面；切换时缩放自动设为适应",
                StreamSettingType.SEG,
                options = listOf("自动", "0°", "90°", "180°", "270°"),
                selected = 0,
                action = StreamSettingAction.ORIENTATION,
            ),
        ),
    ),
    StreamSettingCategory(
        "gamepad", "手柄", "模式 · 手感 · 按键",
        "直连电脑走 gpd_*；桌面 / FPS / 模拟器在本机把按键与摇杆转成键鼠 RPC。",
        Icons.Outlined.SportsEsports,
        listOf(
            StreamSettingRow(
                "手柄模式",
                "直连电脑 / 桌面 / FPS / 模拟器",
                StreamSettingType.SEG,
                options = GamepadMode.entries.map { it.label },
                selected = 0,
                action = StreamSettingAction.GAMEPAD_MODE,
            ),
            StreamSettingRow("手柄风格", "需与系统「手柄风格」保持一致", StreamSettingType.SEG, options = listOf("Xbox 模式", "Retro 模式"), selected = 0, action = StreamSettingAction.GAMEPAD_STYLE),
            StreamSettingRow("摇杆死区", "越小越灵敏", StreamSettingType.SEG, options = listOf("8%", "16%", "25%"), selected = 1, action = StreamSettingAction.DEADZONE),
            StreamSettingRow("左摇杆 Y 反向", "仅影响远端直连", StreamSettingType.SWITCH, action = StreamSettingAction.INVERT_LEFT_Y),
            StreamSettingRow("右摇杆 Y 反向", "仅影响远端直连", StreamSettingType.SWITCH, action = StreamSettingAction.INVERT_RIGHT_Y),
            StreamSettingRow("振动", "使用远端手柄振动", StreamSettingType.SWITCH, on = true, action = StreamSettingAction.VIBRATION),
            StreamSettingRow("手柄说明", "直连规则与下屏触摸操作", StreamSettingType.VALUE, value = "打开", action = StreamSettingAction.HELP),
        ),
    ),
    StreamSettingCategory(
        "touchpad", "触摸板与键盘", "输入 · 灵敏度 · 键盘",
        "上下屏输入模式、触摸板手感和键盘形态。",
        Icons.Outlined.Mouse,
        listOf(
            StreamSettingRow("上屏输入", "串流画布接收的输入；双屏默认关闭防误触，单屏同样生效", StreamSettingType.SEG, options = listOf("关闭", "触屏", "触摸板"), selected = 0, action = StreamSettingAction.INPUT),
            StreamSettingRow("下屏输入", "固定为触摸板 + 键盘", StreamSettingType.FIXED, value = "触摸板"),
            StreamSettingRow("触摸板灵敏度", "0.6×–2.5×，触摸板相对光标速度", StreamSettingType.SEG, options = SettingOptions.sensitivities.map { SettingOptions.sensitivityLabel(it) }, selected = 2, action = StreamSettingAction.SENSITIVITY),
            StreamSettingRow("拖拽锁", "保持左键按下", StreamSettingType.SWITCH, action = StreamSettingAction.DRAG_LOCK),
            StreamSettingRow("三指点按开键盘", "可与系统手势冲突", StreamSettingType.SWITCH, on = true, action = StreamSettingAction.THREE_FINGER),
            StreamSettingRow("键盘模式", "自制键盘发按键，候选在上屏", StreamSettingType.SEG, options = listOf("自制键盘", "系统输入法"), selected = 0, action = StreamSettingAction.KEYBOARD),
        ),
    ),
    StreamSettingCategory(
        "sound", "声音", "输出 · 反馈",
        "远端音频输出开关与本机按键音。",
        Icons.Outlined.VolumeUp,
        listOf(
            StreamSettingRow("音频输出", "使用设备扬声器", StreamSettingType.SEG, options = listOf("设备扬声器", "静音"), selected = 0, action = StreamSettingAction.MUTE),
            StreamSettingRow("按键音", "自制键盘按键反馈", StreamSettingType.SWITCH, action = StreamSettingAction.SOUND),
            StreamSettingRow("触感反馈", "按键与操作触感", StreamSettingType.SWITCH, on = true, action = StreamSettingAction.HAPTIC_FEEDBACK),
        ),
    ),
    StreamSettingCategory(
        "network", "网络", "重连 · 诊断",
        "自动重连与详情页诊断统计。",
        Icons.Outlined.Wifi,
        listOf(
            StreamSettingRow("自动重连", "网络中断后自动尝试恢复", StreamSettingType.SWITCH, on = true, action = StreamSettingAction.AUTO_RECONNECT),
            StreamSettingRow("诊断统计", "详情页显示 FPS/码率/RTT 与事件流；状态胶囊始终显示", StreamSettingType.SWITCH, action = StreamSettingAction.DIAGNOSTICS),
        ),
    ),
    StreamSettingCategory(
        "security", "安全", "输入 · 防窥 · 剪贴板",
        "输入门控、屏幕保护、断开锁屏与剪贴板同步。",
        Icons.Outlined.Security,
        listOf(
            StreamSettingRow("仅观看", "本机输入不发送到远端", StreamSettingType.SWITCH, action = StreamSettingAction.VIEW_ONLY),
            StreamSettingRow("剪贴板同步", "双向同步文字与图片", StreamSettingType.SWITCH, action = StreamSettingAction.CLIPBOARD),
            StreamSettingRow(
                "防窥屏",
                "防窥：隐私保护 / 关闭被控端显示屏",
                StreamSettingType.SEG,
                options = listOf("关闭", "隐私保护", "关闭显示屏"),
                selected = 0,
                action = StreamSettingAction.PRIVACY,
            ),
            StreamSettingRow("断开后锁屏", "断开连接时锁定被控端电脑", StreamSettingType.SWITCH, action = StreamSettingAction.AUTO_LOCK),
        ),
    ),
    StreamSettingCategory(
        "host", "主机", "桌面 · 锁定 · 关机",
        "向被控端发送系统操作；重启、关机、锁屏会先确认。",
        Icons.Outlined.PowerSettingsNew,
        listOf(
            StreamSettingRow("显示桌面", "最小化被控端全部窗口", StreamSettingType.VALUE, value = "发送", action = StreamSettingAction.HOST_ACTION, arg = 2),
            StreamSettingRow("任务管理器", "打开被控端任务管理器", StreamSettingType.VALUE, value = "打开", action = StreamSettingAction.HOST_ACTION, arg = 13),
            StreamSettingRow("锁定电脑", "立即锁定被控端桌面，需要密码解锁", StreamSettingType.VALUE, value = "锁定", action = StreamSettingAction.HOST_ACTION, danger = true, arg = 10),
            StreamSettingRow("重启电脑", "向被控端发送重启请求", StreamSettingType.VALUE, value = "重启", action = StreamSettingAction.HOST_ACTION, danger = true, arg = 9),
            StreamSettingRow("关机", "关闭被控端电脑；未保存的工作可能丢失", StreamSettingType.VALUE, value = "关机", action = StreamSettingAction.HOST_ACTION, danger = true, arg = 12),
            StreamSettingRow(
                "定时关机",
                "本机倒计时发送关机请求；需保持连接",
                StreamSettingType.SEG,
                options = listOf("关闭", "30 分钟", "1 小时", "2 小时"),
                selected = 0,
                action = StreamSettingAction.SHUTDOWN_TIMER,
            ),
            StreamSettingRow(
                "主机信息",
                "主机通过 Main 13 SystemMetrics 上报的系统能力",
                StreamSettingType.FIXED,
                value = "—",
            ),
        ),
    ),
)

@Composable
fun StreamSettingsDrawer(
    state: StreamSettingsState,
    ui: StreamingUiState,
    settings: DuoSettings,
    member: MemberState,
    session: SessionController,
    deviceName: String,
    onClose: () -> Unit,
    onBackToMenu: () -> Unit,
    onUpdateSettings: (DuoSettings) -> Unit,
    onHelp: () -> Unit,
    onResetConfirmed: () -> Unit,
    onApplyConfirmed: () -> Unit,
    onConfirm: (String, String, String, Boolean, () -> Unit) -> Unit,
    onShowPicker: (PickerRequest) -> Unit,
    say: (String) -> Unit,
) {
    val outlineColor = LumaColors.Outline
    fun selectSeg(cat: StreamSettingCategory, index: Int, row: StreamSettingRow) {
        val qualityKeys = SettingOptions.qualities
        val allowed = when (row.action) {
            StreamSettingAction.FPS -> {
                val fps = row.options.getOrNull(index)?.toIntOrNull()
                fps == null || !member.known || member.allowsFps(fps)
            }

            StreamSettingAction.QUALITY -> {
                val key = qualityKeys.getOrElse(index) { "hd" }
                !member.known || member.allowsQuality(key)
            }

            else -> true
        }
        if (!allowed) {
            say("当前会员档位不支持该选项")
            return
        }
        state.updateRow(cat.id, cat.rows.indexOf(row)) { it.copy(selected = index) }
        when (row.action) {
            StreamSettingAction.FPS -> row.options.getOrNull(index)?.toIntOrNull()?.let {
                onUpdateSettings(settings.copy(fps = it))
            }

            StreamSettingAction.QUALITY -> onUpdateSettings(
                settings.copy(quality = qualityKeys[index.coerceIn(0, qualityKeys.lastIndex)]),
            )

            StreamSettingAction.CODEC -> onUpdateSettings(
                settings.copy(codec = if (index == 1) "h265" else "h264"),
            )

            StreamSettingAction.INPUT -> {
                val mode = ScreenInputMode.entries.getOrNull(index) ?: ScreenInputMode.OFF
                ui.selectScreenInput(mode)
                onUpdateSettings(settings.copy(screenInput = mode.storage))
                ui.logEvent("上屏输入：${mode.label}")
            }

            StreamSettingAction.KEYBOARD -> {
                releaseKeyboardModifiers(ui, session)
                session.releaseAllKeys()
                ui.selectKbMode(if (index == 0) KbMode.CUSTOM else KbMode.SYSTEM)
            }

            StreamSettingAction.MUTE -> {
                val muted = index == 1
                ui.muted = muted
                onUpdateSettings(settings.copy(audio = !muted))
                session.setAudioPlayout(!muted)
                state.updateRow(cat.id, cat.rows.indexOf(row)) {
                    it.copy(desc = if (muted) "当前已静音" else "使用设备扬声器")
                }
            }

            StreamSettingAction.SCALE -> onUpdateSettings(
                settings.copy(videoScale = SettingOptions.scales[index.coerceIn(0, SettingOptions.scales.lastIndex)]),
            )

            StreamSettingAction.ORIENTATION -> onUpdateSettings(
                settings.copy(
                    screenOrientation = SettingOptions.screenOrientations[
                        index.coerceIn(0, SettingOptions.screenOrientations.lastIndex)
                    ],
                    videoScale = "fit",
                ),
            )

            StreamSettingAction.OSD_POSITION -> onUpdateSettings(
                settings.copy(
                    osdPosition = SettingOptions.osdPositions.getOrElse(index) { "top_start" },
                ),
            )

            StreamSettingAction.OSD_OPACITY -> onUpdateSettings(
                settings.copy(osdOpacity = SettingOptions.osdOpacities.getOrElse(index) { 100 }),
            )

            StreamSettingAction.GAMEPAD_MODE -> {
                val mode = GamepadMode.entries.getOrNull(index) ?: GamepadMode.DIRECT
                onUpdateSettings(
                    settings.copy(
                        gamepadPassthrough = mode.passthrough,
                        gamepadEmulation = mode.emulation,
                    ),
                )
            }

            StreamSettingAction.GAMEPAD_STYLE -> onUpdateSettings(
                settings.copy(gamepadStyle = if (index == 0) GamepadStyle.XBOX else GamepadStyle.RETRO),
            )

            StreamSettingAction.DEADZONE -> onUpdateSettings(
                settings.copy(
                    gamepadDeadzone = SettingOptions.deadzones[
                        index.coerceIn(0, SettingOptions.deadzones.lastIndex)
                    ],
                ),
            )

            StreamSettingAction.SENSITIVITY -> onUpdateSettings(
                settings.copy(
                    touchpadSensitivity = SettingOptions.sensitivities[
                        index.coerceIn(0, SettingOptions.sensitivities.lastIndex)
                    ],
                ),
            )

            StreamSettingAction.PRIVACY -> {
                val mode = index + 1
                if (!session.setPrivacyMode(mode)) {
                    say(session.privacyNotice ?: "屏幕保护设置失败")
                    state.syncPrivacy(
                        session.privacyMode,
                        session.privacyKnown,
                        session.privacyPending,
                        session.privacyNotice,
                    )
                } else {
                    say("正在等待电脑确认屏幕保护模式…")
                }
            }

            StreamSettingAction.SHUTDOWN_TIMER -> {
                val minutes = listOf(0, 30, 60, 120)[index.coerceIn(0, 3)]
                if (session.scheduleShutdown(minutes)) {
                    state.syncShutdown(minutes)
                    say(if (minutes == 0) "已取消定时关机" else "已设置 ${row.options[index]} 后关机")
                } else {
                    say("会话未连接或仅观看模式下不可用")
                    state.syncShutdown(session.shutdownScheduledMinutes)
                }
            }

            else -> Unit
        }
        if (row.action != StreamSettingAction.PRIVACY && row.action != StreamSettingAction.SHUTDOWN_TIMER) {
            val suffix = if (row.tag == StreamSettingTag.RECONNECT) "（应用并重连后生效）" else ""
            say("${row.title}：${row.options.getOrNull(index) ?: ""}$suffix")
        }
    }

    fun toggleSwitch(cat: StreamSettingCategory, index: Int, row: StreamSettingRow) {
        val next = !row.on
        state.updateRow(cat.id, index) { it.copy(on = next) }
        when (row.action) {
            StreamSettingAction.TRUE_COLOR -> {
                if (!member.allowsTrueColor()) {
                    say("真彩 4:4:4 属于 VIP/SVIP 权益")
                    return
                }
                onUpdateSettings(settings.copy(trueColor = next))
            }

            StreamSettingAction.HDR -> {
                if (!member.allowsHdr()) {
                    say("HDR 属于 VIP/SVIP 权益")
                    return
                }
                onUpdateSettings(settings.copy(hdr = next))
            }
            StreamSettingAction.VIBRATION -> onUpdateSettings(settings.copy(vibration = next))
            StreamSettingAction.VIEW_ONLY -> onUpdateSettings(settings.copy(viewOnly = next))
            StreamSettingAction.CLIPBOARD -> onUpdateSettings(settings.copy(clipboardSync = next))
            StreamSettingAction.SOUND -> onUpdateSettings(settings.copy(soundFeedback = next))
            StreamSettingAction.KEEP_SCREEN_ON -> onUpdateSettings(settings.copy(keepScreenOn = next))
            StreamSettingAction.OSD_ENABLED -> onUpdateSettings(settings.copy(osdEnabled = next))
            StreamSettingAction.THREE_FINGER -> onUpdateSettings(settings.copy(threeFingerKeyboard = next))
            StreamSettingAction.AUTO_LOCK -> onUpdateSettings(settings.copy(lockOnDisconnect = next))
            StreamSettingAction.AUTO_RECONNECT -> onUpdateSettings(settings.copy(autoReconnect = next))
            StreamSettingAction.DIAGNOSTICS -> onUpdateSettings(settings.copy(diagnostics = next))
            StreamSettingAction.INVERT_LEFT_Y -> onUpdateSettings(settings.copy(invertLeftY = next))
            StreamSettingAction.INVERT_RIGHT_Y -> onUpdateSettings(settings.copy(invertRightY = next))
            StreamSettingAction.HAPTIC_FEEDBACK -> onUpdateSettings(settings.copy(hapticFeedback = next))
            StreamSettingAction.DRAG_LOCK -> {
                ui.dragLock = next
                session.mouseButton(1, next)
            }

            else -> Unit
        }
        val suffix = if (row.tag == StreamSettingTag.RECONNECT) "（应用并重连后生效）" else ""
        say("${row.title}：${if (next) "开启" else "关闭"}$suffix")
    }

    fun activateValue(catId: String, row: StreamSettingRow) {
        fun updateValue(value: String, desc: String) {
            val cat = state.categories.firstOrNull { it.id == catId } ?: return
            val rowIndex = cat.rows.indexOfFirst { it.title == row.title }
            if (rowIndex >= 0) {
                state.updateRow(catId, rowIndex) { it.copy(value = value, desc = desc) }
            }
        }
        when (row.action) {
            StreamSettingAction.RESOLUTION -> {
                val options = listOf("1920×1080", "1280×720")
                val values = listOf("1920x1080", "1280x720")
                val selected = values.indexOf(settings.resolution).coerceAtLeast(0)
                onShowPicker(
                    PickerRequest("分辨率", options, selected) { index ->
                        updateValue(options[index], "当前 ${options[index]} · 16:9")
                        onUpdateSettings(settings.copy(resolution = values[index]))
                        say("分辨率：${options[index]}")
                    },
                )
            }

            StreamSettingAction.BITRATE -> {
                val values = SettingOptions.bitrates
                val options = values.map { SettingOptions.bitrateLabel(it) }
                val selected = values.indexOf(settings.bitrateMbps).let { if (it < 0) 0 else it }
                onShowPicker(
                    PickerRequest("码率上限", options, selected) pick@{ index ->
                        if (member.known && !member.allowsBitrate(values[index])) {
                            say("当前会员档位不支持该码率")
                            return@pick
                        }
                        updateValue(options[index], "当前 ${options[index]}")
                        onUpdateSettings(settings.copy(bitrateMbps = values[index]))
                        say("码率：${options[index]}")
                    },
                )
            }

            StreamSettingAction.HELP -> onHelp()
            StreamSettingAction.HOST_ACTION -> {
                fun sendHostAction() {
                    val sent = session.sendSystemAction(row.arg, "settings")
                    say(
                        when {
                            !sent -> "发送失败：仅观看模式或控制通道未就绪"
                            row.arg == 9 -> "已发送重启请求（以电脑端结果为准）"
                            row.arg == 10 -> "已发送锁定请求"
                            row.arg == 12 -> "已发送关机请求（以电脑端结果为准）"
                            row.arg == 13 -> "已请求打开任务管理器"
                            row.arg == 2 -> "已请求显示桌面"
                            else -> "已发送 ${row.title}"
                        },
                    )
                }
                when (row.arg) {
                    9 -> onConfirm(
                        "重启电脑？",
                        "将向被控端发送重启请求，未保存的工作可能丢失。",
                        "重启",
                        true,
                    ) { sendHostAction() }

                    10 -> onConfirm(
                        "锁定电脑？",
                        "将立即锁定被控端桌面，需要密码才能解锁。",
                        "锁定",
                        true,
                    ) { sendHostAction() }

                    12 -> onConfirm(
                        "关闭电脑？",
                        "将关闭被控端电脑，未保存的工作可能丢失。",
                        "关机",
                        true,
                    ) { sendHostAction() }

                    else -> sendHostAction()
                }
            }
            StreamSettingAction.NONE -> Unit
            else -> Unit
        }
    }

    LaunchedEffect(
        session.privacyMode,
        session.privacyKnown,
        session.privacyPending,
        session.privacyNotice,
    ) {
        state.syncPrivacy(
            session.privacyMode,
            session.privacyKnown,
            session.privacyPending,
            session.privacyNotice,
        )
    }
    LaunchedEffect(session.shutdownScheduledMinutes) {
        state.syncShutdown(session.shutdownScheduledMinutes)
    }
    LaunchedEffect(session.hostGeneral) {
        state.syncHostInfo(session.hostGeneral)
    }

    Column(
        Modifier
            .widthIn(max = 240.dp)
            .fillMaxWidth()
                .fillMaxHeight()
                .shadow(18.dp, RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                .background(LumaColors.Surface1)
                .border(
                    1.dp,
                    LumaColors.Outline,
                    RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                )
                .clickable { }
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 1.dp, bottom = 3.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "串流设置",
                        style = LumaType.titleL.copy(fontSize = 21.sp, lineHeight = 25.sp),
                        color = LumaColors.Text,
                    )
                    Text(
                        "$deviceName · 已连接",
                        style = LumaType.micro.copy(fontSize = 10.sp, letterSpacing = 0.3.sp),
                        color = LumaColors.Tertiary,
                        modifier = Modifier.padding(top = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = feedbackAction(onClose)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "关闭",
                        tint = LumaColors.Secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f)) {
                AnimatedContent(
                    targetState = state.categoryId,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    transitionSpec = {
                        if (targetState != null) {
                            (
                                slideInHorizontally(tween(LumaMotion.LevelIn)) { it } +
                                    fadeIn(tween(LumaMotion.LevelIn))
                                ).togetherWith(
                                slideOutHorizontally(tween(LumaMotion.LevelOut)) { -it / 3 } +
                                    fadeOut(tween(LumaMotion.LevelOut)),
                            )
                        } else {
                            (
                                slideInHorizontally(tween(LumaMotion.LevelIn)) { -it / 3 } +
                                    fadeIn(tween(LumaMotion.LevelIn))
                                ).togetherWith(
                                slideOutHorizontally(tween(LumaMotion.LevelOut)) { it } +
                                    fadeOut(tween(LumaMotion.LevelOut)),
                            )
                        }.using(SizeTransform(clip = true))
                    },
                    contentAlignment = Alignment.TopStart,
                    label = "settings-level",
                ) { categoryId ->
                    val cat = state.categories.firstOrNull { it.id == categoryId }
                    if (cat == null) {
                        SettingsRoot(
                            state = state,
                            onBack = onBackToMenu,
                            onOpen = { state.categoryId = it.id },
                        )
                    } else {
                        SettingsDetail(
                            state = state,
                            cat = cat,
                            onBack = { state.categoryId = null },
                            onSeg = { index, row -> selectSeg(cat, index, row) },
                            onSwitch = { index, row -> toggleSwitch(cat, index, row) },
                            onValue = ::activateValue,
                            onRange = { index, row, value ->
                                state.updateRow(cat.id, index) { it.copy(range = value) }
                            },
                        )
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            outlineColor,
                            Offset(0f, 0f),
                            Offset(size.width, 0f),
                            1.dp.toPx(),
                        )
                    }
                    .padding(top = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DrawerButton(
                    label = "恢复默认",
                    modifier = Modifier.weight(1f),
                ) {
                    onConfirm(
                        "恢复默认设置？",
                        "所有串流设置将恢复默认值，未应用的修改会丢失。",
                        "恢复",
                        true,
                        onResetConfirmed,
                    )
                }
                DrawerButton(
                    label = "应用并重连",
                    accent = true,
                    modifier = Modifier.weight(1f),
                ) {
                    onConfirm(
                        "应用并重连？",
                        "应用后当前会话会断开并重新连接，可能出现短暂黑屏。",
                        "应用",
                        false,
                        onApplyConfirmed,
                    )
                }
            }
        }
}

@Composable
private fun SettingsRoot(
    state: StreamSettingsState,
    onBack: () -> Unit,
    onOpen: (StreamSettingCategory) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BackButton("← 返回上一级", onBack)
        Spacer(Modifier.height(2.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            state.categories.forEach { cat ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = feedbackAction { onOpen(cat) })
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(LumaColors.Surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(cat.icon, null, tint = LumaColors.Tertiary, modifier = Modifier.size(14.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            cat.title,
                            style = LumaType.bodyL.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
                            color = LumaColors.Text,
                            maxLines = 1,
                        )
                        Text(
                            cat.sub,
                            style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                            color = LumaColors.Tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("›", style = LumaType.bodyL.copy(fontSize = 15.sp), color = LumaColors.Tertiary)
                }
            }
        }
    }
}

@Composable
private fun SettingsDetail(
    state: StreamSettingsState,
    cat: StreamSettingCategory,
    onBack: () -> Unit,
    onSeg: (Int, StreamSettingRow) -> Unit,
    onSwitch: (Int, StreamSettingRow) -> Unit,
    onValue: (String, StreamSettingRow) -> Unit,
    onRange: (Int, StreamSettingRow, Int) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BackButton("← 返回分类", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Column(Modifier.padding(bottom = 2.dp)) {
                Text(
                    cat.title,
                    style = LumaType.titleM.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = LumaColors.Text,
                    maxLines = 1,
                )
                Text(
                    cat.desc,
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = LumaColors.Tertiary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            cat.rows.forEachIndexed { index, row ->
                SettingRow(
                    row = row,
                    onSeg = { onSeg(it, row) },
                    onSwitch = { onSwitch(index, row) },
                    onValue = { onValue(cat.id, row) },
                    onRange = { onRange(index, row, it) },
                )
            }
        }
    }
}

@Composable
private fun SettingRow(
    row: StreamSettingRow,
    onSeg: (Int) -> Unit,
    onSwitch: () -> Unit,
    onValue: () -> Unit,
    onRange: (Int) -> Unit,
) {
    if (row.type == StreamSettingType.SWITCH) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SettingTitle(row)
                Text(
                    row.desc,
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = LumaColors.Tertiary,
                )
            }
            DesignSwitch(row.on, onSwitch)
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        SettingTitle(row)
        Text(
            row.desc,
            style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = LumaColors.Tertiary,
        )
        when (row.type) {
            StreamSettingType.SEG -> SegControl(row.options, row.selected, onSeg)
            StreamSettingType.SWITCH -> Unit
            StreamSettingType.VALUE -> ValueControl(row.value, row.danger, onValue)
            StreamSettingType.FIXED -> FixedControl(row.value)
        }
    }
}

@Composable
private fun SettingTitle(row: StreamSettingRow) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            row.title,
            style = LumaType.bodyM.copy(fontSize = 15.sp, lineHeight = 19.sp),
            color = LumaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        row.tag?.let { SettingTag(it) }
        if (row.vip) SettingTag(StreamSettingTag.VIP)
    }
}

@Composable
private fun Modifier.drawBottomLine(outlineColor: Color): Modifier = this.then(
    Modifier.drawBehind {
        drawLine(
            outlineColor,
            Offset(0f, size.height),
            Offset(size.width, size.height),
            1.dp.toPx(),
        )
    },
)

@Composable
private fun BackButton(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
            .clickable(onClick = feedbackAction(onClick))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = LumaType.bodyM.copy(fontSize = 13.sp), color = LumaColors.Text)
    }
}

@Composable
private fun DrawerButton(
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (accent) LumaColors.Accent else LumaColors.Surface2)
            .border(
                1.dp,
                if (accent) LumaColors.Accent else LumaColors.Outline,
                RoundedCornerShape(7.dp),
            )
            .clickable(onClick = feedbackAction(onClick)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = LumaType.bodyM.copy(fontSize = 13.sp, fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal),
            color = if (accent) LumaColors.OnAccent else LumaColors.Secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingTag(tag: StreamSettingTag) {
    val (label, color) = when (tag) {
        StreamSettingTag.VIP -> "VIP" to LumaColors.Vip
        StreamSettingTag.RECONNECT -> "重连" to LumaColors.Accent
        StreamSettingTag.FIXED -> "固定" to LumaColors.Secondary
    }
    Text(
        label,
        style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 11.sp),
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = if (tag == StreamSettingTag.FIXED) 0f else 0.08f))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        maxLines = 1,
    )
}

@Composable
private fun SegControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            val active = index == selected
            val segBg by animateColorAsState(
                targetValue = if (active) LumaColors.AccentSoft else Color.Transparent,
                animationSpec = tween(LumaMotion.Select),
                label = "stream-seg-bg",
            )
            val segText by animateColorAsState(
                targetValue = if (active) LumaColors.Accent else LumaColors.Secondary,
                animationSpec = tween(LumaMotion.Select),
                label = "stream-seg-text",
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(segBg)
                    .clickable(onClick = feedbackAction { onSelect(index) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = LumaType.bodyM.copy(
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = segText,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DesignSwitch(on: Boolean, onToggle: () -> Unit) {
    val thumb by animateDpAsState(if (on) 20.dp else 4.dp, tween(150), label = "switch-thumb")
    val bg by animateColorAsState(
        if (on) LumaColors.Accent else LumaColors.Surface3,
        tween(150),
        label = "switch-bg",
    )
    val borderColor by animateColorAsState(
        if (on) LumaColors.Accent else LumaColors.OutlineStrong,
        tween(LumaMotion.Select),
        label = "switch-border",
    )
    val thumbColor by animateColorAsState(
        if (on) LumaColors.OnAccent else LumaColors.Secondary,
        tween(LumaMotion.Select),
        label = "switch-thumb-color",
    )
    Box(
        Modifier
            .width(42.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = feedbackAction(onToggle)),
    ) {
        Box(
            Modifier
                .offset(x = thumb, y = 4.dp)
                .size(18.dp)
                .background(thumbColor, CircleShape),
        )
    }
}

@Composable
private fun ValueControl(value: String, danger: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
            .clickable(onClick = feedbackAction(onClick))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            value,
            style = LumaType.bodyM.copy(fontSize = 13.sp),
            color = if (danger) LumaColors.Error else LumaColors.Text,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("›", style = LumaType.bodyL.copy(fontSize = 13.sp), color = LumaColors.Tertiary)
    }
}

@Composable
private fun FixedControl(value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            Icons.Outlined.Lock,
            contentDescription = null,
            tint = LumaColors.Tertiary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            value,
            style = LumaType.bodyM.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = LumaColors.Text,
            maxLines = 1,
        )
    }
}

@Composable
fun LeftDrawerPanel(
    visible: Boolean,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    BackHandler(enabled = visible, onBack = onBack)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally(
                animationSpec = tween(LumaMotion.DrawerIn, easing = FastOutSlowInEasing),
            ) { -it },
            exit = slideOutHorizontally(
                animationSpec = tween(LumaMotion.DrawerOut, easing = FastOutLinearInEasing),
            ) { -it },
        ) {
            content()
        }
    }
}

data class PickerRequest(
    val title: String,
    val options: List<String>,
    val selected: Int,
    val onSelect: (Int) -> Unit,
)

@Composable
private fun rememberDialogAppear(): Float {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(LumaMotion.OverlayIn),
        label = "dialog-appear",
    )
    return appear
}

@Composable
fun ValuePickerDialog(
    request: PickerRequest,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val appear = rememberDialogAppear()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f * appear))
            .clickable(onClick = feedbackAction(onDismiss)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth(0.88f)
                .graphicsLayer {
                    alpha = appear
                    scaleX = 0.97f + 0.03f * appear
                    scaleY = 0.97f + 0.03f * appear
                }
                .clip(RoundedCornerShape(10.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                .clickable { }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                request.title,
                style = LumaType.titleM.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
                color = LumaColors.Text,
            )
            Column(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                request.options.forEachIndexed { index, option ->
                    val selected = index == request.selected
                    val shape = RoundedCornerShape(7.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(shape)
                            .background(if (selected) LumaColors.AccentSoft else LumaColors.Surface2)
                            .border(
                                1.dp,
                                if (selected) LumaColors.Accent.copy(alpha = 0.55f) else LumaColors.Outline,
                                shape,
                            )
                            .clickable(
                                onClick = feedbackAction {
                                    request.onSelect(index)
                                    onDismiss()
                                },
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            option,
                            style = LumaType.bodyM.copy(
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (selected) LumaColors.Accent else LumaColors.Text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        if (selected) {
                            Text(
                                "✓",
                                style = LumaType.bodyM.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = LumaColors.Accent,
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
                    .clickable(onClick = feedbackAction(onDismiss)),
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", style = LumaType.bodyM.copy(fontSize = 13.sp), color = LumaColors.Secondary)
            }
        }
    }
}

data class ConfirmRequest(
    val title: String,
    val text: String,
    val okLabel: String,
    val danger: Boolean,
    val action: () -> Unit,
)

@Composable
fun ConfirmDialog(
    request: ConfirmRequest,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    BackHandler(onBack = onCancel)
    val appear = rememberDialogAppear()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f * appear))
            .clickable(onClick = feedbackAction(onCancel)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth(0.88f)
                .graphicsLayer {
                    alpha = appear
                    scaleX = 0.97f + 0.03f * appear
                    scaleY = 0.97f + 0.03f * appear
                }
                .clip(RoundedCornerShape(10.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                .clickable { }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                request.title,
                style = LumaType.titleM.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
                color = LumaColors.Text,
            )
            Text(
                request.text,
                style = LumaType.bodyM.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = LumaColors.Secondary,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(LumaColors.Surface2)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
                        .clickable(onClick = feedbackAction(onCancel)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = LumaType.bodyM.copy(fontSize = 13.sp),
                        color = LumaColors.Secondary,
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (request.danger) LumaColors.Error.copy(alpha = 0.08f) else LumaColors.Accent,
                        )
                        .border(
                            1.dp,
                            if (request.danger) LumaColors.Error.copy(alpha = 0.32f) else LumaColors.Accent,
                            RoundedCornerShape(7.dp),
                        )
                        .clickable(onClick = feedbackAction(onConfirm)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        request.okLabel,
                        style = LumaType.bodyM.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        color = if (request.danger) LumaColors.Error else LumaColors.OnAccent,
                    )
                }
            }
        }
    }
}

@Composable
fun HelpDialog(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val appear = rememberDialogAppear()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f * appear))
            .clickable(onClick = feedbackAction(onClose)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth(0.88f)
                .graphicsLayer {
                    alpha = appear
                    scaleX = 0.97f + 0.03f * appear
                    scaleY = 0.97f + 0.03f * appear
                }
                .clip(RoundedCornerShape(10.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                .clickable { }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                "手柄说明",
                style = LumaType.titleM.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
                color = LumaColors.Text,
            )
            Text(
                "手柄输入始终直连远端，避免与远程游戏的手柄冲突；下屏界面不接收手柄导航，请直接触摸操作。",
                style = LumaType.bodyM.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = LumaColors.Secondary,
            )
            Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                HelpRow("串流画面", "上屏只读")
                HelpRow("下屏操作", "触摸板 / 键盘")
                HelpRow("本地菜单", "点按下屏左上角 ☰")
                HelpRow("断开串流", "本地菜单 → 断开串流", last = true)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LumaColors.Accent)
                    .clickable(onClick = feedbackAction(onClose)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "知道了",
                    style = LumaType.bodyM.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = LumaColors.OnAccent,
                )
            }
        }
    }
}

@Composable
private fun HelpRow(label: String, value: String, last: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .then(if (last) Modifier else Modifier.drawBottomLine(LumaColors.Outline)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = LumaType.bodyM.copy(fontSize = 11.sp), color = LumaColors.Secondary)
        Spacer(Modifier.weight(1f))
        Text(value, style = LumaType.bodyM.copy(fontSize = 11.sp), color = LumaColors.Text)
    }
}

@Composable
fun ToastHost(text: String?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = text != null,
            enter = fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 2 },
        ) {
            Row(
                Modifier
                    .padding(bottom = 12.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LumaColors.Surface2.copy(alpha = 0.96f))
                    .border(1.dp, LumaColors.OutlineStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text ?: "",
                    style = LumaType.bodyM.copy(fontSize = 12.sp),
                    color = LumaColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
