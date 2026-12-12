// SPDX-License-Identifier: GPL-3.0-only
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.sour.duoremote.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.ui.home.DemoDevice
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.LumaType

private enum class DeviceFilter(val label: String) {
    ALL("全部"),
    ONLINE("在线"),
    SHARED("共享"),
}

private fun filterDevices(devices: List<DemoDevice>, filter: DeviceFilter): List<DemoDevice> =
    when (filter) {
        DeviceFilter.ALL -> devices
        DeviceFilter.ONLINE -> devices.filter { it.online }
        DeviceFilter.SHARED -> devices.filter { it.shared }
    }

/**
 * The UU cloud-device analogue of LumaDuo's host page: list on the left, a detail
 * and primary actions on the right. Every row is a Compose focus target; the top
 * display only mirrors the selection.
 */
@Composable
fun DuoDevicesPage(
    devices: List<DemoDevice>,
    selectedId: String,
    member: MemberState,
    preferenceSummary: String,
    sessionStatus: String?,
    loading: Boolean,
    error: String?,
    onSelect: (DemoDevice) -> Unit,
    onConnect: (DemoDevice) -> Unit,
    onManage: (DemoDevice) -> Unit,
    onPreferences: () -> Unit,
    onRefresh: () -> Unit,
    onAccount: () -> Unit,
    onBack: () -> Unit,
    entryFocus: FocusRequester? = null,
    /** Top-bar refresh action, reachable with Up from the first row of either region. */
    refreshFocus: FocusRequester? = null,
    /** Optional shared target so Confirm on a device card can jump to the right panel. */
    connectFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf(DeviceFilter.ALL) }
    val visible = remember(devices, filter) { filterDevices(devices, filter) }
    val selected = visible.firstOrNull { it.id == selectedId } ?: visible.firstOrNull()
    val keys = LocalDuoKeys.current
    val listFocus = remember { FocusRequester() }
    val connect = connectFocus ?: remember { FocusRequester() }
    LaunchedEffect(visible) {
        if (visible.isNotEmpty() && visible.none { it.id == selectedId }) {
            onSelect(visible.first())
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        val detailWidth = if (maxWidth < 560.dp) 200.dp else 232.dp
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxSize()) {
                DuoSectionHeader("最近设备", "${devices.size} 台 · ${devices.count { it.online }} 在线")
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    DeviceFilter.entries.forEach { entry ->
                        DuoTextButton(
                            entry.label,
                            onClick = { filter = entry },
                            accent = entry == filter,
                            focusRequester = if (entry == DeviceFilter.ALL) entryFocus else null,
                            modifier = Modifier.weight(1f),
                            extraFocusProperties = {
                                if (refreshFocus != null) up = refreshFocus
                            },
                        )
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        error,
                        style = LumaType.micro,
                        color = LumaColors.Error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                LumaTabTransition(
                    index = filter.ordinal,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { index ->
                    val tabFilter = DeviceFilter.entries[
                        index.coerceIn(0, DeviceFilter.entries.lastIndex)
                    ]
                    val list = if (tabFilter == filter) visible else filterDevices(devices, tabFilter)
                    val tabSelectedId = (
                        list.firstOrNull { it.id == selectedId }
                            ?: list.firstOrNull()
                        )?.id
                    Column(Modifier.fillMaxSize()) {
                        when {
                            loading && devices.isEmpty() -> DuoEmpty(
                                "正在读取设备…",
                                "UU 远程设备列表",
                                Modifier.weight(1f),
                            )

                            devices.isEmpty() -> DuoEmpty(
                                title = "还没有设备",
                                detail = "在电脑上打开 UU 远程并登录，然后刷新",
                                modifier = Modifier.weight(1f),
                                action = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DuoTextButton("刷新", onClick = onRefresh, accent = true)
                                        DuoTextButton("账号", onClick = onAccount)
                                    }
                                },
                            )

                            list.isEmpty() -> DuoEmpty(
                                title = when (tabFilter) {
                                    DeviceFilter.ONLINE -> "没有在线设备"
                                    DeviceFilter.SHARED -> "没有共享设备"
                                    else -> "没有匹配设备"
                                },
                                detail = "切换到“全部”查看其他设备",
                                modifier = Modifier.weight(1f),
                            )

                            else -> LazyColumn(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(list, key = { _, device -> device.id }) { rowIndex, device ->
                                    DeviceRow(
                                        device = device,
                                        selected = device.id == tabSelectedId,
                                        focusRequester = if (
                                            tabFilter == filter && device.id == tabSelectedId
                                        ) {
                                            listFocus
                                        } else {
                                            null
                                        },
                                        modifier = Modifier.focusProperties {
                                            right = connect
                                            if (rowIndex == list.lastIndex) {
                                                down = FocusRequester.Cancel
                                            }
                                        },
                                        onFocus = {
                                            if (tabFilter == filter && device.id != tabSelectedId) {
                                                onSelect(device)
                                            }
                                        },
                                        onClick = {
                                            onSelect(device)
                                            // Confirm on a card is a shortcut to the detail
                                            // panel's primary action, not an immediate connect.
                                            if (device.online) runCatching { connect.requestFocus() }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${keys.confirm} 选择 · ${keys.back} 返回 · → 详情",
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                )
            }
            DeviceDetail(
                device = selected,
                member = member,
                preferenceSummary = preferenceSummary,
                sessionStatus = sessionStatus,
                onConnect = onConnect,
                onManage = onManage,
                onPreferences = onPreferences,
                connectFocus = connect,
                listFocus = listFocus,
                refreshFocus = refreshFocus,
                modifier = Modifier.width(detailWidth).fillMaxSize(),
            )
        }
    }
}

@Composable
private fun DeviceRow(
    device: DemoDevice,
    selected: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val icon = if (device.os.startsWith("mac", ignoreCase = true)) {
        Icons.Outlined.Laptop
    } else {
        Icons.Outlined.Monitor
    }
    LumaFocusable(
        onClick = onClick,
        onFocused = { focused -> if (focused) onFocus() },
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .padding(vertical = 3.dp),
        cornerRadius = 10.dp,
        focusRequester = focusRequester,
    ) { focused ->
        // Navigation moves the ring instantly; the card tint eases so scanning the list
        // does not flash a new selection on every key press.
        val selectedAmount by animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = tween(LumaMotion.Select),
            label = "device-selected",
        )
        val focusedAmount by animateFloatAsState(
            targetValue = if (focused) 1f else 0f,
            animationSpec = tween(LumaMotion.ValueIn),
            label = "device-focused",
        )
        val base = lerp(LumaColors.Surface1, LumaColors.Surface3, focusedAmount)
        val tinted = lerp(LumaColors.Surface1, LumaColors.Accent, 0.13f)
        val cardStart = lerp(base, tinted, selectedAmount)
        val cardEnd = lerp(base, LumaColors.Surface1, selectedAmount)
        val cardOutline = lerp(
            Color.Transparent,
            LumaColors.Accent.copy(alpha = 0.38f),
            selectedAmount,
        )
        Row(
            Modifier
                .fillMaxSize()
                .clip(LumaShapes.card)
                .background(Brush.horizontalGradient(listOf(cardStart, cardEnd)))
                .border(
                    1.dp,
                    cardOutline,
                    LumaShapes.card,
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (device.online) LumaColors.Accent else LumaColors.Disabled,
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (device.online) LumaColors.Success else LumaColors.Disabled),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = device.name,
                        style = LumaType.bodyM.copy(fontWeight = FontWeight.Medium),
                        color = if (device.online) LumaColors.Text else LumaColors.Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (device.shared) {
                        Spacer(Modifier.width(6.dp))
                        DuoChip("共享", LumaColors.Signal)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(if (device.online) "在线" else "离线")
                        if (device.os.isNotBlank() && device.os != "—") {
                            append(" · ")
                            append(device.os)
                        }
                        if (device.lastSeen.isNotBlank() && device.lastSeen != "—") {
                            append(" · ")
                            append(device.lastSeen)
                        }
                    },
                    style = LumaType.micro,
                    color = LumaColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (device.online) "可连接" else "离线",
                style = LumaType.micro.copy(fontWeight = FontWeight.Medium),
                color = if (device.online) LumaColors.Accent else LumaColors.Tertiary,
                modifier = Modifier
                    .clip(LumaShapes.chip)
                    .background(LumaColors.Surface3)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = LumaColors.Tertiary,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun DeviceDetail(
    device: DemoDevice?,
    member: MemberState,
    preferenceSummary: String,
    sessionStatus: String?,
    onConnect: (DemoDevice) -> Unit,
    onManage: (DemoDevice) -> Unit,
    onPreferences: () -> Unit,
    connectFocus: FocusRequester,
    listFocus: FocusRequester,
    refreshFocus: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .padding(12.dp),
    ) {
        if (device == null) {
            DuoEmpty(
                title = "选择一台设备",
                detail = "右侧显示详情与操作",
                modifier = Modifier.weight(1f),
            )
            return
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = LumaType.titleM,
                    color = LumaColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = device.os.ifBlank { "UU 云设备" },
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (device.online) LumaColors.Success else LumaColors.Disabled),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DuoChip(
                if (device.online) "在线" else "离线",
                if (device.online) LumaColors.Success else LumaColors.Disabled,
            )
            DuoChip(if (device.shared) "共享设备" else "我的设备")
            if (member.known) {
                DuoChip(
                    "${member.label} · ${member.maxFps} 帧",
                    if (member.isVip) LumaColors.Vip else LumaColors.Accent,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        DetailLine("系统", device.os.ifBlank { "—" })
        DetailLine("最近在线", device.lastSeen.ifBlank { "—" })
        DetailLine("上次画面", device.resolution.ifBlank { "—" })
        DetailLine("连接方式", "UU 云远控")
        DetailLine("连接偏好", preferenceSummary)
        if (sessionStatus != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                sessionStatus,
                style = LumaType.micro,
                color = LumaColors.Accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))

        DuoTextButton(
            text = if (device.online) "连接" else "离线",
            onClick = { onConnect(device) },
            enabled = device.online,
            accent = device.online,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties {
                    left = listFocus
                    if (refreshFocus != null) up = refreshFocus
                },
            focusRequester = connectFocus,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DuoTextButton(
                "设备管理",
                onClick = { onManage(device) },
                modifier = Modifier
                    .weight(1f)
                    .focusProperties { left = listFocus },
            )
            DuoTextButton(
                "连接偏好",
                onClick = onPreferences,
                modifier = Modifier
                    .weight(1f)
                    .focusProperties { left = listFocus },
            )
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Text(
            label,
            style = LumaType.micro,
            color = LumaColors.Tertiary,
            modifier = Modifier.width(56.dp),
        )
        Text(
            value,
            style = LumaType.micro,
            color = LumaColors.Secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
