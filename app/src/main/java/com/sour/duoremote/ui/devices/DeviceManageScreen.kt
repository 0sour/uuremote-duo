package com.sour.duoremote.ui.devices

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.ui.components.BannerTone
import com.sour.duoremote.ui.components.DuoAction
import com.sour.duoremote.ui.components.DuoActionBar
import com.sour.duoremote.ui.components.DuoBanner
import com.sour.duoremote.ui.components.DuoPageHeader
import com.sour.duoremote.ui.components.gamepadFocusRing
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.home.DemoDevice
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import kotlinx.coroutines.delay

@Composable
fun DeviceManageScreen(
    devices: List<DemoDevice>,
    selectedId: String,
    ui: DeviceManageUiState,
    onSelect: (DemoDevice) -> Unit,
    onRename: (DemoDevice) -> Unit,
    onReboot: (DemoDevice) -> Unit,
    onRemove: (DemoDevice) -> Unit,
    onConfirm: () -> Unit,
    onCancelAction: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val keys = LocalDuoKeys.current
    val listState = rememberLazyListState()
    val visible = ui.filtered(devices)
    val selected = ui.selectedDevice(devices)
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = FocusRequester()
    val searchFocus = FocusRequester()

    BackHandler(onBack = onBack)
    LaunchedEffect(visible.size) { ui.clamp(visible.size) }
    LaunchedEffect(ui.index, visible.size) {
        if (visible.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(ui.index.coerceIn(0, visible.lastIndex)) }
        }
    }
    LaunchedEffect(ui.action) {
        if (ui.action == DeviceManageAction.RENAME) {
            delay(120)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else if (!ui.searching) {
            keyboard?.hide()
        }
    }
    LaunchedEffect(ui.searching) {
        if (ui.searching) {
            delay(120)
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(colors.bg)) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            DuoPageHeader(
                title = "设备管理",
                subtitle = "重命名、重启或从账号移除",
                onBack = onBack,
                trailing = "${devices.count { it.online }} 台在线",
                compact = !wide,
            )
            if (ui.searching) {
                OutlinedTextField(
                    value = ui.query,
                    onValueChange = ui::updateQuery,
                    singleLine = true,
                    label = { Text("搜索设备名称或系统") },
                    textStyle = LumaType.bodyL,
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .focusRequester(searchFocus),
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Box(
                        Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(LumaColors.Surface1)
                            .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                            .clickable(onClick = ui::startSearch)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("搜索", style = LumaType.bodyM, color = LumaColors.Accent)
                    }
                }
            }
            val message = ui.error ?: ui.notice
            if (message != null) {
                DuoBanner(
                    text = message,
                    tone = if (ui.error != null) BannerTone.Error else BannerTone.Info,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }
            if (visible.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        if (ui.searching && ui.query.isNotBlank()) "没有匹配的设备"
                        else "还没有设备，回到主页按 Y 刷新",
                        style = LumaType.bodyM,
                        color = LumaColors.Tertiary,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(visible, key = { _, device -> device.id }) { index, device ->
                        DeviceRow(
                            device = device,
                            selected = index == ui.index,
                            current = device.id == selectedId,
                            onClick = {
                                ui.select(index)
                                onSelect(device)
                            },
                        )
                    }
                }
            }
            DuoActionBar(
                actions = listOf(
                    DuoAction(
                        "重命名",
                        enabled = selected != null && !ui.busy,
                    ),
                    DuoAction(
                        "重启",
                        enabled = selected?.online == true && !ui.busy,
                    ),
                    DuoAction(
                        "移除",
                        enabled = selected != null && selected.online.not() && !ui.busy,
                    ),
                    DuoAction("返回"),
                ),
                onAction = { index ->
                    when (index) {
                        0 -> selected?.let(onRename)
                        1 -> selected?.let(onReboot)
                        2 -> selected?.let(onRemove)
                        else -> onBack()
                    }
                },
                height = 44,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
            )
            Text(
                "${keys.secondary} 重命名 · ${keys.action} 重启 · SELECT 移除 · L2 搜索 · ${keys.back} 返回",
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
            )
        }

        val action = ui.action
        if (action != null) {
            DeviceActionOverlay(
                action = action,
                device = selected,
                ui = ui,
                focusRequester = focusRequester,
                onConfirm = onConfirm,
                onCancel = onCancelAction,
            )
        }
    }
}

@Composable
fun DeviceManageTopPreview(
    devices: List<DemoDevice>,
    selectedId: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val selected = devices.firstOrNull { it.id == selectedId } ?: devices.firstOrNull()
    Column(modifier.fillMaxSize().background(colors.bg)) {
        DuoPageHeader(
            title = "设备管理",
            subtitle = "上屏只读 · 请在下屏操作",
            onBack = null,
            trailing = "${devices.count { it.online }} 台在线",
            compact = false,
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                selected?.name ?: "还没有设备",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            if (selected != null) {
                Text(
                    "${if (selected.online) "在线" else "离线"} · ${selected.os} · " +
                        if (selected.shared) "他人共享" else "我的设备",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "重命名会修改账号里的设备别名；重启需要设备在线；移除只允许离线设备。",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun DeviceRow(
    device: DemoDevice,
    selected: Boolean,
    current: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .gamepadFocusRing(selected, 10.dp)
            .clip(LumaShapes.card)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        listOf(LumaColors.Accent.copy(alpha = 0.13f), LumaColors.Surface1),
                    )
                } else {
                    Brush.horizontalGradient(listOf(LumaColors.Surface1, LumaColors.Surface1))
                },
            )
            .border(
                1.dp,
                if (selected) LumaColors.Accent.copy(alpha = 0.38f) else LumaColors.Outline.copy(alpha = 0.55f),
                LumaShapes.card,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            if (device.os.startsWith("mac", ignoreCase = true)) Icons.Outlined.Laptop else Icons.Outlined.Monitor,
            contentDescription = null,
            tint = if (device.online) LumaColors.Accent else LumaColors.Disabled,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    device.name,
                    style = LumaType.bodyL.copy(fontWeight = FontWeight.SemiBold),
                    color = LumaColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (current) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "当前",
                        style = LumaType.micro,
                        color = LumaColors.Accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(LumaColors.AccentSoft)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (device.shared) {
                    Spacer(Modifier.width(6.dp))
                    Text("共享", style = LumaType.micro, color = LumaColors.Tertiary)
                }
            }
            Text(
                "${if (device.online) "在线" else "离线"} · ${device.os}",
                style = LumaType.caption,
                color = LumaColors.Tertiary,
                maxLines = 1,
            )
        }
        Text(
            device.lastSeen,
            style = LumaType.caption,
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun DeviceActionOverlay(
    action: DeviceManageAction,
    device: DemoDevice?,
    ui: DeviceManageUiState,
    focusRequester: FocusRequester,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalDuoColors.current
    Box(
        Modifier
            .fillMaxSize()
            .imePadding()
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = {}),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .padding(top = 8.dp)
                .width(560.dp)
                .heightIn(max = 280.dp)
                .clip(LumaShapes.sheet)
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, LumaShapes.sheet)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                when (action) {
                    DeviceManageAction.RENAME -> "重命名设备"
                    DeviceManageAction.REBOOT -> "重启电脑"
                    DeviceManageAction.REMOVE -> "从账号移除"
                },
                style = LumaType.titleM,
                color = LumaColors.Text,
            )
            Text(
                device?.name.orEmpty(),
                style = LumaType.caption,
                color = LumaColors.Secondary,
            )
            when (action) {
                DeviceManageAction.RENAME -> OutlinedTextField(
                    value = ui.draftName,
                    onValueChange = ui::updateDraftName,
                    singleLine = true,
                    label = { Text("设备名称（1–40 字）") },
                    textStyle = LumaType.bodyL,
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )

                DeviceManageAction.REBOOT -> Text(
                    "将向这台在线设备发送重启请求。未保存的工作可能丢失。",
                    style = LumaType.caption,
                    color = LumaColors.Warning,
                )

                DeviceManageAction.REMOVE -> Text(
                    if (device?.shared == true) {
                        "将从当前账号的共享设备列表移除，不会影响设备本身。"
                    } else {
                        "将解除该设备与当前账号的绑定。设备离线时才可移除。"
                    },
                    style = LumaType.caption,
                    color = LumaColors.Warning,
                )
            }
            if (ui.error != null) {
                DuoBanner(text = ui.error.orEmpty(), tone = BannerTone.Error)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (ui.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.weight(1f))
                }
                OverlayButton(
                    label = "取消",
                    primary = false,
                    selected = ui.confirmIndex == 1,
                    enabled = !ui.busy,
                    onClick = onCancel,
                )
                OverlayButton(
                    label = if (action == DeviceManageAction.REMOVE) "确认移除" else "确认",
                    primary = true,
                    selected = ui.confirmIndex == 0,
                    enabled = !ui.busy && when (action) {
                        DeviceManageAction.RENAME ->
                            ui.draftName.trim().isNotEmpty() && ui.draftName.length <= 40
                        else -> device != null
                    },
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LumaColors.Text,
    unfocusedTextColor = LumaColors.Text,
    focusedContainerColor = LumaColors.Surface1,
    unfocusedContainerColor = LumaColors.Surface1,
    cursorColor = LumaColors.Accent,
    focusedBorderColor = LumaColors.Accent,
    unfocusedBorderColor = LumaColors.Outline,
    focusedLabelColor = LumaColors.Accent,
    unfocusedLabelColor = LumaColors.Tertiary,
)

@Composable
private fun OverlayButton(
    label: String,
    primary: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .height(40.dp)
            .gamepadFocusRing(selected, 9.dp)
            .clip(shape)
            .background(
                when {
                    !enabled -> LumaColors.Surface1
                    primary -> LumaColors.Accent
                    selected -> LumaColors.Surface3
                    else -> LumaColors.Surface1
                },
            )
            .border(
                1.dp,
                when {
                    !enabled -> LumaColors.Outline.copy(alpha = 0.5f)
                    primary -> LumaColors.Accent
                    selected -> LumaColors.FocusRing.copy(alpha = 0.5f)
                    else -> LumaColors.Outline
                },
                shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = LumaType.bodyM.copy(fontWeight = FontWeight.Medium),
            color = when {
                !enabled -> LumaColors.Disabled
                primary -> LumaColors.OnAccent
                else -> LumaColors.Text
            },
        )
    }
}
