// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.data.MemberTier
import com.sour.duoremote.data.MemberTrialStatus
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaFocusable
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Masked phone accounts start with a digit; use the account glyph instead. */
fun accountInitial(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty() || '*' in trimmed) return "账"
    return trimmed.take(1).uppercase(Locale.getDefault())
}

/**
 * Account + membership page. Three regions like the device page: plan card with the
 * primary actions on the left, account facts on the right, refresh in the app bar.
 */
@Composable
fun DuoAccountPage(
    accountName: String,
    member: MemberState,
    deviceCount: Int,
    onlineCount: Int,
    version: String,
    status: String?,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
    entryFocus: FocusRequester? = null,
    refreshFocus: FocusRequester? = null,
    actionFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    var confirmLogout by remember { mutableStateOf(false) }
    val fallbackLeft = remember { FocusRequester() }
    val leftFocus = entryFocus ?: fallbackLeft
    val fallbackRight = remember { FocusRequester() }
    val rightTopFocus = actionFocus ?: fallbackRight
    val refreshButtonFocus = remember { FocusRequester() }
    val logoutButtonFocus = remember { FocusRequester() }
    // Left from the facts panel returns to whichever left-hand button was used last.
    var lastLeftIndex by remember { mutableIntStateOf(0) }
    val rightPanelLeftFocus = when (lastLeftIndex) {
        1 -> refreshButtonFocus
        2 -> logoutButtonFocus
        else -> leftFocus
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                    if (confirmLogout) {
                        confirmLogout = false
                    } else {
                        onBack()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        val wide = maxWidth >= 560.dp
        if (wide) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlanCard(
                    accountName = accountName,
                    member = member,
                    onOpenMembership = {
                        uriHandler.openUri("https://uuyc.163.com/membership/")
                    },
                    onRefresh = onRefresh,
                    onLogout = { confirmLogout = true },
                    focusRequester = leftFocus,
                    refreshFocus = refreshButtonFocus,
                    logoutFocus = logoutButtonFocus,
                    onLeftFocused = { lastLeftIndex = it },
                    rightFocus = rightTopFocus,
                    upFocus = refreshFocus,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
                AccountFacts(
                    member = member,
                    deviceCount = deviceCount,
                    onlineCount = onlineCount,
                    version = version,
                    status = status,
                    onOpenMembership = {
                        uriHandler.openUri("https://uuyc.163.com/membership/")
                    },
                    linkFocus = rightTopFocus,
                    leftFocus = rightPanelLeftFocus,
                    upFocus = refreshFocus,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlanCard(
                    accountName = accountName,
                    member = member,
                    onOpenMembership = {
                        uriHandler.openUri("https://uuyc.163.com/membership/")
                    },
                    onRefresh = onRefresh,
                    onLogout = { confirmLogout = true },
                    fillHeight = false,
                    focusRequester = leftFocus,
                    refreshFocus = refreshButtonFocus,
                    logoutFocus = logoutButtonFocus,
                    onLeftFocused = { lastLeftIndex = it },
                    rightFocus = rightTopFocus,
                    upFocus = refreshFocus,
                    modifier = Modifier.fillMaxWidth(),
                )
                AccountFacts(
                    member = member,
                    deviceCount = deviceCount,
                    onlineCount = onlineCount,
                    version = version,
                    status = status,
                    onOpenMembership = {
                        uriHandler.openUri("https://uuyc.163.com/membership/")
                    },
                    fillHeight = false,
                    linkFocus = rightTopFocus,
                    leftFocus = rightPanelLeftFocus,
                    upFocus = refreshFocus,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (confirmLogout) {
        val cancelFocus = rememberOverlayInitialFocus()
        DuoOverlay(onDismiss = { confirmLogout = false }) {
            Column(
                Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonB) {
                        confirmLogout = false
                        true
                    } else {
                        false
                    }
                },
            ) {
                DuoConfirmPanel(
                    title = "退出登录？",
                    body = "只清除本机 token，签名材料和画质设置保留。",
                    confirmLabel = "退出",
                    cancelFocus = cancelFocus,
                    onCancel = { confirmLogout = false },
                    onConfirm = {
                        confirmLogout = false
                        onLogout()
                    },
                )
            }
        }
    }
}

@Composable
private fun PlanCard(
    accountName: String,
    member: MemberState,
    onOpenMembership: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    fillHeight: Boolean = true,
    focusRequester: FocusRequester? = null,
    refreshFocus: FocusRequester? = null,
    logoutFocus: FocusRequester? = null,
    onLeftFocused: (Int) -> Unit = {},
    rightFocus: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val tone = if (member.isVip) LumaColors.Vip else LumaColors.Accent
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tone.copy(alpha = 0.14f))
                    .border(1.dp, tone.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    accountInitial(accountName),
                    style = LumaType.titleM.copy(fontWeight = FontWeight.Bold),
                    color = tone,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    accountName,
                    style = LumaType.titleM,
                    color = LumaColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "UU 远程 · 非官方客户端",
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                )
            }
            if (member.known) {
                DuoChip(member.label, tone)
            } else {
                DuoChip("状态未知", LumaColors.Tertiary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            when {
                !member.known -> "会员状态读取失败"
                member.tier == MemberTier.SVIP -> "全球远控 + 高级远控权益"
                member.tier == MemberTier.VIP -> "高级画质、帧率与多通道"
                member.trial == MemberTrialStatus.ACTIVE -> "试用 VIP 生效中"
                else -> "基础远控免费，不排队、不限时长"
            },
            style = LumaType.bodyM,
            color = LumaColors.Text,
        )
        member.expiresAt?.takeIf { it > 0 }?.let { expires ->
            Text(
                "到期时间 · ${formatExpiry(expires)}",
                style = LumaType.micro,
                color = LumaColors.Tertiary,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        member.additionalDesc?.takeIf { detail ->
            val expires = member.expiresAt?.takeIf { it > 0 }
            expires == null || !expiryRepeatedIn(detail, expires)
        }?.let { detail ->
            Text(
                detail,
                style = LumaType.micro,
                color = LumaColors.Secondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "当前权益",
            style = LumaType.label,
            color = LumaColors.Text,
        )
        Spacer(Modifier.height(5.dp))
        benefitLines(member).forEach { line ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(tone.copy(alpha = 0.8f)),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    line,
                    style = LumaType.caption,
                    color = LumaColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(if (fillHeight) Modifier.weight(1f) else Modifier.height(12.dp))
        DuoTextButton(
            text = if (member.isVip) "查看 / 续费会员" else "查看会员权益",
            onClick = onOpenMembership,
            accent = !member.isVip,
            modifier = Modifier.fillMaxWidth(),
            focusRequester = focusRequester,
            onFocused = { if (it) onLeftFocused(0) },
            extraFocusProperties = {
                if (rightFocus != null) right = rightFocus
                if (upFocus != null) up = upFocus
            },
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DuoTextButton(
                "刷新账号",
                onClick = onRefresh,
                modifier = Modifier.weight(1f),
                focusRequester = refreshFocus,
                onFocused = { if (it) onLeftFocused(1) },
                extraFocusProperties = { if (logoutFocus != null) right = logoutFocus },
            )
            DuoTextButton(
                "退出登录",
                onClick = onLogout,
                danger = true,
                modifier = Modifier.weight(1f),
                focusRequester = logoutFocus,
                onFocused = { if (it) onLeftFocused(2) },
                extraFocusProperties = {
                    if (refreshFocus != null) left = refreshFocus
                    if (rightFocus != null) right = rightFocus
                },
            )
        }
    }
}

@Composable
private fun AccountFacts(
    member: MemberState,
    deviceCount: Int,
    onlineCount: Int,
    version: String,
    status: String?,
    onOpenMembership: () -> Unit,
    fillHeight: Boolean = true,
    linkFocus: FocusRequester? = null,
    leftFocus: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(LumaShapes.card)
            .background(LumaColors.Surface1)
            .padding(12.dp),
    ) {
        DuoSectionHeader("账号概览", "本机加密保存")
        Spacer(Modifier.height(8.dp))
        FactRow("在线设备", "$onlineCount 台")
        FactRow("设备总数", "$deviceCount 台")
        FactRow("会员等级", if (member.known) member.label else "读取失败")
        FactRow("帧率上限", if (member.known) "${member.maxFps} FPS" else "—")
        FactRow("版本", version)
        FactRow("签名材料", "已保存")
        if (status != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                status,
                style = LumaType.micro,
                color = LumaColors.Accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(LumaShapes.control)
                .background(LumaColors.Surface2)
                .padding(10.dp),
        ) {
            Column {
                Text(
                    "会员说明",
                    style = LumaType.label,
                    color = LumaColors.Text,
                )
                Text(
                    "免费版为高清、30 帧、不限分辨率；VIP/SVIP 解锁原画、144 帧、500Mbps、HDR、多通道等。权益以 UU 远程官方页面为准。",
                    style = LumaType.micro,
                    color = LumaColors.Tertiary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                LumaFocusable(
                    onClick = onOpenMembership,
                    modifier = Modifier.height(34.dp),
                    cornerRadius = 8.dp,
                    focusRequester = linkFocus,
                    extraFocusProperties = {
                        if (leftFocus != null) left = leftFocus
                        if (upFocus != null) up = upFocus
                    },
                ) { focused ->
                    Row(
                        Modifier
                            .fillMaxSize()
                            .clip(LumaShapes.control)
                            .background(if (focused) LumaColors.Surface3 else Color.Transparent)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = LumaColors.Accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "打开官方会员页",
                            style = LumaType.caption,
                            color = LumaColors.Accent,
                        )
                    }
                }
            }
        }
        Spacer(if (fillHeight) Modifier.weight(1f) else Modifier.height(10.dp))
        Text(
            "账号信息仅保存在本机；日志不会记录 token 或会员附加信息。",
            style = LumaType.micro,
            color = LumaColors.Tertiary,
        )
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Text(
            label,
            style = LumaType.micro,
            color = LumaColors.Tertiary,
            modifier = Modifier.width(64.dp),
        )
        Text(
            value,
            style = LumaType.micro,
            color = LumaColors.Secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun benefitLines(member: MemberState): List<String> = when {
    member.tier == MemberTier.SVIP -> listOf(
        "全球远控节点",
        "144 帧 · 原画 · 500Mbps",
        "多通道 · 手动切换中转",
        "多屏 / 超级屏 / 虚拟屏",
        "500+ 按键映射 · 外接键鼠",
    )
    member.tier == MemberTier.VIP -> listOf(
        "144 帧 · 原画 · 500Mbps",
        "真彩模式 · HDR",
        "多通道 · 手动切换中转",
        "多屏 / 超级屏 / 虚拟屏",
        "500+ 按键映射 · 外接键鼠",
    )
    member.trial == MemberTrialStatus.ACTIVE -> listOf(
        "试用 VIP 生效中",
        "高级画质与帧率权益",
        "到期后回到免费版",
    )
    else -> listOf(
        "高清 · 30 帧 · 不限分辨率",
        "文件传输 / 基础远控",
        "小窗 / 观看模式",
        "基础手柄与组合键",
    )
}

private fun expiryMillis(value: Long): Long =
    if (value < 10_000_000_000L) value * 1000L else value

private fun formatExpiry(value: Long): String = runCatching {
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(expiryMillis(value)))
}.getOrDefault("—")

/** The server copy often repeats the expiry date; keep the structured line only. */
private fun expiryRepeatedIn(text: String, expiresAt: Long): Boolean {
    val match = Regex("""(\d{4})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})""").find(text) ?: return false
    val calendar = java.util.Calendar.getInstance().apply { timeInMillis = expiryMillis(expiresAt) }
    return match.groupValues[1].toIntOrNull() == calendar.get(java.util.Calendar.YEAR) &&
        match.groupValues[2].toIntOrNull() == calendar.get(java.util.Calendar.MONTH) + 1 &&
        match.groupValues[3].toIntOrNull() == calendar.get(java.util.Calendar.DAY_OF_MONTH)
}
