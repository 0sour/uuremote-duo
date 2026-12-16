package com.sour.duoremote.ui.streaming

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.BuildConfig
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.session.StreamStats
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.theme.DuoMonoStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

private val TopBarHeight = 48.dp
private val TabBarHeight = 46.dp
private val MainPadding = 10.dp
private val PageGap = 7.dp

/** Full bottom-screen toolkit, matching 原型/串流页/串流页-v2.html at 1 HTML px = 0.5 dp. */
@Composable
fun StreamToolkit(
    title: String,
    status: String?,
    stats: StreamStats,
    ui: StreamingUiState,
    settings: DuoSettings,
    member: MemberState,
    session: SessionController,
    streamChip: String,
    showScreenInput: Boolean,
    onOpenFiles: () -> Unit,
    onUpdateSettings: (DuoSettings) -> Unit,
    onDisconnect: () -> Unit,
    onReconnect: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val settingsState = remember { StreamSettingsState(BuildConfig.VERSION_NAME) }
    var helpOpen by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<ConfirmRequest?>(null) }
    var picker by remember { mutableStateOf<PickerRequest?>(null) }
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastId by remember { mutableIntStateOf(0) }

    fun say(text: String) {
        toastText = text
        toastId += 1
        val id = toastId
        scope.launch {
            delay(1600)
            if (toastId == id) toastText = null
        }
    }

    LaunchedEffect(session.hostNotice?.id) {
        val notice = session.hostNotice ?: return@LaunchedEffect
        ui.logEvent(notice.text, ok = !notice.warning)
        if (notice.warning) say(notice.text)
    }

    fun askConfirm(
        titleText: String,
        text: String,
        okLabel: String,
        danger: Boolean,
        action: () -> Unit,
    ) {
        confirm = ConfirmRequest(titleText, text, okLabel, danger, action)
    }

    fun openSettings() {
        ui.localMenu = false
        ui.streamSettingsOpen = true
        ui.streamSettingsCategory = null
        settingsState.syncFrom(ui, settings, member)
    }

    fun requestDisconnect() {
        ui.localMenu = false
        ui.streamSettingsOpen = false
        askConfirm(
            "断开串流？",
            "当前会话将结束，输入会立即释放，回到设备页。",
            "断开",
            true,
            onDisconnect,
        )
    }

    fun applyAndReconnect() {
        ui.streamSettingsOpen = false
        say("已应用设置，正在重连…")
        onReconnect()
    }

    BackHandler {
        when {
            confirm != null -> confirm = null
            ui.streamSettingsOpen -> ui.streamSettingsOpen = false
            ui.superScreenOpen -> ui.superScreenOpen = false
            ui.screenPanelOpen -> ui.screenPanelOpen = false
            ui.localMenu -> ui.localMenu = false
            else -> ui.localMenu = true
        }
    }

    Box(modifier.fillMaxSize().background(LumaColors.Bg)) {
        Column(Modifier.fillMaxSize()) {
            ToolkitToolbar(
                title = title,
                status = status,
                stats = stats,
                streamChip = streamChip,
                onMenu = { ui.localMenu = true },
                onOpenDetails = {
                    ui.selectTab(ToolTab.DETAILS)
                    say("已打开串流详情")
                },
            )
            ToolkitTabs(
                tab = ui.tab,
                onTab = {
                    session.releaseAllKeys()
                    session.releaseAllMouseButtons()
                    ui.selectTab(it)
                    say("切换到 ${it.label}")
                },
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(MainPadding),
            ) {
                LumaTabTransition(
                    index = ui.tab.ordinal,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    when (ToolTab.entries[index.coerceIn(0, ToolTab.entries.lastIndex)]) {
                        ToolTab.TOUCHPAD -> TouchpadPanel(
                            ui = ui,
                            settings = settings,
                            session = session,
                            showScreenInput = showScreenInput,
                            onScreenInput = {
                                ui.selectScreenInput(it)
                                onUpdateSettings(settings.copy(screenInput = it.storage))
                                ui.logEvent("上屏输入：${it.label}")
                                say("上屏输入：${it.label}")
                            },
                            onOpenKeyboard = {
                                ui.selectTab(ToolTab.INPUT)
                                ui.kbMode = KbMode.CUSTOM
                                say("已打开自制键盘")
                            },
                        )

                        ToolTab.INPUT -> InputPanel(
                            ui = ui,
                            settings = settings,
                            session = session,
                            onModeChange = { mode ->
                                ui.selectKbMode(mode)
                                say(mode.label + if (mode == KbMode.CUSTOM) "：主方案" else "：备用")
                            },
                            say = ::say,
                        )

                        ToolTab.SHORTCUTS -> ShortcutsPage(
                            ui = ui,
                            session = session,
                            say = ::say,
                        )

                        ToolTab.DETAILS -> DetailsPanel(
                            ui = ui,
                            stats = stats,
                            deviceName = title,
                            streamChip = streamChip,
                            viewOnly = settings.viewOnly,
                            diagnostics = settings.diagnostics,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = ui.localMenu || ui.streamSettingsOpen || ui.superScreenOpen || ui.screenPanelOpen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        onClick = feedbackAction {
                            when {
                                ui.superScreenOpen -> ui.superScreenOpen = false
                                ui.screenPanelOpen -> ui.screenPanelOpen = false
                                ui.streamSettingsOpen -> ui.streamSettingsOpen = false
                                else -> ui.localMenu = false
                            }
                        },
                    ),
            )
        }

        LeftDrawerPanel(
            visible = ui.localMenu,
            onBack = { ui.localMenu = false },
        ) {
            LocalMenuDrawer(
                deviceName = title,
                connected = status != null,
                hostNotice = session.hostNotice?.text,
                onClose = { ui.localMenu = false },
                onSettings = ::openSettings,
                onFiles = {
                    if (settings.viewOnly) {
                        say("仅观看模式不能使用文件传输")
                    } else {
                        ui.localMenu = false
                        onOpenFiles()
                    }
                },
                onCopyDiagnostics = {
                    ui.localMenu = false
                    onCopyDiagnostics()
                },
                onDisconnect = ::requestDisconnect,
                superScreenActive = session.superScreenActive,
                superScreenPending = session.superScreenPending,
                onSuperScreen = {
                    ui.localMenu = false
                    ui.superScreenOpen = true
                },
                onScreens = {
                    ui.localMenu = false
                    ui.screenPanelOpen = true
                },
            )
        }

        LeftDrawerPanel(
            visible = ui.screenPanelOpen,
            onBack = { ui.screenPanelOpen = false },
        ) {
            ScreenPanel(
                settings = settings,
                member = member,
                session = session,
                onUpdateSettings = onUpdateSettings,
                onClose = { ui.screenPanelOpen = false },
                say = ::say,
            )
        }

        LeftDrawerPanel(
            visible = ui.superScreenOpen,
            onBack = { ui.superScreenOpen = false },
        ) {
            SuperScreenPanel(
                settings = settings,
                member = member,
                session = session,
                onUpdateSettings = onUpdateSettings,
                onClose = { ui.superScreenOpen = false },
                say = ::say,
            )
        }

        LeftDrawerPanel(
            visible = ui.streamSettingsOpen,
            onBack = {
                if (settingsState.categoryId != null) {
                    settingsState.categoryId = null
                } else {
                    ui.streamSettingsOpen = false
                }
            },
        ) {
            StreamSettingsDrawer(
                state = settingsState,
                ui = ui,
                settings = settings,
                member = member,
                session = session,
                deviceName = title,
                onClose = { ui.streamSettingsOpen = false },
                onBackToMenu = {
                    ui.streamSettingsOpen = false
                    ui.localMenu = true
                },
                onUpdateSettings = onUpdateSettings,
                onHelp = {
                    ui.streamSettingsOpen = false
                    helpOpen = true
                },
                onResetConfirmed = {
                    if (ui.dragLock) {
                        ui.dragLock = false
                        session.mouseButton(1, false)
                    }
                    val defaults = settings.copy(
                        resolution = "1920x1080",
                        fps = 60,
                        quality = "hd",
                        bitrateMbps = 0,
                        codec = "h264",
                        trueColor = false,
                        hdr = false,
                        videoScale = "fit",
                        audio = true,
                        vibration = true,
                        gamepadPassthrough = true,
                        gamepadEmulation = "off",
                        gamepadStyle = com.sour.duoremote.ui.input.GamepadStyle.XBOX,
                        gamepadDeadzone = 0.16f,
                        clipboardSync = false,
                        viewOnly = false,
                        lockOnDisconnect = false,
                        touchpadSensitivity = 1.0f,
                        soundFeedback = false,
                        keepScreenOn = true,
                        threeFingerKeyboard = true,
                        superScreenResolution = "follow",
                        superScreenScale = 100,
                        screenOrientation = "auto",
                        screenInput = "off",
                        osdEnabled = true,
                        osdPosition = "top_start",
                        osdOpacity = 100,
                        autoReconnect = true,
                        hapticFeedback = true,
                        diagnostics = true,
                        invertLeftY = false,
                        invertRightY = false,
                    )
                    settingsState.reset()
                    ui.muted = false
                    session.setAudioPlayout(defaults.audio)
                    ui.selectScreenInput(ScreenInputMode.OFF)
                    ui.selectKbMode(KbMode.CUSTOM)
                    settingsState.syncFrom(ui, defaults, member)
                    onUpdateSettings(defaults)
                    say("已恢复默认设置")
                },
                onApplyConfirmed = ::applyAndReconnect,
                onConfirm = ::askConfirm,
                onShowPicker = { picker = it },
                say = ::say,
            )
        }

        picker?.let { request ->
            ValuePickerDialog(
                request = request,
                onDismiss = { picker = null },
            )
        }

        confirm?.let { request ->
            ConfirmDialog(
                request = request,
                onCancel = { confirm = null },
                onConfirm = {
                    confirm = null
                    request.action()
                },
            )
        }

        if (helpOpen) {
            HelpDialog(onClose = { helpOpen = false })
        }

        ToastHost(text = toastText)
    }
}

@Composable
fun ToolkitToolbar(
    title: String,
    status: String?,
    stats: StreamStats,
    streamChip: String,
    onMenu: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val outlineColor = LumaColors.Outline
    Row(
        Modifier
            .fillMaxWidth()
            .height(TopBarHeight)
            .background(LumaColors.Surface1)
            .drawBehind {
                drawLine(
                    outlineColor,
                    Offset(0f, size.height - 1f),
                    Offset(size.width, size.height - 1f),
                    1.dp.toPx(),
                )
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = feedbackAction(onMenu)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Menu,
                contentDescription = "本地菜单",
                tint = LumaColors.Secondary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                "串流",
                style = LumaType.titleL.copy(fontSize = 20.sp, lineHeight = 24.sp),
                color = LumaColors.Text,
                maxLines = 1,
            )
            Text(
                title,
                style = LumaType.micro.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, lineHeight = 13.sp),
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val resolution = if (stats.width > 0 && stats.height > 0) {
            "${stats.width}×${stats.height}"
        } else {
            streamChip.substringBefore(" · ")
        }
        val fpsText = if (stats.width > 0) {
            String.format(Locale.US, "%.0f FPS", stats.fps)
        } else {
            val configured = streamChip.substringAfter(" · ", "60")
            if (configured.endsWith("FPS")) configured else "$configured FPS"
        }
        val chipText = buildAnnotatedString {
            append(resolution)
            addStyle(
                SpanStyle(color = LumaColors.Text, fontWeight = FontWeight.SemiBold),
                0,
                resolution.length,
            )
            append(" · ")
            append(fpsText)
            append(" · ")
            append(latencyChip(stats))
        }
        val statusDot by animateColorAsState(
            targetValue = if (status != null) LumaColors.Success else LumaColors.Warning,
            animationSpec = tween(LumaMotion.Select),
            label = "toolbar-status-dot",
        )
        Row(
            Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(50))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(50))
                .clickable(onClick = feedbackAction(onOpenDetails))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier
                    .size(5.dp)
                    .background(statusDot, CircleShape),
            )
            Text(
                chipText,
                style = DuoMonoStyle.copy(fontSize = 11.sp, lineHeight = 14.sp),
                color = LumaColors.Secondary,
                maxLines = 1,
            )
        }
        val battery = rememberLocalBatteryInfo()
        val batteryTint by animateColorAsState(
            targetValue = when {
                battery.charging -> LumaColors.Accent
                battery.percent <= 15 -> LumaColors.Error
                battery.percent <= 30 -> LumaColors.Warning
                else -> LumaColors.Success
            },
            animationSpec = tween(LumaMotion.Select),
            label = "battery-tint",
        )
        Row(
            Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(50))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(50))
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BatteryGlyph(
                percent = battery.percent,
                charging = battery.charging,
                tint = batteryTint,
                modifier = Modifier.size(width = 20.dp, height = 11.dp),
            )
            Text(
                if (battery.charging) "充电 ${battery.percent}%" else "${battery.percent}%",
                style = DuoMonoStyle.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = LumaColors.Secondary,
                maxLines = 1,
            )
        }
    }
}

private data class LocalBatteryInfo(
    val percent: Int = 0,
    val charging: Boolean = false,
)

@Composable
private fun rememberLocalBatteryInfo(): LocalBatteryInfo {
    val context = LocalContext.current
    fun parse(intent: Intent?): LocalBatteryInfo {
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) {
            (level * 100 / scale).coerceIn(0, 100)
        } else {
            0
        }
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return LocalBatteryInfo(percent = percent, charging = charging)
    }
    var battery by remember { mutableStateOf(LocalBatteryInfo()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                battery = parse(intent)
            }
        }
        val sticky = runCatching {
            context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        if (sticky != null) battery = parse(sticky)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return battery
}

@Composable
private fun BatteryGlyph(
    percent: Int,
    charging: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val stroke = 1.3.dp.toPx()
        val capW = 2.dp.toPx()
        val bodyW = (size.width - capW).coerceAtLeast(0f)
        val bodyH = size.height
        val radius = CornerRadius(2.6.dp.toPx())
        drawRoundRect(
            color = tint.copy(alpha = if (charging) 0.95f else 0.62f),
            topLeft = Offset.Zero,
            size = Size(bodyW, bodyH),
            cornerRadius = radius,
            style = Stroke(stroke),
        )
        val capH = bodyH * 0.42f
        drawRoundRect(
            color = tint.copy(alpha = if (charging) 0.95f else 0.62f),
            topLeft = Offset(bodyW + 0.4.dp.toPx(), (bodyH - capH) / 2f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
        val pad = stroke + 1.1.dp.toPx()
        val fillWidth = (bodyW - pad * 2).coerceAtLeast(0f) *
            (percent.coerceIn(0, 100) / 100f)
        if (fillWidth > 0.1f) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(pad, pad),
                size = Size(fillWidth, (bodyH - pad * 2).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(1.4.dp.toPx()),
            )
        }
    }
}

@Composable
fun ToolkitTabs(
    tab: ToolTab,
    onTab: (ToolTab) -> Unit,
) {
    val outlineColor = LumaColors.Outline
    Row(
        Modifier
            .fillMaxWidth()
            .height(TabBarHeight)
            .background(LumaColors.Surface1)
            .drawBehind {
                drawLine(
                    outlineColor,
                    Offset(0f, size.height - 1f),
                    Offset(size.width, size.height - 1f),
                    1.dp.toPx(),
                )
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ToolTab.entries.forEach { item ->
            val selected = item == tab
            val tabBg by animateColorAsState(
                targetValue = if (selected) LumaColors.Surface2 else Color.Transparent,
                animationSpec = tween(LumaMotion.Select),
                label = "tab-bg",
            )
            val tabBorder by animateColorAsState(
                targetValue = if (selected) LumaColors.Outline else Color.Transparent,
                animationSpec = tween(LumaMotion.Select),
                label = "tab-border",
            )
            val tabIconTint by animateColorAsState(
                targetValue = if (selected) LumaColors.Text else LumaColors.Tertiary,
                animationSpec = tween(LumaMotion.Select),
                label = "tab-icon",
            )
            val tabText by animateColorAsState(
                targetValue = if (selected) LumaColors.Text else LumaColors.Secondary,
                animationSpec = tween(LumaMotion.Select),
                label = "tab-text",
            )
            Row(
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(tabBg)
                    .border(1.dp, tabBorder, RoundedCornerShape(7.dp))
                    .clickable(onClick = feedbackAction { onTab(item) })
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    tabIcon(item),
                    contentDescription = null,
                    tint = tabIconTint,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    item.label,
                    style = LumaType.bodyM.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = tabText,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "点按切换",
            style = LumaType.micro.copy(fontSize = 10.sp),
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
    }
}

private fun tabIcon(tab: ToolTab): ImageVector = when (tab) {
    ToolTab.TOUCHPAD -> Icons.Outlined.Mouse
    ToolTab.INPUT -> Icons.Outlined.Keyboard
    ToolTab.SHORTCUTS -> Icons.Outlined.Bolt
    ToolTab.DETAILS -> Icons.Outlined.BarChart
}

@Composable
private fun TouchpadPanel(
    ui: StreamingUiState,
    settings: DuoSettings,
    session: SessionController,
    showScreenInput: Boolean,
    onScreenInput: (ScreenInputMode) -> Unit,
    onOpenKeyboard: () -> Unit,
) {
    val dotColor = LumaColors.Secondary.copy(alpha = 0.14f)
    val accentColor = LumaColors.Accent
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PageGap)) {
        if (showScreenInput) {
            ScreenModeBar(ui.screenInput, onScreenInput)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(LumaColors.Surface1)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                .padding(horizontal = 9.dp, vertical = 7.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when (ui.screenInput) {
                        ScreenInputMode.TOUCH -> "触屏 · 绝对定位"
                        ScreenInputMode.OFF -> "触摸板 · 本机"
                        ScreenInputMode.TOUCHPAD -> "触摸板 · 相对光标"
                    },
                    style = LumaType.micro.copy(fontSize = 10.sp),
                    color = LumaColors.Tertiary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${String.format(Locale.US, "%.1f", settings.touchpadSensitivity)}×",
                    style = DuoMonoStyle.copy(fontSize = 10.sp),
                    color = LumaColors.Tertiary,
                )
            }
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 5.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LumaColors.Surface2)
                    .drawBehind {
                        val step = 16.dp.toPx()
                        val radius = 1.dp.toPx()
                        val dot = dotColor
                        var y = 8.dp.toPx()
                        while (y < size.height) {
                            var x = 8.dp.toPx()
                            while (x < size.width) {
                                drawCircle(dot, radius, Offset(x, y))
                                x += step
                            }
                            y += step
                        }
                    }
                    .pointerInput(settings.touchpadSensitivity, settings.threeFingerKeyboard) {
                        val touchSlop = viewConfiguration.touchSlop
                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                        fun moveCursor(delta: Offset) {
                            val sensitivity = settings.touchpadSensitivity
                            val rotation = com.sour.duoremote.data.localVideoRotation(settings.screenOrientation)
                            val (dx, dy) = when (rotation) {
                                90 -> delta.y to -delta.x
                                180 -> -delta.x to -delta.y
                                270 -> -delta.y to delta.x
                                else -> delta.x to delta.y
                            }
                            ui.cursorX = (ui.cursorX + dx / size.width * sensitivity).coerceIn(0f, 1f)
                            ui.cursorY = (ui.cursorY + dy / size.height * sensitivity).coerceIn(0f, 1f)
                            session.mouseAbsolute(ui.cursorX, ui.cursorY)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val startAt = down.uptimeMillis
                            var last = down.position
                            var travel = 0f
                            var twoFinger = false
                            var threeFinger = false
                            var scrollTravel = 0f
                            var longDragging = false
                            while (true) {
                                val event = if (!twoFinger && !threeFinger && travel <= touchSlop && !longDragging) {
                                    val remaining = startAt + longPressTimeout - SystemClock.uptimeMillis()
                                    withTimeoutOrNull(remaining.coerceAtLeast(1L)) { awaitPointerEvent() }
                                } else {
                                    awaitPointerEvent()
                                }
                                if (event == null) {
                                    if (!ui.dragLock && !threeFinger) {
                                        session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
                                        session.mouseButton(1, true)
                                        longDragging = true
                                    }
                                    continue
                                }
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 3) {
                                    threeFinger = true
                                    event.changes.forEach { it.consume() }
                                } else if (pressed.size == 2) {
                                    twoFinger = true
                                    val delta = pressed
                                        .map { it.positionChange() }
                                        .reduce { a, b -> a + b } / pressed.size.toFloat()
                                    scrollTravel += delta.getDistance()
                                    if (delta.y != 0f) {
                                        session.scroll(0, (delta.y * 2f).roundToInt())
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull { it.pressed }
                                        ?: break
                                    val delta = change.position - last
                                    last = change.position
                                    travel += delta.getDistance()
                                    when {
                                        longDragging -> {
                                            moveCursor(delta)
                                            change.consume()
                                        }

                                        !twoFinger && travel > touchSlop -> {
                                            moveCursor(delta)
                                            change.consume()
                                        }

                                        else -> Unit
                                    }
                                }
                            }
                            when {
                                threeFinger && travel <= touchSlop && settings.threeFingerKeyboard ->
                                    onOpenKeyboard()
                                longDragging -> session.mouseButton(1, false)
                                twoFinger && scrollTravel <= touchSlop &&
                                    SystemClock.uptimeMillis() - startAt < 320L -> {
                                    session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
                                    session.mouseClick(2)
                                }

                                !twoFinger && travel <= touchSlop -> {
                                    session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
                                    session.mouseClick(1)
                                }
                            }
                        }
                    },
            ) {
                val padWidth = constraints.maxWidth.toFloat()
                val padHeight = constraints.maxHeight.toFloat()
                if (padWidth > 0f && padHeight > 0f) {
                    val cursorSize = 18.dp
                    val radiusPx = with(LocalDensity.current) { cursorSize.toPx() / 2f }
                    Box(
                        Modifier
                            .offset {
                                IntOffset(
                                    (ui.cursorX * padWidth - radiusPx).roundToInt(),
                                    (ui.cursorY * padHeight - radiusPx).roundToInt(),
                                )
                            }
                            .size(cursorSize),
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val c = center
                            drawCircle(accentColor.copy(alpha = 0.08f), 13.dp.toPx(), c)
                            drawCircle(
                                accentColor,
                                8.dp.toPx(),
                                c,
                                style = Stroke(1.5.dp.toPx()),
                            )
                            drawCircle(accentColor, 3.dp.toPx(), c)
                        }
                    }
                }
                Text(
                    when (ui.screenInput) {
                        ScreenInputMode.TOUCH -> "点哪点哪 · 拖动 = 按住拖 · 双指缩放暂未映射"
                        ScreenInputMode.OFF -> "上屏输入已关闭，防误触；本机触摸板仍可使用"
                        ScreenInputMode.TOUCHPAD -> "单指移动 · 点击左键 · 双指滚动 · 双指点击右键 · 长按拖拽"
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.92f)
                        .padding(bottom = 7.dp),
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = LumaColors.Tertiary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PadButton("左键", Modifier.weight(1f)) { touchpadClick(ui, session, 1) }
            PadButton("中键", Modifier.weight(1f)) { touchpadClick(ui, session, 16) }
            PadButton("右键", Modifier.weight(1f)) { touchpadClick(ui, session, 2) }
            PadButton(
                if (ui.dragLock) "拖拽锁 开" else "拖拽锁",
                Modifier.weight(1f),
                active = ui.dragLock,
            ) { toggleDragLock(ui, session) }
            PadButton(
                label = "键盘",
                modifier = Modifier.weight(1f),
                accent = true,
                trailing = "输入",
                onClick = onOpenKeyboard,
            )
        }
    }
}

@Composable
private fun ScreenModeBar(
    mode: ScreenInputMode,
    onSelect: (ScreenInputMode) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("上屏输入", style = LumaType.label.copy(fontSize = 13.sp), color = LumaColors.Secondary)
        Row(
            Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ScreenInputMode.entries.forEach { item ->
                val selected = item == mode
                Box(
                    Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) LumaColors.AccentSoft else Color.Transparent)
                        .clickable { onSelect(item) }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        item.label,
                        style = LumaType.bodyM.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (selected) LumaColors.Accent else LumaColors.Secondary,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            when (mode) {
                ScreenInputMode.TOUCH -> "全屏触屏 · 上屏 832×468 可触摸"
                ScreenInputMode.OFF -> "双屏默认关闭，防误触 · 上屏 832×468 可触摸"
                ScreenInputMode.TOUCHPAD -> "上屏作为触摸板 · 相对光标"
            },
            style = LumaType.micro.copy(fontSize = 10.sp),
            color = LumaColors.Tertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PadButton(
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    active: Boolean = false,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier
            .height(34.dp)
            .clip(shape)
            .background(
                when {
                    pressed -> LumaColors.Surface3
                    accent -> LumaColors.AccentSoft
                    else -> LumaColors.Surface2
                },
            )
            .border(
                1.dp,
                when {
                    active -> LumaColors.Accent.copy(alpha = 0.4f)
                    accent -> LumaColors.Accent.copy(alpha = 0.38f)
                    else -> LumaColors.Outline
                },
                shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = feedbackAction(onClick),
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            style = LumaType.bodyM.copy(fontSize = 13.sp),
            color = when {
                pressed -> LumaColors.Text
                accent || active -> LumaColors.Accent
                else -> LumaColors.Secondary
            },
            maxLines = 1,
        )
        if (trailing != null) {
            Text(
                trailing,
                style = LumaType.micro.copy(fontSize = 9.sp),
                color = LumaColors.Tertiary,
                modifier = Modifier.padding(start = 4.dp),
                maxLines = 1,
            )
        }
    }
}

private data class ShortcutTile(
    val name: String,
    val desc: String,
    val keysLabel: List<String>,
    val keys: List<Int>,
    val icon: ImageVector,
)

private val ShortcutTiles = listOf(
    ShortcutTile(
        "复制",
        "复制选中内容",
        listOf("Ctrl", "C"),
        listOf(17, 67),
        Icons.Outlined.ContentCopy,
    ),
    ShortcutTile(
        "粘贴",
        "粘贴到远端",
        listOf("Ctrl", "V"),
        listOf(17, 86),
        Icons.Outlined.ContentPaste,
    ),
    ShortcutTile(
        "撤销",
        "撤回上一步",
        listOf("Ctrl", "Z"),
        listOf(17, 90),
        Icons.Outlined.Undo,
    ),
    ShortcutTile(
        "切换窗口",
        "在窗口间切换",
        listOf("Alt", "Tab"),
        listOf(18, 9),
        Icons.Outlined.PictureInPictureAlt,
    ),
    ShortcutTile(
        "显示桌面",
        "最小化全部窗口",
        listOf("Win", "D"),
        listOf(91, 68),
        Icons.Outlined.DesktopWindows,
    ),
    ShortcutTile(
        "任务管理器",
        "打开任务管理器",
        listOf("Ctrl", "Shift", "Esc"),
        listOf(17, 16, 27),
        Icons.Outlined.FormatListBulleted,
    ),
)

@Composable
private fun ShortcutsPage(
    ui: StreamingUiState,
    session: SessionController,
    say: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PageGap)) {
        Row(
            Modifier.fillMaxWidth().height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "快捷键",
                style = LumaType.titleL.copy(fontSize = 19.sp, lineHeight = 24.sp),
                color = LumaColors.Text,
            )
            Row(
                Modifier
                    .height(17.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LumaColors.Success.copy(alpha = 0.10f))
                    .border(1.dp, LumaColors.Success.copy(alpha = 0.24f), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "点按发送",
                    style = LumaType.micro.copy(fontSize = 10.sp),
                    color = LumaColors.Success,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "常用组合 · 发送到远端",
                style = LumaType.micro.copy(fontSize = 10.sp),
                color = LumaColors.Tertiary,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ShortcutTiles.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { tile ->
                        ShortcutCard(tile, Modifier.weight(1f)) {
                            releaseKeyboardModifiers(ui, session)
                            session.shortcut(tile.keys)
                            ui.logEvent("快捷键 ${tile.keysLabel.joinToString("+")}")
                            say("已发送 ${tile.keysLabel.joinToString("+")}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    tile: ShortcutTile,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, shape)
            .clickable(onClick = feedbackAction(onClick))
            .padding(13.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                tile.icon,
                contentDescription = null,
                tint = LumaColors.Accent,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            tile.name,
            style = LumaType.titleL.copy(fontSize = 16.sp, lineHeight = 20.sp),
            color = LumaColors.Text,
            modifier = Modifier.padding(top = 9.dp),
            maxLines = 1,
        )
        Text(
            tile.desc,
            style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = LumaColors.Tertiary,
            modifier = Modifier.padding(top = 1.dp),
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tile.keysLabel.forEach { key ->
                Text(
                    key,
                    style = DuoMonoStyle.copy(fontSize = 10.sp, lineHeight = 12.sp),
                    color = LumaColors.Secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(LumaColors.Surface2)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun latencyChip(stats: StreamStats): String =
    if (stats.decodeMs > 0.0) {
        String.format(Locale.US, "%.0fms+%.0fms", stats.rttMs, stats.decodeMs)
    } else {
        String.format(Locale.US, "%.0f ms", stats.rttMs)
    }

data class ToolkitShortcut(val label: String, val keys: List<Int>)

val ToolkitShortcuts: List<ToolkitShortcut> = listOf(
    ToolkitShortcut("Ctrl + C", listOf(17, 67)),
    ToolkitShortcut("Ctrl + V", listOf(17, 86)),
    ToolkitShortcut("Ctrl + Z", listOf(17, 90)),
    ToolkitShortcut("Alt + Tab", listOf(18, 9)),
    ToolkitShortcut("Win + D", listOf(91, 68)),
    ToolkitShortcut("Ctrl + Shift + Esc", listOf(17, 16, 27)),
)

internal fun touchpadClick(ui: StreamingUiState, session: SessionController, button: Int) {
    session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
    session.mouseClick(button)
}

internal fun toggleDragLock(ui: StreamingUiState, session: SessionController) {
    ui.dragLock = !ui.dragLock
    session.mouseButton(1, ui.dragLock)
}

internal fun openCustomKeyboard(ui: StreamingUiState, session: SessionController) {
    session.releaseAllKeys()
    session.releaseAllMouseButtons()
    ui.tab = ToolTab.INPUT
    ui.kbMode = KbMode.CUSTOM
}
