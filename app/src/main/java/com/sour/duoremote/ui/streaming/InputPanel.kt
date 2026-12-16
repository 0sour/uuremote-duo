package com.sour.duoremote.ui.streaming

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.luma.LumaColors
import com.sour.duoremote.ui.luma.LumaMotion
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
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imeBottom = WindowInsets.ime.getBottom(density)

    fun switchMode(item: KbMode) {
        releaseKeyboardModifiers(ui, session)
        session.releaseAllKeys()
        if (item == KbMode.CUSTOM) keyboard?.hide()
        onModeChange(item)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val imeHeight = with(density) { imeBottom.toDp() }
        // Presentation/edge-to-edge windows are not always resized by the IME; reserve the
        // reported IME height ourselves when that still leaves a usable content area.
        val extraBottom = if (imeBottom > 0 && maxHeight - imeHeight >= 90.dp) {
            imeHeight
        } else {
            0.dp
        }
        val availableHeight = maxHeight - extraBottom
        val compactSystem = ui.kbMode == KbMode.SYSTEM &&
            (imeBottom > 0 || availableHeight < 280.dp)
        Column(
            Modifier.fillMaxSize().padding(bottom = extraBottom),
            verticalArrangement = Arrangement.spacedBy(if (compactSystem) 5.dp else 7.dp),
        ) {
            if (!compactSystem) {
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
                            val modeBg by animateColorAsState(
                                targetValue = if (active) LumaColors.AccentSoft else Color.Transparent,
                                animationSpec = tween(LumaMotion.Select),
                                label = "kb-mode-bg",
                            )
                            val modeText by animateColorAsState(
                                targetValue = if (active) LumaColors.Accent else LumaColors.Secondary,
                                animationSpec = tween(LumaMotion.Select),
                                label = "kb-mode-text",
                            )
                            Box(
                                Modifier
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(modeBg)
                                    .clickable { switchMode(item) }
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    item.label,
                                    style = LumaType.bodyM.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = modeText,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (ui.kbMode == KbMode.CUSTOM) {
                            "Esc · Tab · Caps · Fn(F1–F12) · 右侧触摸板控制鼠标"
                        } else {
                            "系统输入法在本机显示候选 · 右侧迷你触控板"
                        },
                        style = LumaType.micro.copy(fontSize = 10.sp),
                        color = LumaColors.Tertiary,
                        maxLines = 1,
                    )
                }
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
                    CustomKeyboard(ui, session, settings, Modifier.fillMaxSize())
                }

                KbMode.SYSTEM -> BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LumaColors.Surface1)
                        .border(1.dp, LumaColors.Outline, RoundedCornerShape(10.dp))
                        .padding(if (compactSystem) 5.dp else 7.dp),
                ) {
                    val innerMaxHeight = maxHeight
                    val compact = compactSystem || innerMaxHeight < 220.dp
                    SystemImeContent(
                        compact = compact,
                        ui = ui,
                        settings = settings,
                        session = session,
                        onSwitchToCustom = { switchMode(KbMode.CUSTOM) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemImeContent(
    compact: Boolean,
    ui: StreamingUiState,
    settings: DuoSettings,
    session: SessionController,
    onSwitchToCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val feedback = rememberKeyboardFeedback()
    var value by remember { mutableStateOf(TextFieldValue("", selection = TextRange(0))) }
    var sentText by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    LaunchedEffect(compact) {
        if (focused) {
            delay(50)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    fun onValueChange(next: TextFieldValue) {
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
    }

    val headerHeight = 17.dp
    val gap = 8.dp
    BoxWithConstraints(modifier) {
        // Keep the touchpad landscape (16:9, matching the remote desktop) so horizontal and
        // vertical pointer movement have the same natural ratio as the streamed screen.
        val buttonHeight = if (compact) 0.dp else 30.dp
        val reservedVertical = headerHeight + 3.dp + if (compact) 0.dp else 6.dp + buttonHeight
        val maxTouchHeight = (maxHeight - reservedVertical).coerceAtLeast(36.dp)
        val touchWidth = minOf(maxWidth * 0.43f, maxTouchHeight * (16f / 9f))
            .coerceAtLeast(minOf(132.dp, maxWidth * 0.34f))
        val inputWidth = (maxWidth - touchWidth - gap).coerceAtLeast(0.dp)
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            SystemImeInput(
                compact = compact,
                value = value,
                onValueChange = ::onValueChange,
                focusRequester = focus,
                focused = focused,
                onFocusChanged = { focused = it },
                onSend = { session.tapKey(13) },
                onSwitchToCustom = onSwitchToCustom,
                feedback = feedback,
                hapticEnabled = settings.hapticFeedback,
                soundEnabled = settings.soundFeedback,
                modifier = Modifier.width(inputWidth).fillMaxHeight(),
            )
            Column(
                Modifier.width(touchWidth).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().height(headerHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "迷你触控板",
                        style = LumaType.label.copy(fontSize = 11.sp),
                        color = LumaColors.Secondary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${String.format(java.util.Locale.US, "%.1f", settings.touchpadSensitivity)}× · 16:9",
                        style = DuoMonoStyle.copy(fontSize = 9.sp),
                        color = LumaColors.Tertiary,
                    )
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    TouchpadSurface(
                        ui = ui,
                        settings = settings,
                        session = session,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    )
                }
                if (!compact) {
                    Row(
                        Modifier.fillMaxWidth().height(buttonHeight),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MouseClickButton(
                            label = "左键",
                            button = 1,
                            primary = true,
                            ui = ui,
                            session = session,
                            feedback = feedback,
                            hapticEnabled = settings.hapticFeedback,
                            soundEnabled = settings.soundFeedback,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        MouseClickButton(
                            label = "右键",
                            button = 2,
                            primary = false,
                            ui = ui,
                            session = session,
                            feedback = feedback,
                            hapticEnabled = settings.hapticFeedback,
                            soundEnabled = settings.soundFeedback,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        MouseClickButton(
                            label = "中键",
                            button = 16,
                            primary = false,
                            ui = ui,
                            session = session,
                            feedback = feedback,
                            hapticEnabled = settings.hapticFeedback,
                            soundEnabled = settings.soundFeedback,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemImeInput(
    compact: Boolean,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onSend: () -> Unit,
    onSwitchToCustom: () -> Unit,
    feedback: KeyboardFeedback,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val fieldBorder by animateColorAsState(
        targetValue = if (focused) LumaColors.Accent.copy(alpha = 0.55f) else LumaColors.Outline,
        animationSpec = tween(LumaMotion.Select),
        label = "ime-field-border",
    )
    val shapeRadius = if (compact) 7.dp else 8.dp
    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (compact) {
            Row(
                Modifier.fillMaxWidth().height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CompactSwitchKeyboardButton(
                    onClick = onSwitchToCustom,
                    feedback = feedback,
                    hapticEnabled = hapticEnabled,
                    soundEnabled = soundEnabled,
                    modifier = Modifier.width(86.dp).height(28.dp),
                )
                CompactSendButton(
                    onSend = onSend,
                    feedback = feedback,
                    hapticEnabled = hapticEnabled,
                    soundEnabled = soundEnabled,
                    modifier = Modifier.width(56.dp).height(28.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Enter 发送",
                    style = DuoMonoStyle.copy(fontSize = 8.5.sp),
                    color = LumaColors.Tertiary,
                    maxLines = 1,
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(16.dp),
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
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(shapeRadius))
                .background(LumaColors.Surface2)
                .border(1.dp, fieldBorder, RoundedCornerShape(shapeRadius))
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 10.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused) },
            textStyle = LumaType.bodyL.copy(
                fontSize = if (compact) 12.sp else 14.sp,
                lineHeight = if (compact) 16.sp else 20.sp,
                color = LumaColors.Text,
            ),
            cursorBrush = SolidColor(LumaColors.Accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = if (compact) {
                                "输入文字，候选由系统输入法显示…"
                            } else {
                                "系统输入法只在本机显示，发送后上屏显示候选"
                            },
                            style = LumaType.bodyL.copy(
                                fontSize = if (compact) 12.sp else 14.sp,
                                lineHeight = if (compact) 16.sp else 20.sp,
                            ),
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
private fun CompactSwitchKeyboardButton(
    onClick: () -> Unit,
    feedback: KeyboardFeedback,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        press.animateTo(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = if (pressed) tween(35) else spring(dampingRatio = 0.52f, stiffness = 650f),
        )
    }
    val shape = RoundedCornerShape(7.dp)
    val bg by animateColorAsState(
        targetValue = if (pressed) LumaColors.AccentSoft else LumaColors.Surface2,
        animationSpec = tween(100),
        label = "compact-switch-bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) LumaColors.Accent else LumaColors.Accent.copy(alpha = 0.45f),
        animationSpec = tween(100),
        label = "compact-switch-border",
    )
    Box(
        modifier
            .graphicsLayer {
                val p = press.value
                translationY = 1.5.dp.toPx() * p
                scaleX = 1f - 0.05f * p
                scaleY = 1f - 0.05f * p
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    feedback.tap(hapticEnabled, soundEnabled)
                    try {
                        if (waitForUpOrCancellation() != null) onClick()
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Outlined.Keyboard,
                contentDescription = null,
                tint = LumaColors.Accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "自制键盘",
                color = LumaColors.Accent,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactSendButton(
    onSend: () -> Unit,
    feedback: KeyboardFeedback,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        press.animateTo(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = if (pressed) tween(35) else spring(dampingRatio = 0.52f, stiffness = 650f),
        )
    }
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier
            .graphicsLayer {
                val p = press.value
                translationY = 2.dp.toPx() * p
                scaleX = 1f - 0.05f * p
                scaleY = 1f - 0.05f * p
            }
            .clip(shape)
            .background(if (pressed) LumaColors.FocusRing else LumaColors.Accent)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    feedback.tap(hapticEnabled, soundEnabled)
                    try {
                        if (waitForUpOrCancellation() != null) onSend()
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "发送",
            color = LumaColors.OnAccent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MouseClickButton(
    label: String,
    button: Int,
    primary: Boolean,
    ui: StreamingUiState,
    session: SessionController,
    feedback: KeyboardFeedback,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        press.animateTo(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = if (pressed) tween(35) else spring(dampingRatio = 0.52f, stiffness = 650f),
        )
    }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .graphicsLayer {
                val p = press.value
                translationY = 2.dp.toPx() * p
                scaleX = 1f - 0.05f * p
                scaleY = 1f - 0.05f * p
            }
            .clip(shape)
            .background(
                when {
                    pressed -> LumaColors.Accent
                    primary -> LumaColors.AccentSoft
                    else -> LumaColors.Surface2
                },
            )
            .border(
                1.dp,
                when {
                    pressed -> LumaColors.FocusRing
                    primary -> LumaColors.Accent.copy(alpha = 0.45f)
                    else -> LumaColors.Outline
                },
                shape,
            )
            .pointerInput(button) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    feedback.tap(hapticEnabled, soundEnabled)
                    session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
                    session.mouseClick(button)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                pressed -> LumaColors.OnAccent
                primary -> LumaColors.Accent
                else -> LumaColors.Secondary
            },
            fontSize = 10.5.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TouchpadSurface(
    ui: StreamingUiState,
    settings: DuoSettings,
    session: SessionController,
    modifier: Modifier = Modifier,
) {
    val dotColor = LumaColors.Secondary.copy(alpha = 0.16f)
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(LumaColors.Surface2)
            .drawBehind {
                val step = 12.dp.toPx()
                val radius = 0.5.dp.toPx()
                val dot = dotColor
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
            text = "移动 · 点按左键 · 双指滚动",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.90f)
                .padding(bottom = 7.dp),
            style = LumaType.micro.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
            color = LumaColors.Tertiary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private fun Modifier.drawCursor(x: Float, y: Float, color: Color): Modifier =
    drawBehind {
        val center = Offset(size.width * x, size.height * y)
        drawCircle(color.copy(alpha = 0.08f), 9.dp.toPx(), center)
        drawCircle(color, 6.dp.toPx(), center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        drawCircle(color, 2.dp.toPx(), center)
    }
