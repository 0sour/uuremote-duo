// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sour.duoremote.ui.components.duoFocusRing
import com.sour.duoremote.ui.devices.DeviceManageAction
import com.sour.duoremote.ui.devices.DeviceManageUiState
import com.sour.duoremote.ui.home.DemoDevice
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.luma.lumaPageEnter
import kotlinx.coroutines.delay

/**
 * Per-device action sheet opened from the device page. The old full-screen management page
 * listed every device again; this sheet is scoped to the device already selected on the
 * page. Destructive actions ask once more inside the same sheet.
 */
@Composable
fun DeviceManageOverlay(
    device: DemoDevice,
    ui: DeviceManageUiState,
    filesAvailable: Boolean,
    filesAllowed: Boolean = true,
    onBeginAction: (DeviceManageAction) -> Unit,
    onConfirm: () -> Unit,
    onCancelAction: () -> Unit,
    onFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val action = ui.action
    DuoOverlay(onDismiss = { if (action == null) onDismiss() else onCancelAction() }) {
        Column(
            Modifier
                .lumaPageEnter(ui.action)
                .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.ButtonB, Key.Back -> {
                        if (ui.action == null) onDismiss() else onCancelAction()
                        true
                    }

                    else -> false
                }
            },
        ) {
            when (action) {
                null -> ManageActionList(
                    device = device,
                    ui = ui,
                    filesAvailable = filesAvailable,
                    filesAllowed = filesAllowed,
                    onBeginAction = onBeginAction,
                    onFiles = onFiles,
                )

                DeviceManageAction.RENAME -> RenamePanel(
                    device = device,
                    ui = ui,
                    onConfirm = onConfirm,
                    onCancel = onCancelAction,
                )

                DeviceManageAction.REBOOT,
                DeviceManageAction.SHUTDOWN,
                DeviceManageAction.REMOVE,
                -> ConfirmPanel(
                    device = device,
                    ui = ui,
                    action = action,
                    onConfirm = onConfirm,
                    onCancel = onCancelAction,
                )
            }
        }
    }
}

private data class ManageActionItem(
    val title: String,
    val detail: String,
    val icon: ImageVector,
    val enabled: Boolean,
    val danger: Boolean = false,
    val tag: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun ManageActionList(
    device: DemoDevice,
    ui: DeviceManageUiState,
    filesAvailable: Boolean,
    filesAllowed: Boolean,
    onBeginAction: (DeviceManageAction) -> Unit,
    onFiles: () -> Unit,
) {
    val online = device.online
    val actions = listOf(
        ManageActionItem(
            title = "改名",
            detail = "修改账号里的设备别名",
            icon = Icons.Outlined.Edit,
            enabled = !ui.busy,
        ) { onBeginAction(DeviceManageAction.RENAME) },
        ManageActionItem(
            title = "文件传输",
            detail = when {
                !online -> "设备离线，无法传输文件"
                !filesAllowed -> "仅观看模式下不可用"
                filesAvailable -> "在这台设备上收发文件"
                else -> "将自动连接该设备并打开文件传输"
            },
            icon = Icons.Outlined.Folder,
            enabled = online && filesAllowed && !ui.busy,
        ) { onFiles() },
        ManageActionItem(
            title = "重启",
            detail = if (online) "发送重启请求；未保存的工作可能丢失" else "设备离线，无法重启",
            icon = Icons.Outlined.RestartAlt,
            enabled = online && !ui.busy,
            danger = true,
        ) { onBeginAction(DeviceManageAction.REBOOT) },
        ManageActionItem(
            title = "关机",
            detail = if (online) "发送关机请求；未保存的工作可能丢失" else "设备离线，无法关机",
            icon = Icons.Outlined.PowerSettingsNew,
            enabled = online && !ui.busy,
            danger = true,
        ) { onBeginAction(DeviceManageAction.SHUTDOWN) },
        ManageActionItem(
            title = "删除设备",
            detail = if (online) "在线设备需先在设备上退出登录" else "解除与当前账号的绑定",
            icon = Icons.Outlined.Delete,
            enabled = !online && !ui.busy,
            danger = true,
        ) { onBeginAction(DeviceManageAction.REMOVE) },
    )
    val requesters = remember(device.id) { List(actions.size) { FocusRequester() } }
    // Disabled rows are not focus targets; link the ring between the enabled ones so
    // Down skips "文件传输（离线不可用）" and "删除设备（在线不可用）" instead of getting stuck.
    val enabled = actions.indices.filter { actions[it].enabled }
    val initial = enabled.firstOrNull() ?: 0
    RequestFocusOnAppear(requesters[initial])

    Text(device.name, style = LumaType.titleM, color = LumaColors.Text)
    Text(
        buildString {
            append(if (online) "在线" else "离线")
            append(" · ").append(device.os)
            append(if (device.shared) " · 他人共享" else " · 我的设备")
        },
        style = LumaType.micro,
        color = LumaColors.Tertiary,
    )
    Spacer(Modifier.height(10.dp))
    actions.forEachIndexed { index, item ->
        val position = enabled.indexOf(index)
        val upIndex = if (position <= 0) enabled.lastOrNull() ?: index else enabled[position - 1]
        val downIndex = if (position < 0 || position == enabled.lastIndex) {
            enabled.firstOrNull() ?: index
        } else {
            enabled[position + 1]
        }
        ManageActionRow(
            item = item,
            focusRequester = if (item.enabled) requesters[index] else null,
            upFocus = if (item.enabled) requesters[upIndex] else null,
            downFocus = if (item.enabled) requesters[downIndex] else null,
        )
    }
    AnimatedVisibility(
        visible = ui.error != null,
        enter = fadeIn(tween(LumaMotion.ValueIn)),
        exit = fadeOut(tween(LumaMotion.ValueOut)),
    ) {
        Text(
            ui.error.orEmpty(),
            style = LumaType.micro,
            color = LumaColors.Error,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    AnimatedVisibility(
        visible = ui.notice != null,
        enter = fadeIn(tween(LumaMotion.ValueIn)),
        exit = fadeOut(tween(LumaMotion.ValueOut)),
    ) {
        Text(
            ui.notice.orEmpty(),
            style = LumaType.micro,
            color = LumaColors.Accent,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Spacer(Modifier.height(6.dp))
    Text("B 关闭", style = LumaType.micro, color = LumaColors.Tertiary)
}

@Composable
private fun ManageActionRow(
    item: ManageActionItem,
    focusRequester: FocusRequester?,
    upFocus: FocusRequester?,
    downFocus: FocusRequester?,
) {
    LumaFocusable(
        onClick = item.onClick,
        enabled = item.enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(vertical = 2.dp),
        cornerRadius = 8.dp,
        focusRequester = focusRequester,
        outerRing = true,
        extraFocusProperties = {
            if (upFocus != null) up = upFocus
            if (downFocus != null) down = downFocus
            if (focusRequester != null) {
                left = focusRequester
                right = focusRequester
            }
        },
    ) { focused ->
        Row(
            Modifier
                .fillMaxSize()
                .clip(LumaShapes.control)
                .background(if (focused) LumaColors.Surface3 else LumaColors.Surface1)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                item.icon,
                contentDescription = null,
                tint = when {
                    !item.enabled -> LumaColors.Disabled
                    item.danger -> LumaColors.Error
                    else -> LumaColors.Accent
                },
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = LumaType.bodyM,
                    color = when {
                        !item.enabled -> LumaColors.Disabled
                        item.danger -> LumaColors.Error
                        else -> LumaColors.Text
                    },
                    maxLines = 1,
                )
                Text(
                    item.detail,
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.tag != null) {
                Spacer(Modifier.width(6.dp))
                DuoChip(item.tag, LumaColors.Tertiary)
            }
        }
    }
}

@Composable
private fun RenamePanel(
    device: DemoDevice,
    ui: DeviceManageUiState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    var fieldFocused by remember { androidx.compose.runtime.mutableStateOf(false) }
    val valid = ui.draftName.trim().isNotEmpty() && ui.draftName.length <= 40

    RequestFocusOnAppear(fieldFocus, keyboard = keyboard)
    DisposableEffect(Unit) { onDispose { keyboard?.hide() } }

    Text("改名", style = LumaType.titleM, color = LumaColors.Text)
    Spacer(Modifier.height(2.dp))
    Text(device.name, style = LumaType.micro, color = LumaColors.Tertiary)
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().duoFocusRing(fieldFocused, 10.dp, outer = true)) {
    OutlinedTextField(
        value = ui.draftName,
        onValueChange = ui::updateDraftName,
        singleLine = true,
        label = { Text("设备名称（1–40 字）") },
        textStyle = LumaType.bodyM,
        shape = RoundedCornerShape(10.dp),
        colors = manageFieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (valid && !ui.busy) onConfirm() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(fieldFocus)
            .onFocusChanged { fieldFocused = it.isFocused }
            .focusProperties { down = cancelFocus },
    )
    }
    if (ui.error != null) {
        Spacer(Modifier.height(6.dp))
        Text(ui.error.orEmpty(), style = LumaType.micro, color = LumaColors.Error)
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DuoTextButton(
            "取消",
            onClick = onCancel,
            enabled = !ui.busy,
            focusRequester = cancelFocus,
            extraFocusProperties = { right = saveFocus },
            modifier = Modifier.weight(1f),
        )
        DuoTextButton(
            "保存",
            onClick = onConfirm,
            enabled = valid && !ui.busy,
            accent = true,
            focusRequester = saveFocus,
            extraFocusProperties = { left = cancelFocus },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ConfirmPanel(
    device: DemoDevice,
    ui: DeviceManageUiState,
    action: DeviceManageAction,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    RequestFocusOnAppear(cancelFocus)

    val remove = action == DeviceManageAction.REMOVE
    val shutdown = action == DeviceManageAction.SHUTDOWN
    Text(
        when {
            remove -> "删除设备？"
            shutdown -> "关闭电脑？"
            else -> "重启电脑？"
        },
        style = LumaType.titleM,
        color = LumaColors.Text,
    )
    Spacer(Modifier.height(2.dp))
    Text(device.name, style = LumaType.micro, color = LumaColors.Tertiary)
    Spacer(Modifier.height(8.dp))
    Text(
        if (remove) {
            if (device.shared) {
                "将从当前账号的共享设备列表删除，不会影响设备本身。"
            } else {
                "将解除该设备与当前账号的绑定。设备离线时才可删除。"
            }
        } else if (shutdown) {
            "将向这台在线设备发送关机请求。未保存的工作可能丢失。"
        } else {
            "将向这台在线设备发送重启请求。未保存的工作可能丢失。"
        },
        style = LumaType.caption,
        color = LumaColors.Warning,
    )
    if (ui.error != null) {
        Spacer(Modifier.height(6.dp))
        Text(ui.error.orEmpty(), style = LumaType.micro, color = LumaColors.Error)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DuoTextButton(
            "取消",
            onClick = onCancel,
            enabled = !ui.busy,
            focusRequester = cancelFocus,
            extraFocusProperties = { right = confirmFocus },
            modifier = Modifier.weight(1f),
        )
        DuoTextButton(
            when {
                remove -> "确认删除"
                shutdown -> "确认关机"
                else -> "确认重启"
            },
            onClick = onConfirm,
            enabled = !ui.busy,
            danger = true,
            focusRequester = confirmFocus,
            extraFocusProperties = { left = cancelFocus },
            modifier = Modifier.weight(1f),
        )
    }
    if (ui.busy) {
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = LumaColors.Accent,
            strokeWidth = 2.dp,
        )
    }
}

/** Claims focus on the first frame, then retries once in case the window was still settling. */
@Composable
private fun RequestFocusOnAppear(
    requester: FocusRequester,
    keyboard: androidx.compose.ui.platform.SoftwareKeyboardController? = null,
) {
    val view = LocalView.current
    LaunchedEffect(requester) {
        withFrameNanos { }
        runCatching { view.requestFocus() }
        runCatching { requester.requestFocus() }
        keyboard?.show()
        delay(80)
        runCatching { requester.requestFocus() }
    }
}

@Composable
private fun manageFieldColors() = OutlinedTextFieldDefaults.colors(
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
