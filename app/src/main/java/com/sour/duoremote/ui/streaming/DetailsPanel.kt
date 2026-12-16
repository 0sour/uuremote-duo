package com.sour.duoremote.ui.streaming

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.session.StreamStats
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaValueText
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.theme.DuoMonoStyle
import java.util.Locale

/** Read-only v2 details page: 2x2 stat grid + connection card + recent events. */
@Composable
fun DetailsPanel(
    ui: StreamingUiState,
    stats: StreamStats,
    deviceName: String,
    streamChip: String,
    viewOnly: Boolean = false,
    diagnostics: Boolean = false,
) {
    val lossPercent = if (stats.packetsLost + stats.packetsReceived > 0L) {
        stats.packetsLost.toDouble() / (stats.packetsLost + stats.packetsReceived).toDouble() * 100.0
    } else {
        0.0
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.fillMaxWidth().height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "串流详情",
                style = LumaType.titleL.copy(fontSize = 19.sp, lineHeight = 24.sp),
                color = LumaColors.Text,
            )
            Row(
                Modifier
                    .height(17.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LumaColors.Success.copy(alpha = 0.10f))
                    .border(1.dp, LumaColors.Success.copy(alpha = 0.24f), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已连接",
                    style = LumaType.micro.copy(fontSize = 10.sp),
                    color = LumaColors.Success,
                )
            }
            Text(
                streamChip.replace(" · ", ""),
                style = LumaType.micro.copy(fontSize = 9.sp),
                color = LumaColors.Tertiary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "只读诊断",
                style = LumaType.micro.copy(fontSize = 10.sp),
                color = LumaColors.Tertiary,
            )
        }
        if (!diagnostics) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "诊断统计已关闭",
                    style = LumaType.titleM.copy(fontSize = 14.sp),
                    color = LumaColors.Text,
                )
                Text(
                    "在「设置 → 网络 → 诊断统计」开启后，这里会显示实时帧率、码率、延迟与会话事件。上屏状态胶囊和顶栏始终显示实时分辨率和帧率。",
                    style = LumaType.bodyM.copy(fontSize = 11.sp, lineHeight = 16.sp),
                    color = LumaColors.Secondary,
                )
            }
        } else {
        Row(
            Modifier.fillMaxWidth().height(162.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Column(
                Modifier.width(296.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatTile(
                        label = "帧率",
                        hint = if (stats.fps >= 55) "稳定" else "波动",
                        value = formatNumber(stats.fps),
                        unit = "FPS",
                        fraction = (stats.fps / 60.0).coerceIn(0.0, 1.0).toFloat(),
                        tone = if (stats.fps >= 55) LumaColors.Success else LumaColors.Warning,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "码率",
                        hint = "实时",
                        value = formatNumber(stats.bitrateMbps, 1),
                        unit = "Mbps",
                        fraction = (stats.bitrateMbps / 50.0).coerceIn(0.0, 1.0).toFloat(),
                        tone = LumaColors.Accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatTile(
                        label = "延迟",
                        hint = if (stats.rttMs > 0.0) "网络+解码" else "—",
                        value = formatNumber(stats.rttMs + stats.decodeMs),
                        unit = "ms",
                        fraction = ((stats.rttMs + stats.decodeMs) / 120.0).coerceIn(0.0, 1.0).toFloat(),
                        tone = LumaColors.Accent,
                        split = if (stats.decodeMs > 0.0) {
                            listOf(
                                "网络" to formatNumber(stats.rttMs),
                                "解码" to formatNumber(stats.decodeMs),
                            )
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "丢包",
                        hint = if (stats.packetsLost == 0L) "正常" else "注意",
                        value = String.format(Locale.US, "%.1f", lossPercent),
                        unit = "%",
                        fraction = (lossPercent / 10.0).coerceIn(0.02, 1.0).toFloat(),
                        tone = if (lossPercent < 0.5) LumaColors.Success else LumaColors.Warning,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            ConnectionCard(
                stats = stats,
                deviceName = deviceName,
                viewOnly = viewOnly,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        EventsCard(
            ui = ui,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    hint: String,
    value: String,
    unit: String,
    fraction: Float,
    tone: Color,
    modifier: Modifier,
    split: List<Pair<String, String>>? = null,
) {
    Column(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = LumaType.micro.copy(fontSize = 10.sp), color = LumaColors.Tertiary)
            Spacer(Modifier.weight(1f))
            Text(
                hint,
                style = LumaType.micro.copy(fontSize = 10.sp),
                color = LumaColors.Success,
                maxLines = 1,
            )
        }
        val animatedFraction by animateFloatAsState(
            targetValue = fraction.coerceIn(0.02f, 1f),
            animationSpec = tween(LumaMotion.LevelIn),
            label = "stat-bar",
        )
        Row(verticalAlignment = Alignment.Bottom) {
            LumaValueText(
                value = value,
                style = LumaType.numeric.copy(
                    fontSize = 21.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                ),
                color = LumaColors.Text,
                contentAlignment = Alignment.CenterStart,
            )
            Text(
                unit,
                style = DuoMonoStyle.copy(fontSize = 10.sp, lineHeight = 13.sp),
                color = LumaColors.Tertiary,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                maxLines = 1,
            )
        }
        if (split != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                split.forEach { (label, value) ->
                    Text(
                        buildAnnotatedString {
                            append("$label ")
                            withStyle(SpanStyle(color = LumaColors.Secondary, fontWeight = FontWeight.Medium)) {
                                append(value)
                            }
                            append("ms")
                        },
                        style = LumaType.micro.copy(fontSize = 8.sp),
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(LumaColors.Surface3),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animatedFraction)
                    .fillMaxHeight()
                    .background(tone, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun ConnectionCard(
    stats: StreamStats,
    deviceName: String,
    viewOnly: Boolean,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(LumaColors.Surface2, LumaColors.Surface1),
                ),
            )
            .border(1.dp, LumaColors.Outline, shape),
    ) {
        Box(
            Modifier
                .padding(start = 10.dp, top = 0.dp)
                .fillMaxWidth(0.68f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(LumaColors.Accent.copy(alpha = 0.8f), Color.Transparent),
                    ),
                ),
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "当前连接",
                        style = LumaType.micro.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
                        color = LumaColors.Tertiary,
                    )
                    Text(
                        deviceName.ifBlank { "—" },
                        style = LumaType.titleM.copy(
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = LumaColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    Modifier
                        .height(15.dp)
                        .clip(RoundedCornerShape(50))
                        .background(LumaColors.Success.copy(alpha = 0.10f))
                        .border(1.dp, LumaColors.Success.copy(alpha = 0.24f), RoundedCornerShape(50))
                        .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val linkTone = when {
                        stats.rttMs <= 0.0 -> LumaColors.Warning
                        stats.rttMs < 50.0 -> LumaColors.Success
                        else -> LumaColors.Warning
                    }
                    val linkLabel = when {
                        stats.rttMs <= 0.0 -> "连接中"
                        stats.rttMs < 50.0 -> "低延迟"
                        else -> "高延迟"
                    }
                    Box(Modifier.size(4.dp).background(linkTone, CircleShape))
                    Text(
                        linkLabel,
                        style = LumaType.micro.copy(fontSize = 8.sp),
                        color = linkTone,
                        maxLines = 1,
                    )
                }
            }
            val codecLabel = stats.codec
                ?.removePrefix("video/")
                ?.takeIf { it.isNotBlank() }
                ?: "H.264"
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ConnChip("WebRTC", hot = true)
                ConnChip(codecLabel)
                ConnChip("硬件解码")
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ConnFact("传输", "UU 云远控", Modifier.weight(1f))
                    ConnFact(
                        "画面",
                        if (stats.width > 0) "${stats.width}×${stats.height}" else "—",
                        Modifier.weight(1f),
                        mono = true,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ConnFact("会话", formatElapsed(stats.elapsedSeconds), Modifier.weight(1f), mono = true)
                    ConnFact("输入", if (viewOnly) "仅观看" else "直连远程", Modifier.weight(1f))
                }
                Column {
                    Text("会话质量", style = LumaType.micro.copy(fontSize = 8.sp), color = LumaColors.Tertiary)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        QualityBars(stats.rttMs)
                        Text(
                            qualityLabel(stats.rttMs),
                            style = LumaType.bodyM.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            color = qualityTone(stats.rttMs),
                            maxLines = 1,
                        )
                        Text(
                            stableLabel(stats.elapsedSeconds),
                            style = LumaType.micro.copy(fontSize = 9.sp),
                            color = LumaColors.Tertiary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnChip(label: String, hot: Boolean = false) {
    Box(
        Modifier
            .height(15.dp)
            .clip(RoundedCornerShape(50))
            .background(if (hot) LumaColors.AccentSoft else LumaColors.Surface2)
            .border(
                1.dp,
                if (hot) LumaColors.Accent.copy(alpha = 0.38f) else LumaColors.Outline,
                RoundedCornerShape(50),
            )
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = LumaType.micro.copy(fontSize = 8.5.sp),
            color = if (hot) LumaColors.Accent else LumaColors.Secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConnFact(
    label: String,
    value: String,
    modifier: Modifier,
    mono: Boolean = false,
) {
    Column(modifier) {
        Text(label, style = LumaType.micro.copy(fontSize = 8.sp), color = LumaColors.Tertiary, maxLines = 1)
        Text(
            value,
            style = if (mono) {
                DuoMonoStyle.copy(fontSize = 11.sp, lineHeight = 14.sp)
            } else {
                LumaType.bodyM.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
            },
            color = LumaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QualityBars(rtt: Double) {
    val level = when {
        rtt <= 0.0 -> 5
        rtt < 20.0 -> 5
        rtt < 50.0 -> 4
        rtt < 100.0 -> 3
        else -> 2
    }
    Row(
        Modifier.height(9.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        repeat(5) { index ->
            Box(
                Modifier
                    .width(2.dp)
                    .height((2 + index * 1.5f).dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(
                        if (index < level) qualityTone(rtt) else LumaColors.Surface3,
                    ),
            )
        }
    }
}

private fun qualityLabel(rtt: Double): String = when {
    rtt <= 0.0 || rtt < 20.0 -> "优秀"
    rtt < 50.0 -> "良好"
    rtt < 100.0 -> "一般"
    else -> "较差"
}

@Composable
private fun qualityTone(rtt: Double): Color = when {
    rtt <= 0.0 || rtt < 50.0 -> LumaColors.Success
    rtt < 100.0 -> LumaColors.Warning
    else -> LumaColors.Error
}

private fun stableLabel(seconds: Long): String = when {
    seconds <= 0L -> "已稳定 —"
    seconds < 60L -> "已稳定 <1 分钟"
    else -> "已稳定 ${seconds / 60} 分钟"
}

@Composable
private fun EventsCard(ui: StreamingUiState, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(LumaColors.Surface1)
            .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("最近事件", style = LumaType.micro.copy(fontSize = 10.sp), color = LumaColors.Tertiary)
            Spacer(Modifier.weight(1f))
            Text("本地时间", style = LumaType.micro.copy(fontSize = 10.sp), color = LumaColors.Tertiary)
        }
        val recent = ui.events.takeLast(5)
        AnimatedContent(
            targetState = recent,
            transitionSpec = {
                fadeIn(tween(LumaMotion.ValueIn)).togetherWith(fadeOut(tween(LumaMotion.ValueOut)))
            },
            label = "details-events",
        ) { list ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (list.isEmpty()) {
            Text(
                "等待会话事件…",
                style = LumaType.micro.copy(fontSize = 10.sp),
                color = LumaColors.Tertiary,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            list.forEach { event ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        event.time,
                        style = DuoMonoStyle.copy(fontSize = 10.sp, lineHeight = 14.sp),
                        color = LumaColors.Tertiary,
                        modifier = Modifier.width(32.dp),
                    )
                    Box(
                        Modifier
                            .size(4.dp)
                            .background(if (event.ok) LumaColors.Success else LumaColors.Tertiary, CircleShape),
                    )
                    Text(
                        event.text,
                        style = LumaType.bodyM.copy(fontSize = 10.sp, lineHeight = 14.sp),
                        color = if (event.ok) LumaColors.Secondary else LumaColors.Tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "只读诊断 · 不会修改远端",
            style = LumaType.micro.copy(fontSize = 9.sp),
            color = LumaColors.Tertiary.copy(alpha = 0.7f),
        )
    }
}

private fun formatNumber(value: Double, decimals: Int = 0): String {
    if (value <= 0.0 && decimals == 0) return "—"
    return String.format(Locale.US, "%.${decimals}f", value)
}

private fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
