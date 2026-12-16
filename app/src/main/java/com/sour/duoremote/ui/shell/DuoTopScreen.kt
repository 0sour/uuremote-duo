// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.R
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.ui.home.DemoDevice
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType

/**
 * Read-only top display. It never owns a focus tree: the bottom shell is the only
 * interactive surface. The visuals follow LumaDuo's brand/context page so the two
 * dual-screen projects share a grammar.
 */
@Composable
fun DuoTopScreen(
    destination: DuoDestination,
    device: DemoDevice?,
    deviceCount: Int,
    onlineCount: Int,
    accountName: String,
    member: MemberState,
    preferenceSummary: String,
    settingsTop: DuoSettingsTop?,
    sessionStatus: String?,
    version: String,
    updateVersion: String? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(LumaColors.StageBg),
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(LumaColors.Accent.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(size.width * 0.76f, size.height * 0.46f),
                    radius = size.minDimension * 0.55f,
                ),
                radius = size.minDimension * 0.55f,
                center = Offset(size.width * 0.76f, size.height * 0.46f),
            )
            drawCircle(
                color = LumaColors.Signal.copy(alpha = 0.05f),
                radius = size.minDimension * 0.34f,
                center = Offset(size.width * 0.12f, size.height * 0.9f),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 44.dp, vertical = 30.dp),
        ) {
            TopBrandLine(destination)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopCopy(
                    destination = destination,
                    device = device,
                    deviceCount = deviceCount,
                    onlineCount = onlineCount,
                    accountName = accountName,
                    member = member,
                    preferenceSummary = preferenceSummary,
                    settingsTop = settingsTop,
                    sessionStatus = sessionStatus,
                    version = version,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(28.dp))
                TopVisual(
                    destination = destination,
                    device = device,
                    accountName = accountName,
                    member = member,
                    modifier = Modifier.width(300.dp).height(230.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "上屏只读 · 下屏操作",
                    style = LumaType.caption,
                    color = LumaColors.Tertiary,
                )
                Spacer(Modifier.weight(1f))
                if (!updateVersion.isNullOrBlank()) {
                    Text(
                        text = "发现新版本 v$updateVersion",
                        style = LumaType.micro,
                        color = LumaColors.Accent,
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    text = version,
                    style = LumaType.micro,
                    color = LumaColors.Disabled,
                )
            }
        }
    }
}

private val TopTitleStyle = TextStyle(
    fontSize = 34.sp,
    lineHeight = 42.sp,
    fontWeight = FontWeight.SemiBold,
)

private val TopEyebrowStyle = TextStyle(
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 2.sp,
    fontWeight = FontWeight.Medium,
)

@Composable
private fun TopBrandLine(destination: DuoDestination) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.ic_brand_icon),
            contentDescription = "DuoRemote",
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "DuoRemote",
            style = LumaType.label.copy(fontWeight = FontWeight.Bold),
            color = LumaColors.Text,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "· ${destination.label}",
            style = LumaType.micro,
            color = LumaColors.Tertiary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "READ ONLY",
            style = TopEyebrowStyle,
            color = LumaColors.Accent.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun TopCopy(
    destination: DuoDestination,
    device: DemoDevice?,
    deviceCount: Int,
    onlineCount: Int,
    accountName: String,
    member: MemberState,
    preferenceSummary: String,
    settingsTop: DuoSettingsTop?,
    sessionStatus: String?,
    version: String,
    modifier: Modifier = Modifier,
) {
    val eyebrow: String
    val title: String
    val subtitle: String
    val tags: List<Pair<String, Color>>
    val hint: String?
    val rows: List<String>
    when (destination) {
        DuoDestination.DEVICES -> {
            eyebrow = if (device != null) "当前设备" else "还没有设备"
            title = device?.name ?: "先添加一台电脑"
            subtitle = if (device != null) {
                buildString {
                    append(if (device.online) "在线" else "离线")
                    if (device.os.isNotBlank() && device.os != "—") {
                        append(" · ")
                        append(device.os)
                    }
                    if (device.lastSeen.isNotBlank() && device.lastSeen != "—") {
                        append(" · ")
                        append(device.lastSeen)
                    }
                }
            } else {
                "在电脑上打开 UU 远程并登录，下屏刷新设备列表。"
            }
            tags = buildList {
                if (device != null) {
                    add((if (device.online) "在线" else "离线") to (if (device.online) LumaColors.Success else LumaColors.Disabled))
                    if (device.shared) add("共享设备" to LumaColors.Signal)
                    if (member.known) {
                        add(
                            member.label to if (member.isVip) LumaColors.Vip else LumaColors.Accent,
                        )
                    }
                } else if (deviceCount > 0) {
                    add("$onlineCount / $deviceCount 在线" to LumaColors.Signal)
                }
            }
            hint = "在下屏选择或连接 · 上屏不接收输入"
            rows = listOf("连接偏好 · $preferenceSummary")
        }

        DuoDestination.ACCOUNT -> {
            eyebrow = "当前账号"
            title = accountName
            subtitle = if (member.known) {
                "${member.label} · $onlineCount 台在线 · 共 $deviceCount 台"
            } else {
                "会员状态读取中 · $onlineCount 台在线 · 共 $deviceCount 台"
            }
            tags = buildList {
                if (member.known) {
                    add(member.label to if (member.isVip) LumaColors.Vip else LumaColors.Accent)
                }
                add("本机加密" to LumaColors.Signal)
            }
            hint = null
            rows = buildList {
                if (member.known) add("帧率上限 · ${member.maxFps} FPS")
                add("版本 · $version")
                add("签名材料 · 已保存")
            }
        }

        DuoDestination.SETTINGS -> {
            eyebrow = "设置分类"
            title = settingsTop?.label ?: "设置"
            subtitle = settingsTop?.description ?: "在下屏调整"
            tags = if (member.known) {
                listOf(member.label to if (member.isVip) LumaColors.Vip else LumaColors.Accent)
            } else {
                emptyList()
            }
            hint = null
            rows = settingsTop?.rows ?: emptyList()
        }

        DuoDestination.FILES -> {
            eyebrow = "文件传输"
            title = "远程文件"
            subtitle = sessionStatus ?: "连接设备后可浏览主机文件"
            tags = buildList {
                add(if (sessionStatus != null) "会话内" to LumaColors.Accent else "需要连接" to LumaColors.Disabled)
            }
            hint = "在下屏打开文件页 · 上屏只读"
            rows = emptyList()
        }
    }

    Column(modifier) {
        Text(eyebrow, style = TopEyebrowStyle, color = LumaColors.Accent)
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = TopTitleStyle,
            color = LumaColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = LumaType.bodyL,
            color = LumaColors.Secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { (label, tone) -> DuoChip(label, tone) }
            }
        }
        if (rows.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.take(5).forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(LumaColors.Accent.copy(alpha = 0.7f)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            row,
                            style = LumaType.caption,
                            color = LumaColors.Secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else if (hint != null) {
            Spacer(Modifier.height(14.dp))
            Text(hint, style = LumaType.micro, color = LumaColors.Tertiary)
        }
    }
}

@Composable
private fun TopVisual(
    destination: DuoDestination,
    device: DemoDevice?,
    accountName: String,
    member: MemberState,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when (destination) {
            DuoDestination.DEVICES -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(LumaColors.Surface1)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.Monitor,
                            contentDescription = null,
                            tint = if (device?.online == true) LumaColors.Accent else LumaColors.Disabled,
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (device?.online == true) "ONLINE" else "OFFLINE",
                            style = LumaType.micro.copy(letterSpacing = 1.5.sp),
                            color = if (device?.online == true) LumaColors.Success else LumaColors.Disabled,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .width(90.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(LumaColors.Surface3),
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .width(150.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(LumaColors.Surface2),
                )
            }

            DuoDestination.ACCOUNT -> {
                val tone = if (member.isVip) LumaColors.Vip else LumaColors.Accent
                Box(
                    Modifier
                        .size(190.dp)
                        .clip(CircleShape)
                        .background(tone.copy(alpha = 0.08f))
                        .border(1.dp, tone.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = accountInitial(accountName),
                        fontSize = 76.sp,
                        fontWeight = FontWeight.Bold,
                        color = tone,
                    )
                }
            }

            DuoDestination.SETTINGS -> Box(
                Modifier
                    .size(190.dp)
                    .clip(CircleShape)
                    .background(LumaColors.Accent.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = LumaColors.Accent.copy(alpha = 0.7f),
                    modifier = Modifier.size(88.dp),
                )
            }

            DuoDestination.FILES -> Box(
                Modifier
                    .size(190.dp)
                    .clip(CircleShape)
                    .background(LumaColors.Signal.copy(alpha = 0.07f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = LumaColors.Signal.copy(alpha = 0.75f),
                    modifier = Modifier.size(88.dp),
                )
            }
        }
    }
}
