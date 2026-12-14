package com.sour.duoremote.ui.streaming

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaType
import com.sour.duoremote.ui.theme.DuoMonoStyle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun InputPanel(
    ui: StreamingUiState,
    settings: DuoSettings,
    session: SessionController,
    onModeChange: (KbMode) -> Unit,
    say: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.fillMaxWidth().height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("键盘模式", style = LumaType.label.copy(fontSize = 13.sp), color = LumaColors.Secondary)
            Row(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(7.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                KbMode.entries.forEach { item ->
                    val active = item == ui.kbMode
                    Box(
                        Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) LumaColors.AccentSoft else Color.Transparent)
                            .clickable {
                                releaseKeyboardModifiers(ui, session)
                                session.releaseAllKeys()
                                onModeChange(item)
                            }
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.label,
                            style = LumaType.bodyM.copy(
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (active) LumaColors.Accent else LumaColors.Secondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (ui.kbMode == KbMode.CUSTOM) {
                    "自制键盘直发按键 · 系统输入法在本机显示候选"
                } else {
                    "系统输入法在本机显示候选 · 右侧触控板移动鼠标"
                },
                style = LumaType.micro.copy(fontSize = 10.sp),
                color = LumaColors.Tertiary,
                maxLines = 1,
            )
        }
        when (ui.kbMode) {
            KbMode.CUSTOM -> Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                    .padding(7.dp),
            ) {
                CustomKeyboard(ui, session, Modifier.fillMaxSize())
            }

            KbMode.SYSTEM -> Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(LumaColors.Surface1)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                    .padding(7.dp),
            ) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SystemImeCard(session, Modifier.weight(1f).fillMaxHeight())
                    MiniTouchpad(ui, settings, session, Modifier.width(200.dp).fillMaxHeight())
                }
            }
        }
        Text(
            if (ui.kbMode == KbMode.CUSTOM) {
                "按键直通 · 候选显示在上屏 · 中/英 Ctrl+Space"
            } else {
                "系统输入法 · 候选在本机显示 · 右侧触控板可移动鼠标"
            },
            modifier = Modifier.fillMaxWidth().height(16.dp),
            style = LumaType.micro.copy(fontSize = 10.sp),
            color = LumaColors.Tertiary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun SystemImeCard(session: SessionController, modifier: Modifier) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var value by remember { mutableStateOf(TextFieldValue("", selection = TextRange(0))) }
    var sentText by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("本机输入框", style = LumaType.label.copy(fontSize = 11.sp), color = LumaColors.Secondary)
            Spacer(Modifier.weight(1f))
            Text(
                "Enter 发送",
                style = DuoMonoStyle.copy(fontSize = 9.sp),
                color = LumaColors.Tertiary,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(LumaColors.Surface2)
                    .border(1.dp, LumaColors.Outline, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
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
                        val common = text.commonPrefixWith(sentText).length
                        repeat(sentText.length - common) { session.tapKey(8) }
                        if (text.length > common) session.textInput(text.substring(common))
                    }
                    sentText = text
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(LumaColors.Surface2)
                .border(
                    1.dp,
                    if (focused) LumaColors.Accent.copy(alpha = 0.55f) else LumaColors.Outline,
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused },
            textStyle = LumaType.bodyL.copy(fontSize = 14.sp, color = LumaColors.Text),
            cursorBrush = SolidColor(LumaColors.Accent),
            singleLine = true,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) {
                        Text(
                            "系统输入法只在本机显示，发送后上屏显示候选",
                            style = LumaType.bodyL.copy(fontSize = 14.sp),
                            color = LumaColors.Tertiary,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun MiniTouchpad(
    ui: StreamingUiState,
    settings: DuoSettings,
    session: SessionController,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("迷你触控板", style = LumaType.label.copy(fontSize = 11.sp), color = LumaColors.Secondary)
            Spacer(Modifier.weight(1f))
            Text(
                "${String.format(java.util.Locale.US, "%.1f", settings.touchpadSensitivity)}×",
                style = DuoMonoStyle.copy(fontSize = 10.sp),
                color = LumaColors.Tertiary,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(LumaColors.Surface2)
                .drawBehind {
                    val step = 12.dp.toPx()
                    val radius = 0.5.dp.toPx()
                    val dot = LumaColors.Secondary.copy(alpha = 0.16f)
                    var y = 6.dp.toPx()
                    while (y < size.height) {
                        var x = 6.dp.toPx()
                        while (x < size.width) {
                            drawCircle(dot, radius, Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(8.dp))
                .pointerInput(settings.touchpadSensitivity) {
                    val touchSlop = viewConfiguration.touchSlop
                    fun move(delta: Offset) {
                        val sensitivity = settings.touchpadSensitivity
                        ui.cursorX = (ui.cursorX + delta.x / size.width * sensitivity).coerceIn(0f, 1f)
                        ui.cursorY = (ui.cursorY + delta.y / size.height * sensitivity).coerceIn(0f, 1f)
                        session.mouseAbsolute(ui.cursorX, ui.cursorY)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var last = down.position
                        var travel = 0f
                        var twoFinger = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                twoFinger = true
                                val delta = pressed
                                    .map { it.positionChange() }
                                    .reduce { a, b -> a + b } / pressed.size.toFloat()
                                if (delta.y != 0f) session.scroll(0, (delta.y * 2f).roundToInt())
                                event.changes.forEach { it.consume() }
                            } else {
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val delta = change.position - last
                                last = change.position
                                travel += delta.getDistance()
                                if (travel > touchSlop) {
                                    move(delta)
                                    change.consume()
                                }
                            }
                        }
                        if (!twoFinger && travel <= touchSlop) {
                            session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
                            session.mouseClick(1)
                        }
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .drawCursor(ui.cursorX, ui.cursorY, LumaColors.Accent),
            )
            Text(
                "移动 · 点按左键 · 双指滚动",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.90f)
                    .padding(bottom = 9.dp),
                style = LumaType.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                color = LumaColors.Tertiary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

private fun Modifier.drawCursor(x: Float, y: Float, color: Color): Modifier =
    drawBehind {
        val center = Offset(size.width * x, size.height * y)
        drawCircle(color.copy(alpha = 0.08f), 9.dp.toPx(), center)
        drawCircle(color, 6.dp.toPx(), center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        drawCircle(color, 2.dp.toPx(), center)
    }
