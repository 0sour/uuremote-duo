package com.sour.duoremote.ui.streaming

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaType

private val ScreenRotationValues = listOf("auto", "0", "90", "180", "270")
private val ScreenRotationLabels = listOf("自动（不旋转）", "0° 原方向", "90° 顺时针", "180° 上下翻转", "270° 顺时针")

/** Dedicated remote-screen picker opened from the first-level local menu. */
@Composable
fun ScreenPanel(
    settings: DuoSettings,
    member: MemberState,
    session: SessionController,
    onUpdateSettings: (DuoSettings) -> Unit,
    onClose: () -> Unit,
    say: (String) -> Unit,
) {
    val superActive = session.superScreenActive
    val switching = session.screenSwitching
    val switchError = session.screenSwitchError
    val virtualPending = session.virtualDisplayPending
    val virtualError = session.virtualDisplayError
    val screens = session.remoteScreens.filterNot { it.isSuper }
    val virtualCount = screens.count { it.screenType == 1 }
    val physicalCount = screens.count { it.screenType == 0 }
    val canCreateVirtual = !superActive && !switching && !virtualPending && !settings.viewOnly &&
        member.allowsVirtualScreen() && virtualCount < 3 && physicalCount + virtualCount < 5
    val currentId = session.currentRemoteScreenId
    val orientationIndex = ScreenRotationValues
        .indexOf(settings.screenOrientation)
        .let { if (it < 0) 0 else it }
    var picker by remember { mutableStateOf<PickerRequest?>(null) }

    Column(
        Modifier
            .widthIn(max = 240.dp)
            .fillMaxWidth()
            .fillMaxHeight()
            .shadow(18.dp, RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
            .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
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
                    "屏幕",
                    style = LumaType.titleL.copy(fontSize = 21.sp, lineHeight = 25.sp),
                    color = LumaColors.Text,
                )
                Text(
                    "切换屏幕 · 显示方向",
                    style = LumaType.micro.copy(fontSize = 10.sp, letterSpacing = 0.3.sp),
                    color = LumaColors.Tertiary,
                    modifier = Modifier.padding(top = 3.dp),
                    maxLines = 1,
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

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (superActive) {
                Text(
                    "超级屏使用中，请先在「超级屏」关闭后再切换屏幕。",
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = LumaColors.Warning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LumaColors.Warning.copy(alpha = 0.10f))
                        .border(1.dp, LumaColors.Warning.copy(alpha = 0.32f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                )
            }

            ScreenSectionLabel("选择串流屏幕")
            if (screens.isEmpty()) {
                Text(
                    "正在等待远端屏幕列表…",
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = LumaColors.Tertiary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LumaColors.Surface2)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 9.dp),
                )
            } else {
                screens.forEachIndexed { index, screen ->
                    val current = screen.id == currentId
                    val name = screen.displayName.ifBlank { "屏幕 ${index + 1}" }
                    val meta = buildString {
                        append(if (screen.isPrimary) "主屏" else "副屏")
                        if (screen.width > 0 && screen.height > 0) {
                            append(" · ${screen.width}×${screen.height}")
                        }
                        if (screen.screenType == 1) append(" · 虚拟屏")
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (current) LumaColors.Accent.copy(alpha = 0.12f)
                                else LumaColors.Surface2,
                            )
                            .border(
                                1.dp,
                                if (current) LumaColors.Accent.copy(alpha = 0.38f) else LumaColors.Outline,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable(
                                enabled = !switching && !virtualPending,
                                onClick = feedbackAction {
                                    if (settings.viewOnly) {
                                        say("仅观看模式下不能切换屏幕")
                                    } else if (!member.allowsScreenSwitch()) {
                                        say("多屏切换属于 VIP/SVIP 权益")
                                    } else if (session.superScreenActive) {
                                        say("请先退出超级屏再切换屏幕")
                                    } else if (
                                        session.selectRemoteScreen(
                                            screenId = screen.id,
                                            quality = settings.quality,
                                            bitrateMbps = settings.bitrateMbps,
                                            fps = settings.fps,
                                        )
                                    ) {
                                        if (settings.videoScale != "fit") {
                                            onUpdateSettings(settings.copy(videoScale = "fit"))
                                        }
                                        say("正在切换到 $name…")
                                    } else {
                                        say(session.screenSwitchError ?: "切换屏幕失败")
                                    }
                                },
                            )
                            .padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(LumaColors.Surface1),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Monitor,
                                contentDescription = null,
                                tint = if (current) LumaColors.Accent else LumaColors.Secondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                name,
                                style = LumaType.bodyM.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (current) LumaColors.Accent else LumaColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                meta,
                                style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                                color = LumaColors.Tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (screen.screenType == 1) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(LumaColors.Error.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        LumaColors.Error.copy(alpha = 0.32f),
                                        RoundedCornerShape(4.dp),
                                    )
                                    .clickable(
                                        enabled = !superActive && !switching && !virtualPending && !settings.viewOnly,
                                        onClick = feedbackAction {
                                            if (session.removeVirtualDisplay(screen.id)) {
                                                say("正在删除虚拟屏…")
                                            } else {
                                                say(session.virtualDisplayError ?: "删除虚拟屏失败")
                                            }
                                        },
                                    )
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("删除", fontSize = 9.sp, color = LumaColors.Error)
                            }
                        }
                        if (current) {
                            Text(
                                "当前",
                                style = LumaType.micro.copy(fontSize = 9.sp),
                                color = LumaColors.Accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(LumaColors.Accent.copy(alpha = 0.12f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface2)
                    .border(
                        1.dp,
                        if (canCreateVirtual) LumaColors.Accent.copy(alpha = 0.38f) else LumaColors.Outline,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable(
                        enabled = canCreateVirtual,
                        onClick = feedbackAction {
                            if (settings.viewOnly) {
                                say("仅观看模式下不能创建虚拟屏")
                            } else if (!member.allowsVirtualScreen()) {
                                say("虚拟屏属于 VIP/SVIP 权益")
                            } else if (session.createVirtualDisplay(width = 1920, height = 1080)) {
                                say("正在创建虚拟屏…")
                            } else {
                                say(session.virtualDisplayError ?: "创建虚拟屏失败")
                            }
                        },
                    )
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(LumaColors.Surface1),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "＋",
                        fontSize = 16.sp,
                        color = if (canCreateVirtual) LumaColors.Accent else LumaColors.Tertiary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "新建虚拟屏",
                        style = LumaType.bodyM.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
                        color = if (canCreateVirtual) LumaColors.Text else LumaColors.Tertiary,
                    )
                    Text(
                        when {
                            settings.viewOnly -> "仅观看模式下不可用"
                            !member.allowsVirtualScreen() -> "虚拟屏属于 VIP/SVIP 权益"
                            superActive -> "请先退出超级屏"
                            virtualCount >= 3 -> "虚拟屏已达上限 3 / 3"
                            physicalCount + virtualCount >= 5 -> "屏幕总数已达上限 5"
                            else -> "1920×1080 · 当前 $virtualCount / 3"
                        },
                        style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                        color = LumaColors.Tertiary,
                    )
                }
            }
            if (virtualPending) {
                Text(
                    "正在创建/删除虚拟屏…",
                    style = LumaType.micro.copy(fontSize = 10.sp),
                    color = LumaColors.Accent,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            if (virtualError != null && !virtualPending) {
                Text(
                    virtualError,
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                    color = LumaColors.Error,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            if (switching) {
                Text(
                    "正在切换屏幕…",
                    style = LumaType.micro.copy(fontSize = 10.sp),
                    color = LumaColors.Accent,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            if (switchError != null && !switching) {
                Text(
                    switchError,
                    style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                    color = LumaColors.Error,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }

            if (session.videoTrackCount > 1) {
                ScreenSectionLabel("视频轨道")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(session.videoTrackCount) { index ->
                        val currentTrack = index == session.activeVideoTrackIndex
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (currentTrack) LumaColors.Accent.copy(alpha = 0.12f)
                                    else LumaColors.Surface2,
                                )
                                .border(
                                    1.dp,
                                    if (currentTrack) LumaColors.Accent.copy(alpha = 0.38f)
                                    else LumaColors.Outline,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable(
                                    enabled = !switching && !virtualPending,
                                    onClick = feedbackAction {
                                        if (session.selectVideoTrack(index)) {
                                            say("正在切换到视频轨道 ${index + 1}…")
                                        } else {
                                            say(session.videoTrackError ?: "切换视频轨道失败")
                                        }
                                    },
                                )
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "视频轨道 ${index + 1}",
                                style = LumaType.bodyM.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (currentTrack) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (currentTrack) LumaColors.Accent else LumaColors.Text,
                                modifier = Modifier.weight(1f),
                            )
                            if (currentTrack) {
                                Text(
                                    "当前",
                                    style = LumaType.micro.copy(fontSize = 9.sp),
                                    color = LumaColors.Accent,
                                )
                            }
                        }
                    }
                    if (session.videoTrackError != null) {
                        Text(
                            session.videoTrackError.orEmpty(),
                            style = LumaType.micro.copy(fontSize = 10.sp),
                            color = LumaColors.Error,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }

            ScreenSectionLabel("显示方向（本地旋转）")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                    .clickable(
                        onClick = feedbackAction {
                            picker = PickerRequest(
                                title = "显示方向",
                                options = ScreenRotationLabels,
                                selected = orientationIndex,
                            ) { index ->
                                val value = ScreenRotationValues.getOrElse(index) { "auto" }
                                val label = ScreenRotationLabels.getOrElse(index) { "自动（不旋转）" }
                                onUpdateSettings(
                                    settings.copy(
                                        screenOrientation = value,
                                        videoScale = "fit",
                                    ),
                                )
                                say("显示方向：$label（画面缩放已设为适应）")
                                picker = null
                            }
                        },
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        ScreenRotationLabels[orientationIndex],
                        style = LumaType.bodyM.copy(fontSize = 12.sp, lineHeight = 15.sp),
                        color = LumaColors.Text,
                        maxLines = 1,
                    )
                    Text(
                        "副屏倒置/方向不对时选择 180° 等角度校正",
                        style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                        color = LumaColors.Tertiary,
                    )
                }
                Text("›", fontSize = 18.sp, color = LumaColors.Secondary)
            }

            Text(
                "切换屏幕会短暂中断画面，并自动恢复完整桌面。副屏画面上下颠倒或旋转时，用「显示方向」做本地旋转校正；旋转/切屏会自动把画面缩放设为适应。",
                style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 13.sp),
                color = LumaColors.Tertiary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 8.dp),
            )
        }

        Text(
            "点空白处或返回键关闭",
            style = LumaType.micro.copy(fontSize = 10.sp),
            color = LumaColors.Tertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }

    picker?.let { request ->
        ValuePickerDialog(
            request = request,
            onDismiss = { picker = null },
        )
    }
}

@Composable
private fun ScreenSectionLabel(text: String) {
    Text(
        text,
        style = LumaType.micro.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
        color = LumaColors.Tertiary,
        modifier = Modifier.padding(start = 2.dp, top = 4.dp),
    )
}
