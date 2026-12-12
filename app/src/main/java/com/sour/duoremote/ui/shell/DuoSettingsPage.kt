// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.settings.SettingRow
import com.sour.duoremote.ui.settings.SettingsCategory
import com.sour.duoremote.ui.settings.settingsRows

data class DuoSettingsTop(
    val label: String,
    val description: String,
    val rows: List<String>,
)

private fun categoryIcon(category: SettingsCategory): ImageVector = when (category) {
    SettingsCategory.PICTURE -> Icons.Outlined.PlayArrow
    SettingsCategory.SCREEN -> Icons.Outlined.Monitor
    SettingsCategory.PERIPHERAL -> Icons.Outlined.SportsEsports
    SettingsCategory.SECURITY -> Icons.Outlined.Lock
    SettingsCategory.NETWORK -> Icons.Outlined.Wifi
    SettingsCategory.APPEARANCE -> Icons.Outlined.Palette
    SettingsCategory.ABOUT -> Icons.Outlined.Info
}

private fun categoryDescription(category: SettingsCategory): String = when (category) {
    SettingsCategory.PICTURE -> "画质、帧率与缩放"
    SettingsCategory.SCREEN -> "双屏、亮度与小窗"
    SettingsCategory.PERIPHERAL -> "手柄、触控与键盘"
    SettingsCategory.SECURITY -> "剪贴板与观看权限"
    SettingsCategory.NETWORK -> "诊断、重连与通道"
    SettingsCategory.APPEARANCE -> "主题、焦点与反馈"
    SettingsCategory.ABOUT -> "版本、许可与重置"
}

/**
 * Settings page using the LumaDuo category-rail + card + scrolling rows grammar.
 * The rows still come from the existing `settingsRows` source of truth, so this page
 * changes presentation only; persistence and protocol behaviour are untouched.
 */
@Composable
fun DuoSettingsPage(
    settings: DuoSettings,
    member: MemberState,
    onSettingsChange: (DuoSettings) -> Unit,
    onRestoreDefaults: () -> Unit,
    onBack: () -> Unit,
    onTopChanged: (DuoSettingsTop) -> Unit = {},
    entryFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    val category = SettingsCategory.entries[categoryIndex.coerceIn(0, SettingsCategory.entries.lastIndex)]
    var confirmReset by remember { mutableStateOf(false) }
    var lockedFeature by remember { mutableStateOf<String?>(null) }
    val optionEntryFocus = remember { FocusRequester() }
    val categoryFocus = remember {
        SettingsCategory.entries.associateWith { FocusRequester() }
    }
    val uriHandler = LocalUriHandler.current
    val rows = remember(category, settings, member) {
        settingsRows(category, settings, onSettingsChange) { confirmReset = true }
    }

    LaunchedEffect(category, settings) {
        onTopChanged(
            DuoSettingsTop(
                label = category.label,
                description = categoryDescription(category),
                rows = rows.take(5).map { "${it.title} · ${it.value}" },
            ),
        )
    }

    BackHandler {
        when {
            lockedFeature != null -> lockedFeature = null
            confirmReset -> confirmReset = false
            else -> onBack()
        }
    }

    Row(
        modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                    when {
                        lockedFeature != null -> lockedFeature = null
                        confirmReset -> confirmReset = false
                        else -> onBack()
                    }
                    true
                } else {
                    false
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.width(104.dp).fillMaxSize()) {
            SettingsCategory.entries.forEachIndexed { index, entry ->
                LumaFocusable(
                    onClick = { categoryIndex = index },
                    onFocused = { focused ->
                        if (focused && categoryIndex != index) categoryIndex = index
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(vertical = 2.dp),
                    cornerRadius = 8.dp,
                    focusRequester = if (index == 0) entryFocus else categoryFocus[entry],
                    extraFocusProperties = {
                        // Always enter at the top option instead of the row that happens to
                        // share this category's vertical position.
                        right = optionEntryFocus
                    },
                ) { focused ->
                    val background by animateColorAsState(
                        targetValue = when {
                            index == categoryIndex -> LumaColors.AccentSoft
                            focused -> LumaColors.Surface3
                            else -> Color.Transparent
                        },
                        animationSpec = tween(LumaMotion.Select),
                        label = "category-bg",
                    )
                    val foreground by animateColorAsState(
                        targetValue = if (index == categoryIndex) {
                            LumaColors.Accent
                        } else {
                            LumaColors.Secondary
                        },
                        animationSpec = tween(LumaMotion.Select),
                        label = "category-fg",
                    )
                    Row(
                        Modifier
                            .fillMaxSize()
                            .clip(LumaShapes.control)
                            .background(background)
                            .padding(horizontal = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = categoryIcon(entry),
                            contentDescription = null,
                            tint = foreground,
                            modifier = Modifier.width(18.dp).height(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = entry.label,
                            style = LumaType.bodyM,
                            color = foreground,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .clip(LumaShapes.card)
                .background(LumaColors.Surface1),
        ) {
            LumaTabTransition(
                index = categoryIndex,
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                val cat = SettingsCategory.entries[
                    index.coerceIn(0, SettingsCategory.entries.lastIndex)
                ]
                val catRows = remember(index, settings, member) {
                    settingsRows(cat, settings, onSettingsChange) { confirmReset = true }
                }
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                cat.label,
                                style = LumaType.label,
                                color = LumaColors.Text,
                            )
                            Text(
                                categoryDescription(cat),
                                style = LumaType.micro,
                                color = LumaColors.Tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (member.known) {
                            DuoChip(
                                member.label,
                                if (member.isVip) LumaColors.Vip else LumaColors.Accent,
                            )
                        }
                    }
                    if (cat == SettingsCategory.PICTURE && member.known) {
                        val effective = member.effective(settings)
                        val clamped = effective.fps != settings.fps ||
                            effective.quality != settings.quality ||
                            effective.bitrateMbps != settings.bitrateMbps
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp)
                                .clip(LumaShapes.control)
                                .background(
                                    if (clamped) LumaColors.Warning.copy(alpha = 0.09f)
                                    else LumaColors.Surface2,
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                when {
                                    member.isVip -> "VIP/SVIP：${member.maxFps} 帧、原画与自定义码率可用"
                                    clamped -> "免费版连接时按 30 帧 / 高清 / 自动码率；升级后恢复保存值"
                                    else -> "免费版：高清、30 帧、不限分辨率"
                                },
                                style = LumaType.micro,
                                color = if (clamped) LumaColors.Warning else LumaColors.Tertiary,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        val firstSelectable = catRows.indexOfFirst { it.enabled }
                        val upToCategory = if (cat == SettingsCategory.PICTURE) {
                            entryFocus
                        } else {
                            categoryFocus[cat]
                        }
                        catRows.forEachIndexed { rowIndex, row ->
                            val isEntry = cat == category && rowIndex == firstSelectable
                            SettingRowView(
                                row = row,
                                settings = settings,
                                member = member,
                                onSettingsChange = onSettingsChange,
                                onLocked = { lockedFeature = it },
                                focusRequester = if (isEntry) optionEntryFocus else null,
                                upFocus = if (isEntry) upToCategory else null,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }

    if (confirmReset) {
        val cancelFocus = rememberOverlayInitialFocus()
        DuoOverlay(onDismiss = { confirmReset = false }) {
            Column(
                Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                        confirmReset = false
                        true
                    } else {
                        false
                    }
                },
            ) {
                DuoConfirmPanel(
                    title = "恢复默认设置？",
                    body = "不会清除登录态、签名材料和设备列表。",
                    confirmLabel = "恢复",
                    cancelFocus = cancelFocus,
                    onCancel = { confirmReset = false },
                    onConfirm = {
                        confirmReset = false
                        onRestoreDefaults()
                    },
                )
            }
        }
    }

    val locked = lockedFeature
    if (locked != null) {
        val cancelFocus = rememberOverlayInitialFocus()
        DuoOverlay(onDismiss = { lockedFeature = null }) {
            Column(
                Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                        lockedFeature = null
                        true
                    } else {
                        false
                    }
                },
            ) {
                Text("会员专属", style = LumaType.titleM, color = LumaColors.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "$locked 属于 VIP/SVIP 权益。免费版仍可使用高清、30 帧和自动码率。",
                    style = LumaType.caption,
                    color = LumaColors.Secondary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "官方权益与价格以 UU 远程会员页为准；本客户端不提供应用内支付，也不会绕过服务端校验。",
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DuoTextButton(
                        "暂不",
                        onClick = { lockedFeature = null },
                        focusRequester = cancelFocus,
                        modifier = Modifier.weight(1f),
                    )
                    DuoTextButton(
                        "开通会员",
                        onClick = {
                            lockedFeature = null
                            uriHandler.openUri("https://uuyc.163.com/membership/")
                        },
                        accent = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingRowView(
    row: SettingRow,
    settings: DuoSettings,
    member: MemberState,
    onSettingsChange: (DuoSettings) -> Unit,
    onLocked: (String) -> Unit,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
) {
    val requiresReconnect = row.title in setOf("分辨率", "帧率", "画质", "码率上限")
    val lockedNow = member.known && !member.isVip && when (row.title) {
        "帧率" -> settings.fps > 30
        "画质" -> settings.quality == "bluray"
        "码率上限" -> settings.bitrateMbps > 0
        else -> false
    }
    val lockLabel = when {
        !member.known || member.isVip -> null
        row.title == "帧率" -> "免费 30"
        row.title == "画质" -> "免费高清"
        row.title == "码率上限" -> "VIP"
        else -> null
    }

    fun adjust(delta: Int) {
        if (member.known && !member.isVip) {
            when (row.title) {
                "帧率" -> {
                    if (settings.fps > 30) {
                        onSettingsChange(settings.copy(fps = 30))
                    } else if (delta > 0) {
                        onLocked("60 / 90 / 144 帧")
                    }
                    return
                }

                "画质" -> {
                    if (settings.quality == "bluray") {
                        onSettingsChange(settings.copy(quality = "hd"))
                        return
                    }
                    val values = listOf("smooth", "standard", "hd", "bluray")
                    val index = values.indexOf(settings.quality).let { if (it < 0) 0 else it }
                    val step = if (delta == 0) 1 else delta
                    val next = values[(index + step + values.size) % values.size]
                    if (next == "bluray") {
                        onLocked("原画")
                    } else {
                        row.adjust?.invoke(delta)
                    }
                    return
                }

                "码率上限" -> {
                    if (settings.bitrateMbps > 0) {
                        onSettingsChange(settings.copy(bitrateMbps = 0))
                    } else if (delta > 0) {
                        onLocked("自定义码率")
                    }
                    return
                }
            }
        }
        row.adjust?.invoke(delta)
    }

    DuoSettingRow(
        title = row.title,
        detail = row.description,
        value = row.value,
        enabled = row.enabled,
        requiresReconnect = requiresReconnect,
        locked = lockedNow,
        lockLabel = lockLabel,
        danger = row.danger,
        tag = row.tag,
        focusRequester = focusRequester,
        extraFocusProperties = { if (upFocus != null) up = upFocus },
        onActivate = {
            if (row.adjust != null) adjust(1) else row.action()
        },
        onAdjust = row.adjust?.let { { delta: Int -> adjust(delta) } },
    )
}
