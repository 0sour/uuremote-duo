package com.sour.duoremote.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.BuildConfig
import com.sour.duoremote.R
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.ui.components.DuoActionButton
import com.sour.duoremote.ui.components.DuoAction
import com.sour.duoremote.ui.components.DuoPageHeader
import com.sour.duoremote.ui.components.DuoSettingRow
import com.sour.duoremote.ui.components.DuoTabBar
import com.sour.duoremote.ui.home.DuoBrandMark
import com.sour.duoremote.ui.host.ScreenMode
import com.sour.duoremote.ui.host.SingleHost
import com.sour.duoremote.ui.home.DeviceSort
import com.sour.duoremote.ui.input.GamepadEmulationMode
import com.sour.duoremote.ui.input.GamepadStyle
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import java.util.Locale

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

private fun categoryIcon(category: SettingsCategory): ImageVector = when (category) {
    SettingsCategory.PICTURE -> Icons.Outlined.PlayArrow
    SettingsCategory.SCREEN -> Icons.Outlined.Monitor
    SettingsCategory.SUPER -> Icons.Outlined.DesktopWindows
    SettingsCategory.PERIPHERAL -> Icons.Outlined.SportsEsports
    SettingsCategory.SECURITY -> Icons.Outlined.Lock
    SettingsCategory.NETWORK -> Icons.Outlined.Wifi
    SettingsCategory.APPEARANCE -> Icons.Outlined.Palette
    SettingsCategory.ABOUT -> Icons.Outlined.Info
}

@Composable
fun SettingsTopPreview(
    settings: DuoSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    BackHandler(onBack = onBack)
    Column(modifier.fillMaxSize().background(colors.bg)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuoBrandMark(22.dp)
            Spacer(Modifier.width(9.dp))
            Text(
                "DuoRemote",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                color = colors.textPrimary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "设置",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.pill))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.Settings, null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("改动会立即保存", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textTertiary)
        }

        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1.1f)) {
                Text(
                    "当前配置",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textTertiary,
                )
                Text(
                    "${resolutionLabel(settings.resolution)} · ${settings.fps} FPS · ${qualityLabel(settings.quality)} · ${if (settings.codec == "h265") "H.265" else "H.264"}",
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f)) {
                        PreviewValue("画面缩放", scaleLabel(settings.videoScale))
                        Spacer(Modifier.height(10.dp))
                        val emulation = GamepadEmulationMode.fromStorage(settings.gamepadEmulation)
                        PreviewValue(
                            "手柄",
                            gamepadStyleLabel(settings.gamepadStyle) + " · " + when {
                                emulation != GamepadEmulationMode.OFF -> "映射 · ${emulation.label}"
                                settings.gamepadPassthrough -> "直通电脑"
                                else -> "本地操作"
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                        PreviewValue("触摸板", String.format(Locale.US, "%.1f× 灵敏度", settings.touchpadSensitivity))
                    }
                    Column(Modifier.weight(1f)) {
                        PreviewValue("码率", if (settings.bitrateMbps <= 0) "自动 / 上限 100 Mbps" else "${settings.bitrateMbps} Mbps")
                        Spacer(Modifier.height(10.dp))
                        PreviewValue("观看", if (settings.viewOnly) "仅观看 · 不发送输入" else "可正常操作")
                        Spacer(Modifier.height(10.dp))
                        PreviewValue("屏幕", screenModeLabel(settings.screenMode) + " · " + singleHostLabel(settings.singleHost))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("${SettingsCategory.entries.size} 类设置", colors.accent, colors.accentSoft)
                    StatusPill("设置只保存在本机", colors.textTertiary, Color.Transparent)
                }
            }

            Column(
                Modifier
                    .weight(0.9f)
                    .fillMaxHeight(0.82f)
                    .clip(RoundedCornerShape(DuoRadius.xl))
                    .background(colors.surface1)
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.xl))
                    .padding(16.dp),
            ) {
                Text("设置分类", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textTertiary)
                Spacer(Modifier.height(8.dp))
                SettingsCategory.entries.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        row.forEach { category ->
                            Text(
                                category.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DuoRadius.pill))
                                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.pill))
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "下屏管理分类、选项和确认层；上屏只显示摘要，不参与手柄焦点。",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = colors.textTertiary,
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("上屏只读 · 不参与手柄焦点", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textTertiary)
            Spacer(Modifier.weight(1f))
            Text("下屏：B 选择 · A 返回 · L1/R1 切分类", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textTertiary)
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color, background: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(DuoRadius.pill))
            .background(background)
            .border(
                1.dp,
                if (background == Color.Transparent) LocalDuoColors.current.outline else Color.Transparent,
                RoundedCornerShape(DuoRadius.pill),
            )
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun PreviewValue(key: String, value: String) {
    val colors = LocalDuoColors.current
    Column {
        Text(key, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textTertiary)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun SettingsBottomScreen(
    settings: DuoSettings,
    uiState: SettingsUiState,
    onChange: (DuoSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPane(settings, uiState, onChange, onBack, modifier)
}

@Composable
fun SettingsSingleScreen(
    settings: DuoSettings,
    uiState: SettingsUiState,
    onChange: (DuoSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPane(settings, uiState, onChange, onBack, modifier)
}

@Composable
private fun SettingsPane(
    settings: DuoSettings,
    uiState: SettingsUiState,
    onChange: (DuoSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    val colors = LocalDuoColors.current
    val rows = settingsRows(
        uiState.category,
        settings,
        onChange,
        onRestoreDefaults = {
            uiState.confirmReset = true
            uiState.confirmSelection = 0
        },
    )
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    BackHandler {
        if (uiState.confirmReset) uiState.confirmReset = false else onBack()
    }
    LaunchedEffect(uiState.category) {
        runCatching { listState.scrollToItem(0) }
        repeat(2) {
            runCatching { focus.requestFocus() }
            kotlinx.coroutines.delay(60)
        }
    }
    LaunchedEffect(uiState.rowIndex) {
        runCatching { listState.animateScrollToItem(uiState.rowIndex.coerceAtLeast(0)) }
    }
    LaunchedEffect(Unit) {
        repeat(3) {
            runCatching { focus.requestFocus() }
            kotlinx.coroutines.delay(100)
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(colors.bg)) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            DuoPageHeader(
                title = "设置",
                subtitle = "画面 · 屏幕 · 超级屏 · 外设 · 安全 · 网络 · 外观 · 关于",
                onBack = onBack,
                trailing = if (wide) "改动即时保存" else null,
                compact = !wide,
            )
            if (!wide) {
                DuoTabBar(
                    items = SettingsCategory.entries.map { it.label },
                    selectedIndex = uiState.category.ordinal,
                    onSelect = uiState::selectCategory,
                    compact = true,
                )
            }
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = if (wide) 14.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (wide) {
                    CategoryRail(uiState)
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (uiState.category == SettingsCategory.ABOUT) {
                        AboutBrandHeader()
                    }
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(rows) { index, row ->
                            DuoSettingRow(
                                title = row.title,
                                description = row.description,
                                value = row.value,
                                selected = index == uiState.rowIndex,
                                enabled = row.enabled,
                                danger = row.danger,
                                tag = row.tag,
                                height = 52,
                                onClick = {
                                    uiState.rowIndex = index
                                    row.action()
                                },
                            )
                        }
                    }
                }
            }
            SettingsFooter()
        }
        if (uiState.confirmReset) {
            SettingsConfirm(uiState = uiState, onCancel = { uiState.confirmReset = false }, onConfirm = {
                uiState.confirmReset = false
                onChange(DuoSettings())
            })
        }
        Box(
            Modifier
                .matchParentSize()
                .focusRequester(focus)
                .focusable(),
        )
    }
}

@Composable
private fun CategoryRail(uiState: SettingsUiState) {
    val colors = LocalDuoColors.current
    Column(
        Modifier
            .width(150.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(DuoRadius.lg))
            .background(colors.surface1)
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SettingsCategory.entries.forEach { item ->
            val selected = item == uiState.category
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(DuoRadius.sm))
                    .background(if (selected) colors.accentSoft else Color.Transparent)
                    .clickable { uiState.selectCategory(item.ordinal) }
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    categoryIcon(item),
                    contentDescription = null,
                    tint = if (selected) colors.accent else colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    item.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (selected) colors.accent else colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "L1 / R1 切分类",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun AboutBrandHeader() {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(DuoRadius.lg))
            .background(colors.surface1)
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.lg))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.surfaceInset)
                .border(1.dp, colors.outline, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_brand_mark),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                "DuoRemote",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                ),
                color = colors.textPrimary,
            )
            Text(
                "非官方 UU 远程客户端 · v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun SettingsFooter() {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text("L1/R1 分类", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Text("←→ 调整", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Text("B 选择", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
        Spacer(Modifier.weight(1f))
        Text("A 返回", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.textTertiary)
    }
}

@Composable
private fun SettingsConfirm(
    uiState: SettingsUiState,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalDuoColors.current
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.scrim)
            .clickable(onClick = onCancel),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(0.84f)
                .clip(RoundedCornerShape(DuoRadius.xl))
                .background(colors.surface1)
                .border(1.dp, colors.outlineStrong, RoundedCornerShape(DuoRadius.xl))
                .clickable { }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("确认", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(
                "恢复默认设置？不会清除登录态和签名材料。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DuoActionButton(
                    DuoAction("取消"),
                    selected = uiState.confirmSelection == 0,
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    height = 38,
                )
                DuoActionButton(
                    DuoAction("恢复默认", primary = true),
                    selected = uiState.confirmSelection == 1,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    height = 38,
                )
            }
        }
    }
}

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
        apply: (Boolean) -> Unit,
    ): SettingRow = choiceRow(
        title = title,
        description = description,
        value = if (current) "开" else "关",
        values = listOf(true, false),
        current = current,
        label = { if (it) "开" else "关" },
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
                resolutionLabel(settings.resolution),
                listOf("1920x1080", "1280x720"),
                settings.resolution,
                ::resolutionLabel,
            ) { onChange(settings.copy(resolution = it)) },
            choiceRow(
                "帧率",
                "30 / 60 / 90 / 144 FPS；高帧率需主机支持",
                "${settings.fps} FPS",
                listOf(30, 60, 90, 144),
                settings.fps,
                { "$it FPS" },
                vip = { it > 30 },
            ) { onChange(settings.copy(fps = it)) },
            choiceRow(
                "画质",
                "流畅 / 清晰 / 高清 / 原画",
                qualityLabel(settings.quality),
                listOf("smooth", "standard", "hd", "bluray"),
                settings.quality,
                ::qualityLabel,
                vip = { it == "bluray" },
            ) { onChange(settings.copy(quality = it)) },
            choiceRow(
                "码率上限",
                "自动或 20–500 Mbps；高码率需网络支持",
                if (settings.bitrateMbps == 0) "自动" else "${settings.bitrateMbps} Mbps",
                listOf(0, 20, 50, 100, 200, 500),
                settings.bitrateMbps,
                { if (it == 0) "自动" else "$it Mbps" },
                vip = { it > 0 },
            ) { onChange(settings.copy(bitrateMbps = it)) },
            choiceRow(
                "视频编码",
                "H.265 更省带宽；需电脑与设备硬解支持，重连后生效",
                if (settings.codec == "h265") "H.265" else "H.264",
                listOf("h264", "h265"),
                if (settings.codec == "h265") "h265" else "h264",
                { if (it == "h265") "H.265" else "H.264" },
            ) { onChange(settings.copy(codec = it)) },
            boolRow(
                "真彩 4:4:4",
                "请求 4:4:4 色度；需电脑与设备支持，重连后生效",
                settings.trueColor,
            ) { onChange(settings.copy(trueColor = it)) },
            boolRow(
                "HDR",
                "请求 10-bit HDR 采集；需电脑与 HDR 显示支持，重连后生效",
                settings.hdr,
            ) { onChange(settings.copy(hdr = it)) },
            choiceRow(
                "画面缩放",
                "适应 / 铺满 / 原始比例",
                scaleLabel(settings.videoScale),
                listOf("fit", "fill", "original"),
                settings.videoScale,
                ::scaleLabel,
            ) { onChange(settings.copy(videoScale = it)) },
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
                "超级屏分辨率；跟随当前屏幕最安全",
                superScreenResolutionLabel(settings.superScreenResolution),
                listOf("follow", "1920x1080", "2560x1440", "3840x2160"),
                settings.superScreenResolution,
                ::superScreenResolutionLabel,
            ) { onChange(settings.copy(superScreenResolution = it)) },
            choiceRow(
                "缩放",
                "超级屏 DPI 缩放比例",
                "${settings.superScreenScale}%",
                listOf(100, 125, 150, 175, 200),
                settings.superScreenScale,
                { "$it%" },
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
                "需与设备 ABXY 布局一致",
                gamepadStyleLabel(settings.gamepadStyle),
                GamepadStyle.entries,
                settings.gamepadStyle,
                ::gamepadStyleLabel,
            ) { onChange(settings.copy(gamepadStyle = it)) },
            row(
                "手柄模式",
                "串流时始终直连远端，本地不处理按键",
                "直通电脑",
                enabled = false,
                tag = "固定",
            ),
            boolRow(
                "振动",
                "远端 gpd_vibration",
                settings.vibration,
            ) { onChange(settings.copy(vibration = it)) },
            choiceRow(
                "摇杆死区",
                "中心不动区，默认 16%",
                "${(settings.gamepadDeadzone * 100).toInt()}%",
                listOf(0.08f, 0.16f, 0.25f),
                settings.gamepadDeadzone,
                { "${(it * 100).toInt()}%" },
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
                "0.4×–2.5×",
                String.format(Locale.US, "%.1f×", settings.touchpadSensitivity),
                listOf(0.6f, 0.8f, 1.0f, 1.2f, 1.5f, 2.0f, 2.5f),
                settings.touchpadSensitivity,
                { String.format(Locale.US, "%.1f×", it) },
            ) { onChange(settings.copy(touchpadSensitivity = it)) },
            boolRow(
                "直接触摸视频",
                "触摸画面即移动鼠标；默认关闭",
                settings.directTouch,
            ) { onChange(settings.copy(directTouch = it)) },
            boolRow(
                "音频",
                "播放电脑声音",
                settings.audio,
            ) { onChange(settings.copy(audio = it)) },
        )

        SettingsCategory.SECURITY -> listOf(
            boolRow(
                "同步剪贴板",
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
                "显示脱敏的 FPS/码率/RTT",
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
                "按键声音",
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
                "启动后静默检查；发现新版本在设置与上屏提示",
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

private fun resolutionLabel(value: String): String = when (value) {
    "1280x720" -> "720p"
    else -> "1080p"
}

private fun qualityLabel(value: String): String = when (value) {
    "smooth" -> "流畅"
    "standard" -> "清晰"
    "bluray" -> "原画"
    else -> "高清"
}

private fun superScreenResolutionLabel(value: String): String = when (value) {
    "1920x1080" -> "1920×1080"
    "2560x1440" -> "2560×1440"
    "3840x2160" -> "3840×2160"
    else -> "跟随当前屏"
}

private fun scaleLabel(value: String): String = when (value) {
    "fill" -> "铺满"
    "original" -> "原始"
    else -> "适应"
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
