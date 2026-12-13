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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.theme.DuoRadius
import com.sour.duoremote.ui.theme.LocalDuoColors
import kotlinx.coroutines.delay

private const val VK_BACKSPACE = 8

/**
 * System IME overlay. The built-in pinyin keyboard was removed for now; Gboard/other system
 * IMEs draw the keyboard and candidates, and committed text is sent to the remote cursor.
 */
@Composable
fun ImeOverlay(
    session: SessionController,
    onClose: () -> Unit,
) {
    val colors = LocalDuoColors.current
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.bg.copy(alpha = 0.96f))
            .padding(16.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.accent, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "系统输入法",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        "候选与键盘由系统绘制",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.textTertiary,
                    )
                }
                Box(
                    Modifier
                        .width(64.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accent)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "完成",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onAccent,
                    )
                }
            }
            SystemImePanel(session, onClose)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SystemImePanel(session: SessionController, onClose: () -> Unit) {
    val colors = LocalDuoColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var value by remember { mutableStateOf(TextFieldValue("", selection = TextRange(0))) }
    var sentText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        // The Presentation window needs a frame before its focus owner can accept the IME.
        delay(120)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DuoRadius.md))
                .background(colors.accentSoft)
                .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(DuoRadius.md))
                .padding(10.dp),
        ) {
            Text(
                "系统输入法 · 候选和键盘由 Gboard/搜狗绘制；上屏文字会发送到电脑光标处。",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(DuoRadius.md))
                .background(colors.surface1)
                .border(1.dp, colors.outline, RoundedCornerShape(DuoRadius.md))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("远端输入位置", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    value = next
                    if (next.composition == null) {
                        val text = next.text
                        if (text.length >= sentText.length && text.startsWith(sentText)) {
                            val addition = text.substring(sentText.length)
                            if (addition.isNotEmpty()) session.textInput(addition)
                        } else {
                            // The IME replaced or deleted text; mirror the edit on the remote side.
                            val common = text.commonPrefixWith(sentText).length
                            repeat(sentText.length - common) { session.tapKey(VK_BACKSPACE) }
                            if (text.length > common) session.textInput(text.substring(common))
                        }
                        sentText = text
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(DuoRadius.md))
                    .background(colors.surfaceInset)
                    .border(1.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(DuoRadius.md))
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .focusRequester(focus),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accent),
                singleLine = true,
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.text.isEmpty()) {
                            Text(
                                "在此输入，候选由系统输入法显示…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textTertiary,
                            )
                        }
                        inner()
                    }
                },
            )
            Text(
                "候选上屏后写入电脑；拼音组合文本只在本机显示。",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "系统键盘区域（由系统绘制）· 若键盘未弹出，点一下输入框",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("完成", primary = true, onClick = {
                    keyboard?.hide()
                    onClose()
                })
            }
        }
    }
}

@Composable
private fun SmallButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val colors = LocalDuoColors.current
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(DuoRadius.md))
            .background(if (primary) colors.accent else colors.surface2)
            .border(1.dp, if (primary) colors.accent else colors.outline, RoundedCornerShape(DuoRadius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (primary) colors.onAccent else colors.textPrimary,
        )
    }
}
