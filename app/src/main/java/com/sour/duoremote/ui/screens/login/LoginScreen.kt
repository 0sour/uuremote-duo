package com.sour.duoremote.ui.screens.login

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.sour.duoremote.protocol.qrcode.QrCodeGenerator
import com.sour.duoremote.ui.components.DuoPressable
import com.sour.duoremote.ui.components.feedbackAction
import com.sour.duoremote.ui.home.DuoBrandMark
import com.sour.duoremote.ui.luma.DuoKeys
import com.sour.duoremote.ui.luma.LocalDuoKeys
import com.sour.duoremote.ui.luma.LumaMotion
import com.sour.duoremote.ui.luma.LumaTabTransition
import com.sour.duoremote.ui.luma.lumaPageEnter
import com.sour.duoremote.ui.theme.DuoColors
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import java.util.Locale

@Composable
fun LoginTopPane(
    controller: LoginController,
) {
    val colors = LocalDuoColors.current
    LaunchedEffect(Unit) {
        controller.start()
    }
    val statusText = when {
        controller.mode == LoginMode.SMS -> "短信验证码登录"
        controller.qrError != null -> "获取失败"
        controller.expired -> "已过期"
        controller.qrStatus == 2 -> "已扫码"
        controller.qrLoading -> "获取中"
        else -> "等待扫码"
    }
    val statusDot = when {
        controller.mode == LoginMode.SMS -> colors.accent
        controller.qrError != null -> colors.error
        controller.expired -> colors.warning
        controller.qrStatus == 2 -> colors.online
        else -> colors.accent
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuoBrandMark()
            Spacer(Modifier.width(9.dp))
            Text(
                "DuoRemote",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                ),
                color = colors.textPrimary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "非官方",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.pill))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            val animatedStatusDot by animateColorAsState(
                targetValue = statusDot,
                animationSpec = tween(LumaMotion.Select),
                label = "login-top-dot",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .background(animatedStatusDot, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = colors.textTertiary,
            )
            if (controller.mode == LoginMode.QR && controller.qr != null && !controller.expired) {
                Spacer(Modifier.width(6.dp))
                Text(
                    String.format(Locale.US, "%02d:%02d", controller.remaining / 60, controller.remaining % 60),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = colors.textTertiary,
                )
            }
        }

        LumaTabTransition(
            index = if (controller.mode == LoginMode.QR) 0 else 1,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { index ->
            if (index == 0) {
                QrTopContent(controller, Modifier.fillMaxSize())
            } else {
                SmsTopContent(controller, Modifier.fillMaxSize())
            }
        }

        LoginFooter(
            left = emptyList(),
            right = "上屏只读 · 不参与手柄焦点 · 登录操作在下屏",
        )
    }
}

@Composable
private fun QrTopContent(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    Row(
        modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1.05f)) {
            Text(
                "登录 UU 远程账号",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textTertiary,
            )
            Text(
                "用手机扫一下",
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "打开手机上的官方 UU 远程 App，扫描右侧二维码并确认登录。登录后会自动同步你账号下的电脑。",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 20.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(14.dp))
            QrSteps(roomy = true)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LoginChip("仅保存在本机")
                LoginChip("不保存二维码内容")
            }
        }

        Column(
            Modifier
                .weight(0.95f)
                .clip(RoundedCornerShape(DuoRadius.xl))
                .background(colors.surface1)
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.xl))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            QrBlock(controller = controller, size = 166.dp)
            Text(
                "二维码有效期 3 分钟",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.textTertiary,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                when {
                    controller.qrError != null -> "获取失败，可在下屏换一张或改用短信登录"
                    controller.expired -> "已过期，请在下屏刷新"
                    controller.qrStatus == 2 -> "已扫码，请在手机上确认登录"
                    else -> "二维码仅在上屏展示，操作请在下屏完成"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = when {
                    controller.qrError != null -> colors.error
                    controller.qrStatus == 2 -> colors.online
                    controller.expired -> colors.warning
                    else -> colors.textTertiary
                },
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun SmsTopContent(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    Row(
        modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1.08f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Smartphone, null, tint = colors.accent, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "短信验证码",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textTertiary,
                    )
                    Text(
                        "不用扫码，收一条短信",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 27.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
            Text(
                "在下屏用应用内数字键盘输入手机号，点“获取验证码”，收到 6 位数字后输入并登录。不会弹出系统输入法，验证码只用于本次登录，不保存到应用或日志。",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 9.dp),
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmsTopStep(1, "输入手机号（+86）", "下屏点击手机号框即可开始输入，不弹出系统输入法。")
                SmsTopStep(2, "获取 6 位短信验证码", "发送后 60 秒内可重发；发送成功后输入目标自动切到验证码。")
                SmsTopStep(3, "输入验证码并登录", "右侧数字键盘全部按键都可用手柄方向键选择。")
            }
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LoginChip("应用内数字键盘")
                LoginChip("不弹系统输入法")
                LoginChip("验证码不落盘")
            }
        }

        Column(
            Modifier
                .weight(0.92f)
                .clip(RoundedCornerShape(DuoRadius.xl))
                .background(colors.surface1)
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.xl))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Smartphone, null, tint = colors.accent, modifier = Modifier.size(13.dp))
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    "短信登录进度",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.sp),
                    color = colors.textTertiary,
                )
            }
            SmsProgressRow(
                label = "手机号",
                value = if (controller.mobile.isNotEmpty()) "已输入 ${controller.mobile.length} 位" else "未填写",
                active = controller.mobile.isNotEmpty(),
                done = false,
            )
            SmsProgressRow(
                label = "验证码",
                value = when {
                    controller.smsSending -> "发送中…"
                    controller.cooldown > 0 -> "已发送 · 可重发 ${controller.cooldown}s"
                    controller.smsCode.isNotEmpty() -> "已输入 ${controller.smsCode.length} / 6 位"
                    else -> "未发送"
                },
                active = controller.cooldown > 0 || controller.smsCode.isNotEmpty(),
                done = controller.cooldown > 0,
            )
            SmsProgressRow(
                label = "当前输入",
                value = "→ ${if (controller.activeField == LoginField.PHONE) "手机号" else "验证码"}",
                active = true,
                done = false,
            )
            Row(
                Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    SmsTopMeta("区号", "+86（固定）")
                    Spacer(Modifier.height(6.dp))
                    SmsTopMeta("系统输入法", "不会弹出")
                }
                Column(Modifier.weight(1f)) {
                    SmsTopMeta("验证码", "6 位数字")
                    Spacer(Modifier.height(6.dp))
                    SmsTopMeta("保存", "仅本机加密")
                }
            }
            Text(
                "上屏只读显示进度，不显示手机号或验证码内容；所有输入在下屏完成。",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 13.sp),
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun SmsTopStep(number: Int, title: String, detail: String) {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DuoRadius.lg))
            .background(colors.surface1.copy(alpha = 0.72f))
            .border(1.dp, colors.outline.copy(alpha = 0.55f), RoundedCornerShape(DuoRadius.lg))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                color = colors.accent,
            )
        }
        Column {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 13.sp),
                color = colors.textTertiary,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

@Composable
private fun SmsProgressRow(label: String, value: String, active: Boolean, done: Boolean) {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface3.copy(alpha = 0.35f))
            .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dotColor by animateColorAsState(
            targetValue = when {
                done -> colors.online
                active -> colors.accent
                else -> colors.textTertiary.copy(alpha = 0.4f)
            },
            animationSpec = tween(LumaMotion.Select),
            label = "sms-progress-dot",
        )
        Box(
            Modifier
                .size(6.dp)
                .background(dotColor, CircleShape),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = colors.textTertiary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Medium),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SmsTopMeta(label: String, value: String) {
    val colors = LocalDuoColors.current
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = colors.textTertiary,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = colors.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun LoginChip(text: String) {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .clip(RoundedCornerShape(DuoRadius.pill))
            .background(colors.surface2)
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.pill))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text("✓", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colors.accent)
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textSecondary)
    }
}

@Composable
private fun LoginFooter(left: List<Pair<String, String>>, right: String) {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            left.forEach { (key, action) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        key,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, colors.outline, RoundedCornerShape(4.dp))
                            .background(colors.surface1)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Text(action, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = colors.textTertiary)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            right,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LoginBottomPane(
    controller: LoginController,
    onBack: () -> Unit,
    showQr: Boolean = false,
) {
    val colors = LocalDuoColors.current
    val keys = LocalDuoKeys.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler { onBack() }
    LaunchedEffect(Unit) {
        controller.start()
        keyboard?.hide()
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(controller.mode) {
        // SMS login never owns a text field; make sure no stale system IME stays on screen.
        keyboard?.hide()
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.bg)
            .lumaPageEnter(key = "login-bottom")
            .loginKeyHandler(controller, onBack)
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        LoginBottomHeader(controller, keys, onBack)
        LumaTabTransition(
            index = if (controller.mode == LoginMode.QR) 0 else 1,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { index ->
            if (index == 0) {
                QrBottomBody(controller, showQr, Modifier.fillMaxSize())
            } else {
                SmsBottomBody(controller, Modifier.fillMaxSize())
            }
        }
        LoginFooter(
            left = if (controller.mode == LoginMode.QR) {
                listOf(
                    keys.confirm to "选择",
                    keys.action to "刷新",
                    keys.secondary to "短信登录",
                    keys.back to "返回",
                )
            } else {
                listOf(
                    keys.confirm to "输入/确认",
                    keys.secondary to "切换扫码",
                    keys.back to "返回",
                )
            },
            right = if (controller.mode == LoginMode.QR) {
                "登录状态保存在本机加密存储"
            } else {
                "应用内键盘 · 不弹系统输入法"
            },
        )
    }
}

@Composable
private fun LoginBottomHeader(
    controller: LoginController,
    keys: DuoKeys.Labels,
    onBack: () -> Unit,
) {
    val colors = LocalDuoColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DuoBrandMark(size = 20.dp)
        Spacer(Modifier.width(8.dp))
        if (controller.mode == LoginMode.QR) {
            Column(Modifier.weight(1f)) {
                Text(
                    "扫码登录",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    ),
                    color = colors.textPrimary,
                )
                Text(
                    "二维码在上屏展示 · 操作在下屏完成",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = colors.textTertiary,
                )
            }
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    "返回",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Text(
                "短信验证码登录",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                ),
                color = colors.textPrimary,
            )
            Spacer(Modifier.width(8.dp))
            val codeStage = controller.activeField == LoginField.CODE &&
                (controller.cooldown > 0 || controller.smsCode.isNotEmpty())
            Box(
                Modifier
                    .height(20.dp)
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .background(colors.accentSoft)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (codeStage) "输入验证码 · 2 / 2" else "输入手机号 · 1 / 2",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.accent,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${keys.confirm} 确认 · ${keys.back} 返回",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun QrBottomBody(
    controller: LoginController,
    showQr: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val loading = controller.qrLoading
    val expired = controller.expired || controller.qrError != null
    val label = when {
        controller.qrError != null -> "获取失败"
        controller.expired -> "已过期"
        controller.qrStatus == 2 -> "已扫码"
        loading -> "获取中"
        else -> "等待扫码"
    }
    val dotColor = when {
        controller.qrError != null -> colors.error
        controller.expired -> colors.warning
        controller.qrStatus == 2 -> colors.online
        else -> colors.accent
    }
    val timer = if (controller.qr != null && !expired && !loading) "${controller.remaining}s" else "—"
    val hint = when {
        loading -> "正在向官方接口申请新的登录二维码…"
        controller.qrError != null -> "获取失败，可重试或改用短信登录。"
        controller.expired -> "二维码已过期，点下方按钮换一张，或切换到短信验证码登录。"
        controller.qrStatus == 2 -> "已扫码，请在手机上确认登录。"
        else -> "扫码后手机端会显示“登录确认”，点确认即可。"
    }
    val animatedDot by animateColorAsState(
        targetValue = dotColor,
        animationSpec = tween(LumaMotion.Select),
        label = "qr-dot",
    )
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "两步连上你的电脑",
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Text(
                "登录只用于同步设备列表和申请远控权限，不会读取账号里的其他数据。",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                color = colors.textSecondary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                QrBottomStep(1, "手机打开官方 UU 远程 App")
                QrBottomStep(2, "扫描上屏展示的二维码")
                QrBottomStep(3, "手机上点“确认登录”")
            }
            LoginNote("首次使用需导入官方 UU TV 3.5.0 APK，用来提取本机请求签名材料；不会上传或写入日志。")
        }

        Column(
            Modifier
                .width(280.dp)
                .clip(RoundedCornerShape(DuoRadius.xxl))
                .background(colors.surface1)
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.xxl))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (showQr) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    QrBlock(controller = controller, size = 128.dp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(animatedDot, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    timer,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (controller.remaining in 1..30 && !expired) colors.warning else colors.textTertiary,
                )
            }
            Text(
                hint,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 15.sp),
                color = colors.textSecondary,
            )
            LoginPressable(
                onClick = {
                    controller.focusOn(LoginFocusTarget.Refresh)
                    controller.refreshQr()
                },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                radius = 12.dp,
                focused = controller.isFocused(LoginFocusTarget.Refresh),
                enabled = !loading,
            ) { pressed ->
                val shape = RoundedCornerShape(12.dp)
                val bg by animateColorAsState(
                    targetValue = when {
                        loading -> colors.surface2
                        pressed -> colors.accent.copy(alpha = 0.86f)
                        else -> colors.accent
                    },
                    animationSpec = tween(LumaMotion.Select),
                    label = "qr-refresh-bg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (loading) colors.outline else colors.accent,
                    animationSpec = tween(LumaMotion.Select),
                    label = "qr-refresh-border",
                )
                val fg = if (loading) colors.textTertiary else colors.onAccent
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(bg, shape)
                        .border(1.dp, borderColor, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (loading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                            Text(
                                "刷新中…",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.textTertiary,
                            )
                        }
                    } else {
                        Text(
                            if (expired) "刷新二维码" else "换一张",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = fg,
                        )
                    }
                }
            }
            LoginPressable(
                onClick = {
                    controller.focusOn(LoginFocusTarget.SmsToggle)
                    controller.toggleMode()
                },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                radius = 12.dp,
                focused = controller.isFocused(LoginFocusTarget.SmsToggle),
            ) { pressed ->
                val shape = RoundedCornerShape(12.dp)
                val bg by animateColorAsState(
                    targetValue = if (pressed) colors.surface3 else colors.surface2,
                    animationSpec = tween(LumaMotion.Select),
                    label = "qr-secondary-bg",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(bg, shape)
                        .border(1.dp, colors.outline, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.QrCode, null, tint = colors.textPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            "使用短信验证码登录",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QrBottomStep(number: Int, text: String) {
    val colors = LocalDuoColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(21.dp)
                .background(colors.surface2, CircleShape)
                .border(1.dp, colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$number",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = colors.accent,
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun SmsBottomBody(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SmsFieldLabel("手机号", active = controller.activeField == LoginField.PHONE)
            Spacer(Modifier.height(5.dp))
            PhoneField(controller, Modifier.fillMaxWidth().height(46.dp))
            Spacer(Modifier.height(9.dp))
            SmsFieldLabel("验证码", active = controller.activeField == LoginField.CODE)
            Spacer(Modifier.height(5.dp))
            Row(
                Modifier.fillMaxWidth().height(46.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CodeField(controller, Modifier.weight(1f).fillMaxHeight())
                SendButton(controller, Modifier.width(112.dp).fillMaxHeight())
            }
            Spacer(Modifier.height(6.dp))
            SmsStatusLine(controller)
            Spacer(Modifier.weight(1f))
            LoginPressable(
                onClick = {
                    controller.focusOn(LoginFocusTarget.Login)
                    controller.loginSms()
                },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                radius = 12.dp,
                focused = controller.isFocused(LoginFocusTarget.Login),
                enabled = !controller.smsLogging,
            ) { pressed ->
                val shape = RoundedCornerShape(12.dp)
                val bg by animateColorAsState(
                    targetValue = if (pressed) colors.accent.copy(alpha = 0.86f) else colors.accent,
                    animationSpec = tween(LumaMotion.Select),
                    label = "sms-login-bg",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(bg, shape)
                        .border(1.dp, colors.accent, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (controller.smsLogging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = colors.onAccent,
                        )
                    } else {
                        Text(
                            "登录",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.onAccent,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LoginPressable(
                onClick = {
                    controller.focusOn(LoginFocusTarget.SmsToggle)
                    controller.switchMode(LoginMode.QR)
                },
                modifier = Modifier.fillMaxWidth().height(38.dp),
                radius = 12.dp,
                focused = controller.isFocused(LoginFocusTarget.SmsToggle),
            ) { pressed ->
                val shape = RoundedCornerShape(12.dp)
                val bg by animateColorAsState(
                    targetValue = if (pressed) colors.surface3 else colors.surface2,
                    animationSpec = tween(LumaMotion.Select),
                    label = "sms-back-bg",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(bg, shape)
                        .border(1.dp, colors.outline, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.QrCode, null, tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                        Text(
                            "返回扫码登录",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                            color = colors.textPrimary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                "验证码由官方 UU 短信服务发送；只用于本次登录请求，不保存到应用或日志。",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 13.sp),
                color = colors.textTertiary,
            )
        }

        KeypadCard(controller, Modifier.width(232.dp).align(Alignment.Top))
    }
}

@Composable
private fun SmsFieldLabel(text: String, active: Boolean) {
    val colors = LocalDuoColors.current
    Row(
        Modifier.height(15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
            color = colors.textTertiary,
        )
        if (active) {
            Row(
                Modifier
                    .height(15.dp)
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .background(colors.accentSoft)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(Modifier.size(4.dp).background(colors.accent, CircleShape))
                Text(
                    "当前输入",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun PhoneField(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    val active = controller.activeField == LoginField.PHONE
    val focused = controller.isFocused(LoginFocusTarget.Phone)
    LoginPressable(
        onClick = { controller.focusOn(LoginFocusTarget.Phone) },
        modifier = modifier,
        radius = 12.dp,
        focused = focused,
    ) { _ ->
        val shape = RoundedCornerShape(12.dp)
        val activeAmount by animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = tween(LumaMotion.Select),
            label = "phone-active",
        )
        val borderColor by animateColorAsState(
            targetValue = if (active) colors.accent else colors.outline,
            animationSpec = tween(LumaMotion.Select),
            label = "phone-border",
        )
        Row(
            Modifier
                .fillMaxSize()
                .background(
                    brush = if (activeAmount > 0.01f) {
                        Brush.verticalGradient(
                            listOf(
                                colors.accent.copy(alpha = 0.085f * activeAmount),
                                colors.accent.copy(alpha = 0.035f * activeAmount),
                            ),
                        )
                    } else {
                        SolidColor(colors.surface1)
                    },
                    shape = shape,
                )
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "+86",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                ),
                color = colors.textSecondary,
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(24.dp).background(colors.outline))
            Spacer(Modifier.width(10.dp))
            if (controller.mobile.isNotEmpty()) {
                Text(
                    formatPhoneDisplay(controller.mobile),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(
                    "输入手机号",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            if (active) BlinkingCaret()
        }
    }
}

@Composable
private fun CodeField(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    val active = controller.activeField == LoginField.CODE
    val focused = controller.isFocused(LoginFocusTarget.Code)
    LoginPressable(
        onClick = { controller.focusOn(LoginFocusTarget.Code) },
        modifier = modifier,
        radius = 12.dp,
        focused = focused,
    ) { _ ->
        val shape = RoundedCornerShape(12.dp)
        val activeAmount by animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = tween(LumaMotion.Select),
            label = "code-active",
        )
        val borderColor by animateColorAsState(
            targetValue = if (active) colors.accent else colors.outline,
            animationSpec = tween(LumaMotion.Select),
            label = "code-border",
        )
        Row(
            Modifier
                .fillMaxSize()
                .background(
                    brush = if (activeAmount > 0.01f) {
                        Brush.verticalGradient(
                            listOf(
                                colors.accent.copy(alpha = 0.085f * activeAmount),
                                colors.accent.copy(alpha = 0.035f * activeAmount),
                            ),
                        )
                    } else {
                        SolidColor(colors.surface1)
                    },
                    shape = shape,
                )
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (controller.smsCode.isEmpty()) {
                Text(
                    "输入 6 位验证码",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            } else {
                val display = controller.smsCode.toCharArray().joinToString(" ") +
                    if (controller.smsCode.length < 6) " …" else ""
                Text(
                    display,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (active) BlinkingCaret()
        }
    }
}

@Composable
private fun BlinkingCaret() {
    val colors = LocalDuoColors.current
    val transition = rememberInfiniteTransition(label = "login-caret")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(560),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "login-caret-alpha",
    )
    Box(
        Modifier
            .padding(start = 3.dp)
            .width(1.5.dp)
            .height(18.dp)
            .alpha(alpha)
            .background(colors.accent),
    )
}

@Composable
private fun SendButton(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    val ready = !controller.smsSending && controller.cooldown == 0
    val focused = controller.isFocused(LoginFocusTarget.Send)
    LoginPressable(
        onClick = {
            controller.focusOn(LoginFocusTarget.Send)
            controller.sendSmsCode()
        },
        modifier = modifier,
        radius = 12.dp,
        focused = focused,
        enabled = ready,
    ) { pressed ->
        val shape = RoundedCornerShape(12.dp)
        val bg by animateColorAsState(
            targetValue = when {
                !ready -> colors.surface2
                pressed -> colors.surface3
                else -> colors.accentSoft
            },
            animationSpec = tween(LumaMotion.Select),
            label = "sms-send-bg",
        )
        val borderColor by animateColorAsState(
            targetValue = if (ready) colors.accent.copy(alpha = 0.3f) else colors.outline,
            animationSpec = tween(LumaMotion.Select),
            label = "sms-send-border",
        )
        val fg by animateColorAsState(
            targetValue = if (ready) colors.accent else colors.textTertiary,
            animationSpec = tween(LumaMotion.Select),
            label = "sms-send-fg",
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(bg, shape)
                .border(1.dp, borderColor, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    controller.smsSending -> "发送中…"
                    controller.cooldown > 0 -> "重发 ${controller.cooldown}s"
                    else -> "获取验证码"
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SmsStatusLine(controller: LoginController) {
    val colors = LocalDuoColors.current
    val statusKey = when {
        controller.smsError != null -> "error-${controller.smsError}"
        controller.sentNotice -> "sent"
        else -> "hint"
    }
    AnimatedContent(
        targetState = statusKey,
        modifier = Modifier.fillMaxWidth().height(17.dp),
        transitionSpec = {
            (
                fadeIn(tween(LumaMotion.ValueIn)) +
                    slideInVertically(tween(LumaMotion.ValueIn)) { it / 3 }
                ).togetherWith(
                fadeOut(tween(LumaMotion.ValueOut)) +
                    slideOutVertically(tween(LumaMotion.ValueOut)) { -it / 3 },
            )
        },
        contentAlignment = Alignment.CenterStart,
        label = "sms-status",
    ) { key ->
        when {
            key.startsWith("error-") -> Text(
                controller.smsError ?: "",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            key == "sent" -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "验证码已发送",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = colors.online,
                )
                Text(
                    " · 已切到验证码输入",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = colors.textTertiary,
                )
            }

            else -> Text(
                "应用内数字键盘 · 不弹出系统输入法",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun KeypadCard(controller: LoginController, modifier: Modifier = Modifier) {
    val colors = LocalDuoColors.current
    val keys = LocalDuoKeys.current
    val shape = RoundedCornerShape(DuoRadius.xl)
    Column(
        modifier
            .clip(shape)
            .background(colors.surface1)
            .border(1.dp, colors.outline, shape)
            .padding(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "数字键盘",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                ),
                color = colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .height(19.dp)
                    .clip(RoundedCornerShape(DuoRadius.pill))
                    .background(colors.accentSoft)
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "→ ${if (controller.activeField == LoginField.PHONE) "手机号" else "验证码"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.accent,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        for (row in 0..3) {
            Row(
                Modifier.fillMaxWidth().height(46.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (col in 0..2) {
                    val index = row * 3 + col
                    val target = LoginFocusTarget.Keypad(index)
                    KeypadKey(
                        label = LoginKeypadLabels[index],
                        focused = controller.isFocused(target),
                        onClick = {
                            controller.focusOn(target)
                            controller.pressKeypad(index)
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            if (row < 3) Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "方向键可移动到右侧全部按键；${keys.confirm} 输入，${keys.back} 返回。不调用系统输入法。",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun KeypadKey(
    label: String,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDuoColors.current
    val shape = RoundedCornerShape(10.dp)
    val fn = label == "清空"
    LoginPressable(
        onClick = onClick,
        modifier = modifier,
        radius = 10.dp,
        focused = focused,
    ) { pressed ->
        val bg by animateColorAsState(
            targetValue = if (pressed) colors.surface3 else colors.surface2,
            animationSpec = tween(LumaMotion.Select),
            label = "keypad-key-bg",
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(bg, shape)
                .border(1.dp, colors.outline, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (label == "⌫") {
                Icon(
                    Icons.Outlined.Backspace,
                    contentDescription = "退格",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = if (fn) 11.sp else 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (fn) FontFamily.Default else FontFamily.Monospace,
                    ),
                    color = if (fn) colors.textSecondary else colors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Exact-shape focus ring drawn outside the control: 2dp dark gap + 2dp white ring,
 * with the corner radius growing by the same outset so every control's ring is concentric.
 */

@Composable
private fun LoginPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
    focused: Boolean,
    enabled: Boolean = true,
    content: @Composable BoxScope.(pressed: Boolean) -> Unit,
) {
    DuoPressable(
        onClick = onClick,
        modifier = modifier,
        radius = radius,
        focused = focused,
        enabled = enabled,
        pressScale = 0.975f,
        content = content,
    )
}

@Composable
private fun LoginNote(text: String) {
    val colors = LocalDuoColors.current
    Text(
        text,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DuoRadius.md))
            .background(colors.surface1)
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.md))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 13.sp),
        color = colors.textTertiary,
    )
}

@Composable
private fun QrSteps(roomy: Boolean = false) {
    val colors = LocalDuoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(if (roomy) 9.dp else 6.dp)) {
        Step(1, "手机打开官方 UU 远程 App", colors)
        Step(2, "扫描屏幕上的二维码", colors)
        Step(3, "手机上点“确认登录”", colors)
    }
}

@Composable
private fun Step(number: Int, text: String, colors: DuoColors) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(22.dp)
                .background(colors.surface2, CircleShape)
                .border(1.dp, colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.labelSmall, color = colors.accent)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
}

@Composable
fun LoginSingleScreen(
    controller: LoginController,
    onBack: () -> Unit,
) {
    LoginBottomPane(controller = controller, onBack = onBack, showQr = true)
}

@Composable
private fun QrBlock(controller: LoginController, size: Dp) {
    val colors = LocalDuoColors.current
    val qrUrl = controller.qr?.raw?.stringOrNull("qrcode_jump_url")
    Box(
        Modifier
            .size(size)
            .background(Color.White, RoundedCornerShape(DuoRadius.xl))
            .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.xl))
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = qrUrl to controller.qrLoading,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(LumaMotion.ValueIn)).togetherWith(fadeOut(tween(LumaMotion.ValueOut)))
            },
            contentAlignment = Alignment.Center,
            label = "qr-content",
        ) { (url, loading) ->
            val bitmap = remember(url) {
                url?.let { runCatching { QrCodeGenerator.generate(it, size.value.toInt()) }.getOrNull() }
            }
            when {
                bitmap != null -> Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "登录二维码",
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (controller.qrStatus == 2) 0.35f else 1f),
                    contentScale = ContentScale.Fit,
                )

                loading -> CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp)
                else -> Text("二维码不可用", color = colors.textTertiary)
            }
        }
    }
}

private fun Modifier.loginKeyHandler(
    controller: LoginController,
    onBack: () -> Unit,
): Modifier = onPreviewKeyEvent { event ->
    val native = event.nativeKeyEvent
    if (native.action != AndroidKeyEvent.ACTION_UP) {
        false
    } else {
        when (native.keyCode) {
            AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                controller.moveFocus(LoginNav.UP)
                true
            }

            AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                controller.moveFocus(LoginNav.DOWN)
                true
            }

            AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                controller.moveFocus(LoginNav.LEFT)
                true
            }

            AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                controller.moveFocus(LoginNav.RIGHT)
                true
            }

            AndroidKeyEvent.KEYCODE_BUTTON_Y -> {
                if (controller.mode == LoginMode.QR) controller.refreshQr()
                true
            }

            AndroidKeyEvent.KEYCODE_BUTTON_X -> {
                controller.toggleMode()
                true
            }

            // Events are normalized at the window entry: canonical A = confirm.
            AndroidKeyEvent.KEYCODE_BUTTON_A -> {
                if (!controller.activateFocused()) onBack()
                true
            }

            AndroidKeyEvent.KEYCODE_BUTTON_B -> {
                onBack()
                true
            }

            // Ghost confirm events from gamepad stacks; canonical A is authoritative.
            AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER,
            AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> true

            else -> false
        }
    }
}

private fun formatPhoneDisplay(digits: String): String {
    if (digits.isEmpty()) return ""
    val parts = listOf(
        digits.take(3),
        digits.drop(3).take(4),
        digits.drop(7).take(4),
        digits.drop(11),
    )
    return parts.filter { it.isNotEmpty() }.joinToString(" ")
}

private fun JsonObject.stringOrNull(name: String): String? {
    val value = get(name) ?: return null
    if (value.isJsonNull) return null
    return runCatching { value.asString }.getOrNull()
}
