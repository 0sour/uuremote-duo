// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.ui.input.GamepadStyle
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors

/**
 * First-run system gamepad mode chooser, following Bili-Duo's first-launch overlay.
 *
 * The two options are the device's system "手柄风格" modes (Xbox / Retro); physical button
 * labels and positions do not change, but the firmware button keycodes differ. Choosing an
 * option or "稍后设置" applies immediately; hardware keys are handled by the Activity /
 * Presentation so this works before the physical layout has been confirmed.
 */
@Composable
fun GamepadStylePromptOverlay(
    visible: Boolean,
    focusedIndex: Int,
    currentStyle: GamepadStyle,
    onChoose: (GamepadStyle) -> Unit,
    onSkip: () -> Unit,
) {
    val colors = LocalDuoColors.current
    val appear by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (visible) LumaMotion.OverlayIn else LumaMotion.PageOut),
        label = "gamepad-style-prompt-appear",
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(LumaMotion.OverlayIn)),
        exit = fadeOut(tween(LumaMotion.PageOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .widthIn(max = 430.dp)
                    .padding(vertical = 8.dp)
                    .graphicsLayer {
                        alpha = appear
                        scaleX = 0.96f + 0.04f * appear
                        scaleY = 0.96f + 0.04f * appear
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                val panelShape = RoundedCornerShape(DuoRadius.xxl)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(panelShape)
                        .background(colors.surface1)
                        .border(1.dp, colors.outline, panelShape)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                )
                                Text(
                                    "首次使用 · 手柄设置",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.4.sp,
                                    ),
                                    color = colors.accent,
                                )
                            }
                            Text(
                                "选择手柄风格",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp,
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(DuoRadius.lg))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.SportsEsports,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    Text(
                        "对应设备系统设置里的「手柄风格」。两种模式的实体按钮与界面提示始终相同：" +
                            "B 确认 · A 返回；实体丝印：左 Y · 上 X · 下 B · 右 A。" +
                            "区别在系统发出的按键通信，应用会自动适配。之后可在 设置 → 外设 → 手柄风格 中修改。",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        ),
                        color = colors.textSecondary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GamepadStyleOptionRow(
                            style = GamepadStyle.XBOX,
                            subtitle = "系统「手柄风格」设为 Xbox 时选择",
                            tag = "默认",
                            focused = focusedIndex == 0,
                            onClick = { onChoose(GamepadStyle.XBOX) },
                        )
                        GamepadStyleOptionRow(
                            style = GamepadStyle.RETRO,
                            subtitle = "系统「手柄风格」设为 Retro 时选择",
                            tag = "键码互换",
                            focused = focusedIndex == 1,
                            onClick = { onChoose(GamepadStyle.RETRO) },
                        )
                    }
                    DuoPressable(
                        onClick = onSkip,
                        modifier = Modifier.fillMaxWidth(),
                        radius = DuoRadius.md,
                        focused = focusedIndex == 2,
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DuoRadius.md))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "稍后设置（保持 ${currentStyle.label}）",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                color = colors.textSecondary,
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "方向键选择 · 确认键确定",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = colors.textTertiary,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "设置 → 外设",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = colors.textTertiary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GamepadStyleOptionRow(
    style: GamepadStyle,
    subtitle: String,
    tag: String,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalDuoColors.current
    val bg by animateColorAsState(
        targetValue = if (focused) colors.accentSoft else colors.surface2,
        animationSpec = tween(LumaMotion.Select),
        label = "gamepad-option-bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.accent else colors.outline,
        animationSpec = tween(LumaMotion.Select),
        label = "gamepad-option-border",
    )
    val titleColor by animateColorAsState(
        targetValue = if (focused) colors.accent else colors.textPrimary,
        animationSpec = tween(LumaMotion.Select),
        label = "gamepad-option-title",
    )
    val shape = RoundedCornerShape(DuoRadius.lg)
    DuoPressable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        radius = DuoRadius.lg,
        focused = focused,
    ) { _ ->
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .border(if (focused) 1.5.dp else 1.dp, borderColor, shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    style.label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = titleColor,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                    ),
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                tag,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = colors.textTertiary,
                modifier = Modifier
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.pill))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}
