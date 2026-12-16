package com.sour.duoremote.ui.streaming

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DesktopWindows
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.data.MemberState
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaType

private val SuperResolutionValues = listOf("follow", "1920x1080", "2560x1440", "3840x2160")
private val SuperResolutionLabels = listOf("跟随当前屏", "1920×1080", "2560×1440", "3840×2160")
private val SuperScaleValues = listOf(100, 125, 150, 175, 200)

/**
 * Dedicated 超级屏 page opened from the in-stream local menu. The top row is the master
 * switch; rows below adjust the active super screen directly.
 */
@Composable
fun SuperScreenPanel(
    settings: DuoSettings,
    member: MemberState,
    session: SessionController,
    onUpdateSettings: (DuoSettings) -> Unit,
    onClose: () -> Unit,
    say: (String) -> Unit,
) {
    val active = session.superScreenActive
    val pending = session.superScreenPending
    val error = session.superScreenError
    val resIndex = SuperResolutionValues.indexOf(settings.superScreenResolution).let { if (it < 0) 0 else it }
    val scaleIndex = SuperScaleValues.indexOf(settings.superScreenScale).let { if (it < 0) 0 else it }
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
                    "超级屏",
                    style = LumaType.titleL.copy(fontSize = 21.sp, lineHeight = 25.sp),
                    color = LumaColors.Text,
                )
                Text(
                    "总开关 · 分辨率 · 缩放",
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(LumaColors.Surface2)
                    .border(
                        1.dp,
                        if (active) LumaColors.Accent.copy(alpha = 0.38f) else LumaColors.Outline,
                        RoundedCornerShape(9.dp),
                    )
                    .clickable(
                        onClick = feedbackAction {
                            if (settings.viewOnly) {
                                say("仅观看模式不能切换超级屏")
                                return@feedbackAction
                            }
                            if (!member.allowsSuperScreen()) {
                                say("超级屏属于 VIP/SVIP 权益")
                                return@feedbackAction
                            }
                            val want = !session.superScreenActive
                            val sent = session.requestSuperScreen(
                                enabled = want,
                                resolution = settings.superScreenResolution,
                                scalePercent = settings.superScreenScale,
                                quality = settings.quality,
                                bitrateMbps = settings.bitrateMbps,
                                fps = settings.fps,
                            )
                            if (sent) {
                                say(if (want) "正在进入超级屏…" else "正在退出超级屏…")
                            } else {
                                say(session.superScreenError ?: "请稍候再试")
                            }
                        },
                    )
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(LumaColors.Surface1),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.DesktopWindows,
                        contentDescription = null,
                        tint = if (active) LumaColors.Accent else LumaColors.Secondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "超级屏",
                        style = LumaType.bodyL.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
                        color = LumaColors.Text,
                    )
                    Text(
                        when {
                            pending -> "正在切换屏幕…"
                            active -> "已开启 · 点击退出并恢复物理屏"
                            error != null -> "当前：物理屏 · $error"
                            else -> "当前：物理屏 · 点击进入"
                        },
                        style = LumaType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                        color = if (active) LumaColors.Accent else LumaColors.Tertiary,
                    )
                }
                SuperSwitch(on = active)
            }

            SectionLabel("分辨率")
            PickerRow(
                value = SuperResolutionLabels[resIndex],
                enabled = !pending && !settings.viewOnly,
                onClick = {
                    if (settings.viewOnly) {
                        say("仅观看模式下不能调整超级屏")
                        return@PickerRow
                    }
                    if (!member.allowsSuperScreen()) {
                        say("超级屏属于 VIP/SVIP 权益")
                        return@PickerRow
                    }
                    picker = PickerRequest(
                        title = "超级屏分辨率",
                        options = SuperResolutionLabels,
                        selected = resIndex,
                    ) { index ->
                        if (settings.viewOnly) {
                            say("仅观看模式下不能调整超级屏")
                            picker = null
                            return@PickerRequest
                        }
                        if (!member.allowsSuperScreen()) {
                            say("超级屏属于 VIP/SVIP 权益")
                            picker = null
                            return@PickerRequest
                        }
                        val value = SuperResolutionValues.getOrElse(index) { "follow" }
                        val label = SuperResolutionLabels.getOrElse(index) { "跟随当前屏" }
                        onUpdateSettings(settings.copy(superScreenResolution = value))
                        if (session.superScreenActive) {
                            val sent = session.applySuperScreenDisplay(
                                resolution = value,
                                scalePercent = settings.superScreenScale,
                                quality = settings.quality,
                                bitrateMbps = settings.bitrateMbps,
                                fps = settings.fps,
                            )
                            say(if (sent) "正在调整超级屏分辨率…" else "调整失败：${session.superScreenError ?: "控制通道未就绪"}")
                        } else {
                            say("分辨率：$label（进入超级屏后生效）")
                        }
                        picker = null
                    }
                },
            )

            SectionLabel("缩放")
            SegmentedOptions(
                options = SuperScaleValues.map { "$it%" },
                selected = scaleIndex,
                enabled = !pending && !settings.viewOnly,
                onSelect = { index ->
                    if (settings.viewOnly) {
                        say("仅观看模式下不能调整超级屏")
                        return@SegmentedOptions
                    }
                    if (!member.allowsSuperScreen()) {
                        say("超级屏属于 VIP/SVIP 权益")
                        return@SegmentedOptions
                    }
                    val pct = SuperScaleValues.getOrElse(index) { 100 }
                    onUpdateSettings(settings.copy(superScreenScale = pct))
                    if (session.superScreenActive) {
                        val sent = session.applySuperScreenDisplay(
                            resolution = settings.superScreenResolution,
                            scalePercent = pct,
                            quality = settings.quality,
                            bitrateMbps = settings.bitrateMbps,
                            fps = settings.fps,
                        )
                        say(if (sent) "正在调整超级屏缩放…" else "调整失败：${session.superScreenError ?: "控制通道未就绪"}")
                    } else {
                        say("缩放：$pct%（进入超级屏后生效）")
                    }
                },
            )

            Text(
                "进入超级屏会关闭被控端物理屏，画面合并到一个窗口；退出后恢复。修改分辨率或缩放后会立即调整当前超级屏。",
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
private fun SectionLabel(text: String) {
    Text(
        text,
        style = LumaType.micro.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
        color = LumaColors.Tertiary,
        modifier = Modifier.padding(start = 2.dp, top = 4.dp),
    )
}

@Composable
private fun PickerRow(
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = feedbackAction(onClick))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                value,
                style = LumaType.bodyM.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = if (enabled) LumaColors.Text else LumaColors.Tertiary,
                maxLines = 1,
            )
            Text(
                "点击选择分辨率",
                style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                color = LumaColors.Tertiary,
            )
        }
        Text("›", fontSize = 18.sp, color = LumaColors.Secondary)
    }
}

@Composable
private fun SegmentedOptions(
    options: List<String>,
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(LumaColors.Surface2)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, option ->
            val on = index == selected
            val optionBg by animateColorAsState(
                targetValue = if (on) LumaColors.Accent.copy(alpha = 0.12f) else Color.Transparent,
                animationSpec = tween(LumaMotion.Select),
                label = "seg-bg",
            )
            val optionBorder by animateColorAsState(
                targetValue = if (on) LumaColors.Accent.copy(alpha = 0.38f) else Color.Transparent,
                animationSpec = tween(LumaMotion.Select),
                label = "seg-border",
            )
            val optionText by animateColorAsState(
                targetValue = if (on) LumaColors.Accent else LumaColors.Secondary,
                animationSpec = tween(LumaMotion.Select),
                label = "seg-text",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(optionBg)
                    .border(1.dp, optionBorder, RoundedCornerShape(6.dp))
                    .clickable(enabled = enabled, onClick = feedbackAction { onSelect(index) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = LumaType.bodyM.copy(fontSize = 11.sp),
                    color = optionText,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SuperSwitch(on: Boolean) {
    val track by animateColorAsState(
        targetValue = if (on) LumaColors.Accent else LumaColors.Surface3,
        animationSpec = tween(LumaMotion.Select),
        label = "super-switch-track",
    )
    val border by animateColorAsState(
        targetValue = if (on) LumaColors.Accent else LumaColors.OutlineStrong,
        animationSpec = tween(LumaMotion.Select),
        label = "super-switch-border",
    )
    val thumb by animateDpAsState(
        targetValue = if (on) 20.dp else 4.dp,
        animationSpec = tween(LumaMotion.Select),
        label = "super-switch-thumb",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (on) LumaColors.OnAccent else LumaColors.Secondary,
        animationSpec = tween(LumaMotion.Select),
        label = "super-switch-color",
    )
    Box(
        Modifier
            .size(42.dp, 26.dp)
            .clip(CircleShape)
            .background(track)
            .border(1.dp, border, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = thumb)
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}
