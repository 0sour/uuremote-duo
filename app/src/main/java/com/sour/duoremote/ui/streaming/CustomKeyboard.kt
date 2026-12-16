package com.sour.duoremote.ui.streaming

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.session.SessionController
import com.sour.duoremote.ui.luma.DarkLumaPalette
import com.sour.duoremote.ui.luma.LocalLumaColors
import com.sour.duoremote.ui.luma.LumaColors
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val VkShift = 16
internal const val VkCtrl = 17
internal const val VkAlt = 18
internal const val VkWin = 91
private const val VkBackspace = 8
private const val VkTab = 9
private const val VkEnter = 13
private const val VkCapsLock = 20
private const val VkEscape = 27
private const val VkSpace = 32
private const val VkDelete = 46
private const val VkSemicolon = 186
private const val VkEqual = 187
private const val VkComma = 188
private const val VkMinus = 189
private const val VkPeriod = 190
private const val VkSlash = 191
private const val VkBacktick = 192
private const val VkBracketLeft = 219
private const val VkBackslash = 220
private const val VkBracketRight = 221
private const val VkQuote = 222

private sealed interface KeyAction {
    data class Tap(val vk: Int, val fnVk: Int? = null) : KeyAction
    data class Modifier(val vk: Int) : KeyAction
    data class Repeat(val vk: Int) : KeyAction
    data object Caps : KeyAction
    data object Fn : KeyAction
    data object Language : KeyAction
}

private enum class KeyTone { NORMAL, MOD, ESC, ACCENT, LANG, LETTER, SPACE }

private data class KeySpec(
    val id: String,
    val label: String,
    val weight: Float = 1f,
    val action: KeyAction,
    val tone: KeyTone = KeyTone.NORMAL,
    val fnLabel: String? = null,
    val subLabel: String? = null,
    val backspaceIcon: Boolean = false,
)

/** Keycap palette for the current theme: dark style A or a softer light-keycap variant. */
private data class KeyColors(
    val normalTop: Color,
    val normalBottom: Color,
    val border: Color,
    val text: Color,
    val sub: Color,
    val escBorder: Color,
    val escText: Color,
    val pressedTop: Color,
    val pressedBottom: Color,
    val pressedBorder: Color,
    val pressedText: Color,
    val fnActiveTop: Color,
    val fnActiveBottom: Color,
    val activeTop: Color,
    val activeBottom: Color,
    val accentTop: Color,
    val accentBottom: Color,
    val langTop: Color,
    val langBottom: Color,
    val dockTop: Color,
    val dockBottom: Color,
    val dockSurfaceTop: Color,
    val dockSurfaceBottom: Color,
    val dockDot: Color,
)

private val DarkKeyColors = KeyColors(
    normalTop = Color(0xFF232B36),
    normalBottom = Color(0xFF1B222C),
    border = Color(0xFF34404D),
    text = Color(0xFFDCE6F0),
    sub = Color(0x85A7B3C2),
    escBorder = Color(0x75FFC46B),
    escText = Color(0xFFFFD89B),
    pressedTop = Color(0xFF183C51),
    pressedBottom = Color(0xFF163547),
    pressedBorder = Color(0xFFEAF6FF),
    pressedText = Color.White,
    fnActiveTop = Color(0xFF3B3524),
    fnActiveBottom = Color(0xFF2E2A1E),
    activeTop = Color(0xFF1B3A4A),
    activeBottom = Color(0xFF142E3B),
    accentTop = Color(0xFF203A4A),
    accentBottom = Color(0xFF162C3A),
    langTop = Color(0xFF1B3342),
    langBottom = Color(0xFF142A37),
    dockTop = Color(0xFF202832),
    dockBottom = Color(0xFF171D25),
    dockSurfaceTop = Color(0xFF28323E),
    dockSurfaceBottom = Color(0xFF1A222C),
    dockDot = Color(0x26A7B3C2),
)

private val LightKeyColors = KeyColors(
    // Warm-neutral light keycaps with a slightly darker lip so they read as physical keys
    // against the softened light card background without using pure white.
    normalTop = Color(0xFFF4F5F7),
    normalBottom = Color(0xFFE4E8ED),
    border = Color(0xFFB9C2CE),
    text = Color(0xFF1E252D),
    sub = Color(0xFF6C7786),
    escBorder = Color(0xFFC48A22),
    escText = Color(0xFF8F5B00),
    pressedTop = Color(0xFFD6E6F1),
    pressedBottom = Color(0xFFC2DAEA),
    pressedBorder = Color(0xFF0A6E9C),
    pressedText = Color(0xFF0B4F6E),
    fnActiveTop = Color(0xFFF4E8D0),
    fnActiveBottom = Color(0xFFE9D8B8),
    activeTop = Color(0xFFDBECF6),
    activeBottom = Color(0xFFC7DFEE),
    accentTop = Color(0xFFE0EDF5),
    accentBottom = Color(0xFFCEE2EF),
    langTop = Color(0xFFE3EDF4),
    langBottom = Color(0xFFD2E3EF),
    dockTop = Color(0xFFE1E5EC),
    dockBottom = Color(0xFFD6DCE5),
    dockSurfaceTop = Color(0xFFF0F2F5),
    dockSurfaceBottom = Color(0xFFE4E8EE),
    dockDot = Color(0x336B7685),
)

@Composable
private fun rememberKeyColors(): KeyColors =
    if (LocalLumaColors.current == DarkLumaPalette) DarkKeyColors else LightKeyColors

@Composable
fun CustomKeyboard(
    ui: StreamingUiState,
    session: SessionController,
    settings: DuoSettings,
    modifier: Modifier = Modifier,
) {
    val rows = remember { buildRows() }
    val feedback = rememberKeyboardFeedback()
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        rows.take(3).forEach { row ->
            KeyRow(
                row = row,
                ui = ui,
                session = session,
                settings = settings,
                feedback = feedback,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth().weight(2f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                Modifier.weight(12.5f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                KeyRow(
                    row = rows[3],
                    ui = ui,
                    session = session,
                    settings = settings,
                    feedback = feedback,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                KeyRow(
                    row = rows[4],
                    ui = ui,
                    session = session,
                    settings = settings,
                    feedback = feedback,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
            TouchpadDock(
                ui = ui,
                session = session,
                settings = settings,
                feedback = feedback,
                modifier = Modifier.weight(2.5f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun KeyRow(
    row: List<KeySpec>,
    ui: StreamingUiState,
    session: SessionController,
    settings: DuoSettings,
    feedback: KeyboardFeedback,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        row.forEach { spec ->
            KeyboardKey(
                spec = spec,
                ui = ui,
                session = session,
                settings = settings,
                feedback = feedback,
                modifier = Modifier.weight(spec.weight).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun KeyboardKey(
    spec: KeySpec,
    ui: StreamingUiState,
    session: SessionController,
    settings: DuoSettings,
    feedback: KeyboardFeedback,
    modifier: Modifier = Modifier,
) {
    var pressed by remember(spec.id) { mutableStateOf(false) }
    val press = remember(spec.id) { Animatable(0f) }
    LaunchedEffect(pressed) {
        press.animateTo(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = if (pressed) {
                tween(45)
            } else {
                spring(dampingRatio = 0.52f, stiffness = 650f)
            },
        )
    }

    val keyColors = rememberKeyColors()
    val active = when (val action = spec.action) {
        is KeyAction.Modifier -> action.vk in ui.modifiers
        KeyAction.Caps -> ui.capsLock
        KeyAction.Fn -> ui.fnLayer
        else -> false
    }
    val fnActive = spec.action is KeyAction.Fn && ui.fnLayer
    val shiftCaps = ui.capsLock || VkShift in ui.modifiers

    val bgTop by animateColorAsState(
        targetValue = when {
            pressed -> keyColors.pressedTop
            fnActive -> keyColors.fnActiveTop
            active -> keyColors.activeTop
            spec.tone == KeyTone.ACCENT -> keyColors.accentTop
            spec.tone == KeyTone.LANG -> keyColors.langTop
            else -> keyColors.normalTop
        },
        animationSpec = tween(70),
        label = "ck-top",
    )
    val bgBottom by animateColorAsState(
        targetValue = when {
            pressed -> keyColors.pressedBottom
            fnActive -> keyColors.fnActiveBottom
            active -> keyColors.activeBottom
            spec.tone == KeyTone.ACCENT -> keyColors.accentBottom
            spec.tone == KeyTone.LANG -> keyColors.langBottom
            else -> keyColors.normalBottom
        },
        animationSpec = tween(70),
        label = "ck-bottom",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            pressed -> keyColors.pressedBorder
            fnActive -> LumaColors.Warning
            active -> LumaColors.Accent
            spec.tone == KeyTone.ESC -> keyColors.escBorder
            spec.tone == KeyTone.ACCENT -> LumaColors.Accent.copy(alpha = 0.55f)
            spec.tone == KeyTone.LANG -> LumaColors.Accent.copy(alpha = 0.42f)
            else -> keyColors.border
        },
        animationSpec = tween(70),
        label = "ck-border",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            pressed -> keyColors.pressedText
            fnActive -> LumaColors.Warning
            active -> LumaColors.Accent
            spec.tone == KeyTone.ESC -> keyColors.escText
            spec.tone == KeyTone.ACCENT || spec.tone == KeyTone.LANG -> LumaColors.Accent
            spec.tone == KeyTone.MOD || spec.tone == KeyTone.SPACE -> LumaColors.Secondary
            else -> keyColors.text
        },
        animationSpec = tween(70),
        label = "ck-text",
    )

    val showFn = ui.fnLayer && spec.fnLabel != null
    val mainLabel = when {
        showFn -> spec.fnLabel!!
        spec.tone == KeyTone.LETTER && shiftCaps -> spec.label.uppercase()
        else -> spec.label
    }
    val subLabel = when {
        showFn -> if (spec.id == "esc") "Esc" else spec.label
        else -> spec.subLabel
    }
    val shape = RoundedCornerShape(5.dp)
    val hapticEnabled = settings.hapticFeedback
    val soundEnabled = settings.soundFeedback
    val fontSize = when (spec.tone) {
        KeyTone.MOD, KeyTone.SPACE -> 10.5.sp
        KeyTone.LANG -> 10.5.sp
        KeyTone.ACCENT -> 12.sp
        KeyTone.LETTER -> 12.5.sp
        KeyTone.ESC -> 11.5.sp
        else -> 12.sp
    }
    val fontWeight = when (spec.tone) {
        KeyTone.ACCENT, KeyTone.LANG, KeyTone.ESC -> FontWeight.SemiBold
        else -> FontWeight.Medium
    }

    Box(
        modifier
            .graphicsLayer {
                val p = press.value
                translationY = 4.dp.toPx() * p
                scaleX = 1f - 0.06f * p
                scaleY = 1f - 0.06f * p
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .border(2.dp, borderColor, shape)
            .pointerInput(spec.id, spec.action) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    feedback.tap(hapticEnabled, soundEnabled)
                    try {
                        if (spec.action is KeyAction.Repeat) {
                            performKey(spec, ui, session)
                            var nextAt = SystemClock.uptimeMillis() + 420L
                            while (true) {
                                val wait = (nextAt - SystemClock.uptimeMillis()).coerceAtLeast(1L)
                                val event = withTimeoutOrNull(wait) { awaitPointerEvent() }
                                if (event == null) {
                                    performKey(spec, ui, session)
                                    feedback.repeatTick(hapticEnabled, soundEnabled)
                                    nextAt = SystemClock.uptimeMillis() + 55L
                                } else {
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                }
                            }
                        } else {
                            val up = waitForUpOrCancellation()
                            if (up != null) performKey(spec, ui, session)
                        }
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (spec.backspaceIcon) {
            Icon(
                imageVector = Icons.Outlined.Backspace,
                contentDescription = "退格",
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Text(
                text = mainLabel,
                color = contentColor,
                fontSize = fontSize,
                fontWeight = fontWeight,
                lineHeight = (fontSize.value * 1.15f).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subLabel != null) {
            Text(
                text = subLabel,
                color = if (pressed) keyColors.pressedText.copy(alpha = 0.78f) else keyColors.sub,
                fontSize = 7.5.sp,
                lineHeight = 9.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 4.dp),
            )
        }
        if (active || fnActive) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 4.dp, top = 4.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (fnActive) LumaColors.Warning else LumaColors.Accent),
            )
        }
    }
}

private fun performKey(spec: KeySpec, ui: StreamingUiState, session: SessionController) {
    when (val action = spec.action) {
        is KeyAction.Modifier -> toggleKeyboardModifier(ui, session, action.vk)
        is KeyAction.Tap -> {
            val vk = if (ui.fnLayer && action.fnVk != null) action.fnVk else action.vk
            tapWithModifiers(ui, session, vk)
        }

        is KeyAction.Repeat -> tapWithModifiers(ui, session, action.vk)
        KeyAction.Caps -> {
            ui.capsLock = !ui.capsLock
            session.tapKey(VkCapsLock)
        }

        KeyAction.Fn -> ui.fnLayer = !ui.fnLayer
        KeyAction.Language -> {
            releaseKeyboardModifiers(ui, session)
            session.shortcut(listOf(VkCtrl, VkSpace))
        }
    }
}

@Composable
private fun TouchpadDock(
    ui: StreamingUiState,
    session: SessionController,
    settings: DuoSettings,
    feedback: KeyboardFeedback,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableStateOf(false) }
    val hapticEnabled = settings.hapticFeedback
    val soundEnabled = settings.soundFeedback
    val sensitivity = settings.touchpadSensitivity
    val shape = RoundedCornerShape(6.dp)
    val keyColors = rememberKeyColors()
    val activeBorder by animateColorAsState(
        targetValue = if (active) LumaColors.Accent else keyColors.border,
        animationSpec = tween(110),
        label = "dock-touchpad-border",
    )

    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(keyColors.dockTop, keyColors.dockBottom)))
            .border(2.dp, keyColors.border, shape)
            .padding(horizontal = 3.5.dp, vertical = 3.5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(
                Modifier
                    .size(3.dp)
                    .clip(CircleShape)
                    .background(if (active) LumaColors.Accent else LumaColors.Tertiary),
            )
            Text(
                text = "触控板",
                color = LumaColors.Tertiary,
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(5.dp))
                .background(Brush.verticalGradient(listOf(keyColors.dockSurfaceTop, keyColors.dockSurfaceBottom)))
                .border(1.dp, activeBorder, RoundedCornerShape(5.dp))
                .drawBehind {
                    val step = 8.dp.toPx()
                    val radius = 0.5.dp.toPx()
                    val dot = keyColors.dockDot
                    var y = 4.dp.toPx()
                    while (y < size.height) {
                        var x = 4.dp.toPx()
                        while (x < size.width) {
                            drawCircle(dot, radius, Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                .pointerInput(sensitivity) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var last = down.position
                        var travel = 0f
                        var twoFinger = false
                        active = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedChanges = event.changes.filter { it.pressed }
                                if (pressedChanges.isEmpty()) break
                                if (pressedChanges.size >= 2) {
                                    twoFinger = true
                                    val delta = pressedChanges
                                        .map { it.positionChange() }
                                        .reduce { a, b -> a + b } / pressedChanges.size.toFloat()
                                    if (delta.y != 0f) {
                                        session.scroll(0, (delta.y * 1.8f).roundToInt())
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (!twoFinger) {
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val delta = change.position - last
                                    last = change.position
                                    travel += delta.getDistance()
                                    if (travel > touchSlop) {
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        ui.cursorX = (ui.cursorX + delta.x / w * sensitivity).coerceIn(0f, 1f)
                                        ui.cursorY = (ui.cursorY + delta.y / h * sensitivity).coerceIn(0f, 1f)
                                        session.mouseAbsolute(ui.cursorX, ui.cursorY)
                                        change.consume()
                                    }
                                }
                            }
                        } finally {
                            active = false
                            if (!twoFinger && travel <= touchSlop) {
                                session.mouseAbsolute(ui.cursorX, ui.cursorY, force = true)
                                session.mouseClick(1)
                                feedback.tap(hapticEnabled, soundEnabled)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .drawMiniCursor(ui.cursorX, ui.cursorY, LumaColors.Accent),
            )
        }
        Row(
            Modifier.fillMaxWidth().height(26.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            NubButton(
                label = "左键",
                button = 1,
                ui = ui,
                session = session,
                feedback = feedback,
                hapticEnabled = hapticEnabled,
                soundEnabled = soundEnabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            NubButton(
                label = "右键",
                button = 2,
                ui = ui,
                session = session,
                feedback = feedback,
                hapticEnabled = hapticEnabled,
                soundEnabled = soundEnabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

private fun Modifier.drawMiniCursor(x: Float, y: Float, color: Color): Modifier =
    drawBehind {
        val center = Offset(size.width * x, size.height * y)
        drawCircle(color.copy(alpha = 0.10f), 5.dp.toPx(), center)
        drawCircle(color, 3.5.dp.toPx(), center, style = Stroke(1.2.dp.toPx()))
        drawCircle(color, 1.dp.toPx(), center)
    }

@Composable
private fun NubButton(
    label: String,
    button: Int,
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
    val shape = RoundedCornerShape(4.dp)
    val keyColors = rememberKeyColors()
    Box(
        modifier
            .graphicsLayer {
                val p = press.value
                translationY = 2.dp.toPx() * p
                scaleX = 1f - 0.06f * p
                scaleY = 1f - 0.06f * p
            }
            .clip(shape)
            .background(
                if (pressed) LumaColors.Accent.copy(alpha = 0.20f) else LumaColors.Surface2,
            )
            .border(1.dp, if (pressed) keyColors.pressedBorder else LumaColors.Outline, shape)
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
            color = if (pressed) keyColors.pressedText else LumaColors.Secondary,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun toggleKeyboardModifier(ui: StreamingUiState, session: SessionController, vk: Int) {
    if (vk in ui.modifiers) {
        ui.modifiers = ui.modifiers - vk
        session.key(vk, false)
    } else {
        ui.modifiers = ui.modifiers + vk
        session.key(vk, true)
    }
}

internal fun releaseKeyboardModifiers(ui: StreamingUiState, session: SessionController) {
    ui.modifiers.forEach { session.key(it, false) }
    ui.modifiers = emptySet()
}

internal fun tapWithModifiers(ui: StreamingUiState, session: SessionController, vk: Int) {
    session.tapKey(vk)
    releaseKeyboardModifiers(ui, session)
}

private fun buildRows(): List<List<KeySpec>> {
    val numberRow = listOf(
        KeySpec("esc", "Esc", weight = 1.25f, action = KeyAction.Tap(VkEscape, VkBacktick), tone = KeyTone.ESC, fnLabel = "`", subLabel = "`"),
        KeySpec("n1", "1", action = KeyAction.Tap(49, 112), fnLabel = "F1", subLabel = "F1"),
        KeySpec("n2", "2", action = KeyAction.Tap(50, 113), fnLabel = "F2", subLabel = "F2"),
        KeySpec("n3", "3", action = KeyAction.Tap(51, 114), fnLabel = "F3", subLabel = "F3"),
        KeySpec("n4", "4", action = KeyAction.Tap(52, 115), fnLabel = "F4", subLabel = "F4"),
        KeySpec("n5", "5", action = KeyAction.Tap(53, 116), fnLabel = "F5", subLabel = "F5"),
        KeySpec("n6", "6", action = KeyAction.Tap(54, 117), fnLabel = "F6", subLabel = "F6"),
        KeySpec("n7", "7", action = KeyAction.Tap(55, 118), fnLabel = "F7", subLabel = "F7"),
        KeySpec("n8", "8", action = KeyAction.Tap(56, 119), fnLabel = "F8", subLabel = "F8"),
        KeySpec("n9", "9", action = KeyAction.Tap(57, 120), fnLabel = "F9", subLabel = "F9"),
        KeySpec("n0", "0", action = KeyAction.Tap(48, 121), fnLabel = "F10", subLabel = "F10"),
        KeySpec("minus", "-", action = KeyAction.Tap(VkMinus, 122), fnLabel = "F11", subLabel = "F11"),
        KeySpec("equal", "=", action = KeyAction.Tap(VkEqual, 123), fnLabel = "F12", subLabel = "F12"),
        KeySpec("back", "", weight = 1.75f, action = KeyAction.Repeat(VkBackspace), tone = KeyTone.MOD, backspaceIcon = true),
    )
    val qwertyRow = listOf(
        KeySpec("tab", "Tab", weight = 2f, action = KeyAction.Tap(VkTab), tone = KeyTone.MOD),
        KeySpec("q", "q", action = KeyAction.Tap(81), tone = KeyTone.LETTER),
        KeySpec("w", "w", action = KeyAction.Tap(87), tone = KeyTone.LETTER),
        KeySpec("e", "e", action = KeyAction.Tap(69), tone = KeyTone.LETTER),
        KeySpec("r", "r", action = KeyAction.Tap(82), tone = KeyTone.LETTER),
        KeySpec("t", "t", action = KeyAction.Tap(84), tone = KeyTone.LETTER),
        KeySpec("y", "y", action = KeyAction.Tap(89), tone = KeyTone.LETTER),
        KeySpec("u", "u", action = KeyAction.Tap(85), tone = KeyTone.LETTER),
        KeySpec("i", "i", action = KeyAction.Tap(73), tone = KeyTone.LETTER),
        KeySpec("o", "o", action = KeyAction.Tap(79), tone = KeyTone.LETTER),
        KeySpec("p", "p", action = KeyAction.Tap(80), tone = KeyTone.LETTER),
        KeySpec("lbracket", "[", action = KeyAction.Tap(VkBracketLeft)),
        KeySpec("rbracket", "]", action = KeyAction.Tap(VkBracketRight)),
        KeySpec("backslash", "\\", action = KeyAction.Tap(VkBackslash)),
    )
    val homeRow = listOf(
        KeySpec("caps", "Caps", weight = 1.75f, action = KeyAction.Caps, tone = KeyTone.MOD),
        KeySpec("a", "a", action = KeyAction.Tap(65), tone = KeyTone.LETTER),
        KeySpec("s", "s", action = KeyAction.Tap(83), tone = KeyTone.LETTER),
        KeySpec("d", "d", action = KeyAction.Tap(68), tone = KeyTone.LETTER),
        KeySpec("f", "f", action = KeyAction.Tap(70), tone = KeyTone.LETTER),
        KeySpec("g", "g", action = KeyAction.Tap(71), tone = KeyTone.LETTER),
        KeySpec("h", "h", action = KeyAction.Tap(72), tone = KeyTone.LETTER),
        KeySpec("j", "j", action = KeyAction.Tap(74), tone = KeyTone.LETTER),
        KeySpec("k", "k", action = KeyAction.Tap(75), tone = KeyTone.LETTER),
        KeySpec("l", "l", action = KeyAction.Tap(76), tone = KeyTone.LETTER),
        KeySpec("semicolon", ";", action = KeyAction.Tap(VkSemicolon)),
        KeySpec("quote", "'", action = KeyAction.Tap(VkQuote)),
        KeySpec("enter", "Enter", weight = 2.25f, action = KeyAction.Tap(VkEnter), tone = KeyTone.ACCENT),
    )
    val lowerRow = listOf(
        KeySpec("shift", "Shift", weight = 1.5f, action = KeyAction.Modifier(VkShift), tone = KeyTone.MOD),
        KeySpec("z", "z", action = KeyAction.Tap(90), tone = KeyTone.LETTER),
        KeySpec("x", "x", action = KeyAction.Tap(88), tone = KeyTone.LETTER),
        KeySpec("c", "c", action = KeyAction.Tap(67), tone = KeyTone.LETTER),
        KeySpec("v", "v", action = KeyAction.Tap(86), tone = KeyTone.LETTER),
        KeySpec("b", "b", action = KeyAction.Tap(66), tone = KeyTone.LETTER),
        KeySpec("n", "n", action = KeyAction.Tap(78), tone = KeyTone.LETTER),
        KeySpec("m", "m", action = KeyAction.Tap(77), tone = KeyTone.LETTER),
        KeySpec("comma", ",", action = KeyAction.Tap(VkComma)),
        KeySpec("period", ".", action = KeyAction.Tap(VkPeriod)),
        KeySpec("slash", "/", action = KeyAction.Tap(VkSlash)),
        KeySpec("del", "Del", action = KeyAction.Repeat(VkDelete), tone = KeyTone.MOD),
    )
    val modifierRow = listOf(
        KeySpec("fn", "Fn", weight = 1.25f, action = KeyAction.Fn, tone = KeyTone.MOD),
        KeySpec("ctrl", "Ctrl", weight = 1.5f, action = KeyAction.Modifier(VkCtrl), tone = KeyTone.MOD),
        KeySpec("alt", "Alt", weight = 1.25f, action = KeyAction.Modifier(VkAlt), tone = KeyTone.MOD),
        KeySpec("win", "Win", action = KeyAction.Modifier(VkWin), tone = KeyTone.MOD),
        KeySpec("space", "空格", weight = 4f, action = KeyAction.Tap(VkSpace), tone = KeyTone.SPACE),
        KeySpec("lang", "中/英", weight = 1.5f, action = KeyAction.Language, tone = KeyTone.LANG),
        KeySpec("alt_r", "Alt", action = KeyAction.Modifier(VkAlt), tone = KeyTone.MOD),
        KeySpec("ctrl_r", "Ctrl", action = KeyAction.Modifier(VkCtrl), tone = KeyTone.MOD),
    )
    return listOf(numberRow, qwertyRow, homeRow, lowerRow, modifierRow)
}
