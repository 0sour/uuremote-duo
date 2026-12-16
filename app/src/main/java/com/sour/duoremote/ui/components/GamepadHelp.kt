package com.sour.duoremote.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaShapes
import com.sour.duoremote.ui.luma.LumaType

/**
 * Global pad reference. Rendered in both host windows; the Activity consumes A/B/START while it
 * is visible so the remote never receives navigation keys from behind the overlay.
 */
@Composable
fun GamepadHelpOverlay(onClose: () -> Unit) {
    val keys = LocalDuoKeys.current
    BackHandler(onBack = onClose)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(LumaMotion.OverlayIn),
        label = "help-overlay-in",
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f * appear))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(0.92f)
                .graphicsLayer {
                    alpha = appear
                    scaleX = 0.97f + 0.03f * appear
                    scaleY = 0.97f + 0.03f * appear
                }
                .clip(LumaShapes.sheet)
                .background(LumaColors.Surface2)
                .border(1.dp, LumaColors.Outline, LumaShapes.sheet)
                .clickable { }
                .padding(20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "手柄说明",
                        style = LumaType.titleM,
                        color = LumaColors.Text,
                    )
                    Text(
                        "上屏只读；焦点只在下屏或单屏。实体丝印：${keys.confirm} 确认、${keys.back} 返回。",
                        style = LumaType.caption,
                        color = LumaColors.Tertiary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(
                    "START / ${keys.back} 关闭",
                    style = LumaType.micro,
                    color = LumaColors.Secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                HelpColumn(
                    Modifier.weight(1f),
                    listOf(
                        "方向键 / 左摇杆" to "移动焦点",
                        "${keys.confirm} / Enter" to "确认、切换",
                        "${keys.back} / Esc" to "返回、关闭浮层",
                        "L1 / R1" to "一级页签 / 分类",
                    ),
                )
                HelpColumn(
                    Modifier.weight(1f),
                    listOf(
                        "L2 / R2" to "二级页签",
                        "X / Y" to "页面动作",
                        "START" to "打开本说明",
                        "触摸" to "点按即聚焦并执行",
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "串流直通电脑时，START 属于远端手柄；按 SELECT 仍可打开本地菜单。退出直通后 START 打开本说明。",
                style = LumaType.caption,
                color = LumaColors.Tertiary,
            )
        }
    }
}

@Composable
private fun HelpColumn(modifier: Modifier, rows: List<Pair<String, String>>) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.forEach { (key, action) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    key,
                    style = LumaType.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = LumaColors.Accent,
                    modifier = Modifier
                        .width(120.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(LumaColors.AccentSoft)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    action,
                    style = LumaType.bodyM,
                    color = LumaColors.Secondary,
                    maxLines = 1,
                )
            }
        }
    }
}
