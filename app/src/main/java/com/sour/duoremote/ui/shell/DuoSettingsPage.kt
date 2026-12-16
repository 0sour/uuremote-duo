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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DesktopWindows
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sour.duoremote.BuildConfig
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.protocol.api.UpdateChecker
import com.sour.duoremote.protocol.api.UpdateResult
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.settings.SettingChoice
import com.sour.duoremote.ui.settings.SettingRow
import com.sour.duoremote.ui.settings.SettingsCategory
import com.sour.duoremote.ui.settings.settingsRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DuoSettingsTop(
    val label: String,
    val description: String,
    val rows: List<String>,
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

private fun categoryDescription(category: SettingsCategory): String = when (category) {
    SettingsCategory.PICTURE -> "画质、帧率与缩放"
    SettingsCategory.SCREEN -> "双屏、小窗与列表"
    SettingsCategory.SUPER -> "分辨率与缩放"
    SettingsCategory.PERIPHERAL -> "手柄、触控与键盘"
    SettingsCategory.SECURITY -> "剪贴板、观看、锁屏与防窥"
    SettingsCategory.NETWORK -> "诊断、重连与通道"
    SettingsCategory.APPEARANCE -> "焦点与反馈"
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
    var pickerRow by remember { mutableStateOf<SettingRow?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateResult?>(null) }
    val scope = rememberCoroutineScope()
    val optionEntryFocus = remember { FocusRequester() }
    val categoryFocus = remember {
        SettingsCategory.entries.associateWith { FocusRequester() }
    }
    val uriHandler = LocalUriHandler.current

    fun checkForUpdate() {
        if (updateChecking) return
        updateChecking = true
        updateStatus = "检查中…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.check(BuildConfig.VERSION_NAME)
            }
            updateChecking = false
            updateStatus = when (result) {
                is UpdateResult.Available -> "发现 v${result.version}"
                is UpdateResult.UpToDate -> "已是最新"
                is UpdateResult.Failed -> "检查失败"
            }
            updateResult = result
        }
    }

    val rows = remember(category, settings, member, updateStatus) {
        settingsRows(
            category,
            settings,
            onSettingsChange,
            { confirmReset = true },
            updateStatus,
            ::checkForUpdate,
        )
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
            updateResult != null -> updateResult = null
            pickerRow != null -> pickerRow = null
            lockedFeature != null -> lockedFeature = null
            confirmReset -> confirmReset = false
            else -> onBack()
        }
    }

    Row(
        modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && pickerRow != null) {
                    // The picker requests focus on its first frame. Until that request
                    // lands, swallow navigation here so the page ring cannot flash or
                    // move behind the dialog.
                    when (event.key) {
                        Key.DirectionUp, Key.DirectionDown,
                        Key.DirectionLeft, Key.DirectionRight,
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA
                        -> return@onPreviewKeyEvent true
                    }
                }
                if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                    when {
                        updateResult != null -> updateResult = null
                        pickerRow != null -> pickerRow = null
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
                    // A ring outside the pill reads larger than the old inset ring, matching
                    // the device filters.
                    outerRing = true,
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
                val catRows = remember(index, settings, member, updateStatus) {
                    settingsRows(
                        cat,
                        settings,
                        onSettingsChange,
                        { confirmReset = true },
                        updateStatus,
                        ::checkForUpdate,
                    )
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
                            entryFocus ?: categoryFocus[cat]
                        } else {
                            categoryFocus[cat]
                        }
                        catRows.forEachIndexed { rowIndex, row ->
                            val isEntry = cat == category && rowIndex == firstSelectable
                            SettingRowView(
                                row = row,
                                member = member,
                                onPick = { pickerRow = it },
                                focusRequester = if (isEntry) optionEntryFocus else null,
                                upFocus = if (isEntry) upToCategory else null,
                                // Left always returns to the category tab shown on screen,
                                // instead of letting spatial search pick a neighbour.
                                leftFocus = upToCategory,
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

    val picker = pickerRow
    if (picker != null) {
        val choices = picker.choices.orEmpty()
        val choiceFocus = remember(picker) { List(choices.size) { FocusRequester() } }
        val initialIndex = choices.indexOfFirst { it.selected }.takeIf { it >= 0 } ?: 0
        val view = LocalView.current
        // Opening the picker grabs focus on the first frame; a direction key pressed at
        // the same time as Confirm can still land just after that and move the highlight.
        // Ignore navigation for a short settle window so the first visible state is stable.
        val openedAt = remember(picker) { android.os.SystemClock.uptimeMillis() }
        LaunchedEffect(picker) {
            withFrameNanos { }
            runCatching { view.requestFocus() }
            runCatching { choiceFocus.getOrNull(initialIndex)?.requestFocus() }
            delay(80)
            runCatching { choiceFocus.getOrNull(initialIndex)?.requestFocus() }
        }
        DuoOverlay(onDismiss = { pickerRow = null }) {
            Column(
                Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        val navigating = event.key == Key.DirectionUp ||
                            event.key == Key.DirectionDown ||
                            event.key == Key.DirectionLeft ||
                            event.key == Key.DirectionRight
                        if (navigating &&
                            android.os.SystemClock.uptimeMillis() - openedAt < 120
                        ) {
                            return@onPreviewKeyEvent true
                        }
                        if (event.key == Key.ButtonB) {
                            pickerRow = null
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                },
            ) {
                Text(picker.title, style = LumaType.titleM, color = LumaColors.Text)
                if (picker.description.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        picker.description,
                        style = LumaType.micro,
                        color = LumaColors.Tertiary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                choices.forEachIndexed { index, choice ->
                    PickerChoiceRow(
                        choice = choice,
                        focusRequester = choiceFocus[index],
                        upFocus = choiceFocus[if (index == 0) index else index - 1],
                        downFocus = choiceFocus[if (index == choices.lastIndex) index else index + 1],
                        onActivate = {
                            pickerRow = null
                            if (choice.vip && member.known && !member.isVip) {
                                lockedFeature = lockedFeatureName(picker.title)
                            } else {
                                choice.apply()
                            }
                        },
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    val update = updateResult
    if (update != null) {
        val okFocus = rememberOverlayInitialFocus()
        DuoOverlay(onDismiss = { updateResult = null }) {
            Column(
                Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                        updateResult = null
                        true
                    } else {
                        false
                    }
                },
            ) {
                when (update) {
                    is UpdateResult.Available -> {
                        Text(
                            "发现新版本 v${update.version}",
                            style = LumaType.titleM,
                            color = LumaColors.Text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            update.notes.take(600).ifBlank { "GitHub Releases 已发布新版本。" },
                            style = LumaType.caption,
                            color = LumaColors.Secondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DuoTextButton(
                                "稍后",
                                onClick = { updateResult = null },
                                focusRequester = okFocus,
                                modifier = Modifier.weight(1f),
                            )
                            DuoTextButton(
                                "打开下载页",
                                onClick = {
                                    updateResult = null
                                    uriHandler.openUri(update.url)
                                },
                                accent = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is UpdateResult.UpToDate -> {
                        Text("已是最新版本", style = LumaType.titleM, color = LumaColors.Text)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "当前 v${BuildConfig.VERSION_NAME} 已是最新版本。",
                            style = LumaType.caption,
                            color = LumaColors.Secondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        DuoTextButton(
                            "好的",
                            onClick = { updateResult = null },
                            accent = true,
                            focusRequester = okFocus,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is UpdateResult.Failed -> {
                        Text("检查更新失败", style = LumaType.titleM, color = LumaColors.Text)
                        Spacer(Modifier.height(6.dp))
                        Text(update.message, style = LumaType.caption, color = LumaColors.Warning)
                        Spacer(Modifier.height(14.dp))
                        DuoTextButton(
                            "好的",
                            onClick = { updateResult = null },
                            accent = true,
                            focusRequester = okFocus,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerChoiceRow(
    choice: SettingChoice,
    focusRequester: FocusRequester?,
    upFocus: FocusRequester?,
    downFocus: FocusRequester?,
    onActivate: () -> Unit,
) {
    LumaFocusable(
        onClick = onActivate,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(vertical = 2.dp),
        cornerRadius = 8.dp,
        focusRequester = focusRequester,
        outerRing = true,
        extraFocusProperties = {
            // Closed loop: the ring can never leave the option list for the settings page
            // behind the dialog.
            if (upFocus != null) up = upFocus
            if (downFocus != null) down = downFocus
            if (focusRequester != null) {
                left = focusRequester
                right = focusRequester
            }
        },
    ) { focused ->
        val background by animateColorAsState(
            targetValue = when {
                // Keep the blue "current value" fill while the ring sits on it, and while
                // the ring moves away. Replacing it with the focus fill made the current
                // option flash grey on every focus change.
                choice.selected -> LumaColors.AccentSoft
                focused -> LumaColors.Surface3
                else -> Color.Transparent
            },
            animationSpec = tween(LumaMotion.Select),
            label = "picker-bg",
        )
        Row(
            Modifier
                .fillMaxSize()
                .clip(LumaShapes.control)
                .background(background)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                choice.label,
                style = LumaType.bodyM,
                color = if (choice.selected) LumaColors.Accent else LumaColors.Text,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (choice.vip) {
                DuoChip("VIP", LumaColors.Vip)
                Spacer(Modifier.width(6.dp))
            }
            // Always reserve the check slot. If it only existed on the selected row, the
            // trailing mark would push that row's VIP chip left and break the column.
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (choice.selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "当前",
                        tint = LumaColors.Accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

private fun lockedFeatureName(title: String): String = when (title) {
    "帧率" -> "60 / 90 / 144 帧"
    "画质" -> "原画"
    "码率上限" -> "自定义码率"
    else -> title
}

@Composable
private fun SettingRowView(
    row: SettingRow,
    member: MemberState,
    onPick: (SettingRow) -> Unit,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    leftFocus: FocusRequester? = null,
) {
    val hasVipChoice = row.choices?.any { it.vip } == true
    val selectedVip = row.choices?.any { it.selected && it.vip } == true
    val lockedNow = selectedVip && member.known && !member.isVip
    val lockLabel = when {
        !member.known || member.isVip -> null
        row.title == "帧率" -> "免费 30"
        row.title == "画质" -> "免费高清"
        else -> null
    }

    DuoSettingRow(
        title = row.title,
        detail = row.description,
        value = row.value,
        enabled = row.enabled,
        locked = lockedNow,
        lockLabel = lockLabel,
        paid = hasVipChoice,
        danger = row.danger,
        tag = row.tag,
        isSubpage = row.choices != null,
        outerRing = true,
        focusRequester = focusRequester,
        extraFocusProperties = {
            if (upFocus != null) up = upFocus
            if (leftFocus != null) left = leftFocus
        },
        onActivate = {
            if (row.choices != null) onPick(row) else row.action()
        },
    )
}
