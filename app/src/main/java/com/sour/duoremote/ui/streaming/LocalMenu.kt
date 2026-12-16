package com.sour.duoremote.ui.streaming

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.ui.components.DuoPressable
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaType

/** Left-hand local menu drawer from the v2 design. Touch only; the gamepad stays on the host. */
@Composable
fun LocalMenuDrawer(
    deviceName: String,
    connected: Boolean,
    hostNotice: String? = null,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onFiles: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    onDisconnect: () -> Unit,
    superScreenActive: Boolean = false,
    superScreenPending: Boolean = false,
    onSuperScreen: (() -> Unit)? = null,
    onScreens: (() -> Unit)? = null,
) {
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
                        "本地菜单",
                        style = LumaType.titleL.copy(fontSize = 21.sp, lineHeight = 25.sp),
                        color = LumaColors.Text,
                    )
                    Text(
                        "$deviceName · ${if (connected) "已连接" else "连接中"}",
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
            if (!hostNotice.isNullOrBlank()) {
                Text(
                    hostNotice,
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                    color = LumaColors.Warning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(LumaColors.Warning.copy(alpha = 0.10f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MenuItem(
                    icon = Icons.Outlined.Settings,
                    title = "串流设置",
                    subtitle = "画面、手柄、输入与安全",
                    onClick = onSettings,
                )
                MenuItem(
                    icon = Icons.Outlined.Folder,
                    title = "文件传输",
                    subtitle = "打开远端文件页",
                    onClick = onFiles,
                )
                MenuItem(
                    icon = Icons.Outlined.Monitor,
                    title = "屏幕",
                    subtitle = "切换串流屏幕与显示方向",
                    onClick = { onScreens?.invoke() },
                )
                MenuItem(
                    icon = Icons.Outlined.DesktopWindows,
                    title = "超级屏",
                    subtitle = when {
                        superScreenPending -> "正在切换屏幕…"
                        superScreenActive -> "当前：超级屏 · 点击退出"
                        else -> "当前：物理屏 · 点击进入"
                    },
                    onClick = { onSuperScreen?.invoke() },
                )
                MenuItem(
                    icon = Icons.Outlined.ContentCopy,
                    title = "复制诊断",
                    subtitle = "复制当前会话诊断信息",
                    onClick = onCopyDiagnostics,
                )
                MenuItem(
                    icon = Icons.Outlined.PowerSettingsNew,
                    title = "断开串流",
                    subtitle = "回到设备页",
                    danger = true,
                    onClick = onDisconnect,
                )
            }
            Text(
                "点按选择 · 点空白处关闭",
                style = LumaType.micro.copy(fontSize = 10.sp),
                color = LumaColors.Tertiary,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    DuoPressable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(vertical = 1.dp),
        radius = 8.dp,
        pressScale = 0.985f,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(LumaColors.Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (danger) LumaColors.Error else LumaColors.Tertiary,
                modifier = Modifier.size(15.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = LumaType.bodyL.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
                color = if (danger) LumaColors.Error else LumaColors.Text,
                maxLines = 1,
            )
            Text(
                subtitle,
                style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                color = LumaColors.Tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            "›",
            style = LumaType.bodyL.copy(fontSize = 15.sp),
            color = LumaColors.Tertiary,
            maxLines = 1,
        )
    }
    }
}
