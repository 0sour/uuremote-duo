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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sour.duoremote.data.DuoSettings
import com.sour.duoremote.session.SessionController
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

/** Luma keycap / utility palette, matching 原型/串流页/自制键盘-v3.html (style A). */
private object KeyColors {
    val NormalTop = Color(0xFF232B36)
    val NormalBottom = Color(0xFF1B222C)
    val Border = Color(0xFF34404D)
    val Text = Color(0xFFDCE6F0)
    val Sub = Color(0x85A7B3C2)
    val EscBorder = Color(0x75FFC46B)
    val EscText = Color(0xFFFFD89B)
    val PressedTop = Color(0xFF183C51)
    val PressedBottom = Color(0xFF163547)
}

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
            NubDock(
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
            pressed -> KeyColors.PressedTop
            fnActive -> Color(0xFF3B3524)
            active -> Color(0xFF1B3A4A)
            spec.tone == KeyTone.ACCENT -> Color(0xFF203A4A)
            spec.tone == KeyTone.LANG -> Color(0xFF1B3342)
            else -> KeyColors.NormalTop
        },
        animationSpec = tween(70),
        label = "ck-top",
    )
    val bgBottom by animateColorAsState(
        targetValue = when {
            pressed -> KeyColors.PressedBottom
            fnActive -> Color(0xFF2E2A1E)
            active -> Color(0xFF142E3B)
            spec.tone == KeyTone.ACCENT -> Color(0xFF162C3A)
            spec.tone == KeyTone.LANG -> Color(0xFF142A37)
            else -> KeyColors.NormalBottom
        },
        animationSpec = tween(70),
        label = "ck-bottom",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            pressed -> LumaColors.FocusRing
            fnActive -> LumaColors.Warning
            active -> LumaColors.Accent
            spec.tone == KeyTone.ESC -> KeyColors.EscBorder
            spec.tone == KeyTone.ACCENT -> LumaColors.Accent.copy(alpha = 0.55f)
            spec.tone == KeyTone.LANG -> LumaColors.Accent.copy(alpha = 0.42f)
            else -> KeyColors.Border
        },
        animationSpec = tween(70),
        label = "ck-border",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            pressed -> Color.White
            fnActive -> LumaColors.Warning
            active -> LumaColors.Accent
            spec.tone == KeyTone.ESC -> KeyColors.EscText
            spec.tone == KeyTone.ACCENT || spec.tone == KeyTone.LANG -> LumaColors.Accent
            spec.tone == KeyTone.MOD || spec.tone == KeyTone.SPACE -> LumaColors.Secondary
            else -> KeyColors.Text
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
                color = if (pressed) Color.White.copy(alpha = 0.82f) else KeyColors.Sub,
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
private fun NubDock(
    ui: StreamingUiState,
    session: SessionController,
    settings: DuoSettings,
    feedback: KeyboardFeedback,
    modifier: Modifier = Modifier,
) {
    var nubActive by remember { mutableStateOf(false) }
    var nubVector by remember { mutableStateOf(Offset.Zero) }
    var capOffset by remember { mutableStateOf(Offset.Zero) }
    val capAnimated by animateOffsetAsState(
        targetValue = capOffset,
        animationSpec = if (nubActive) {
            tween(30)
        } else {
            spring(dampingRatio = 0.5f, stiffness = 520f)
        },
        label = "nub-cap",
    )
    val hapticEnabled = settings.hapticFeedback
    val soundEnabled = settings.soundFeedback
    val sensitivity = settings.touchpadSensitivity
    val shape = RoundedCornerShape(6.dp)

    LaunchedEffect(nubActive) {
        if (!nubActive) return@LaunchedEffect
        var lastFrame = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (lastFrame != 0L) {
                    val dt = ((now - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                    val v = nubVector
                    if (v != Offset.Zero) {
                        ui.cursorX = (ui.cursorX + v.x * dt).coerceIn(0f, 1f)
                        ui.cursorY = (ui.cursorY + v.y * dt).coerceIn(0f, 1f)
                        session.mouseAbsolute(ui.cursorX, ui.cursorY)
                    }
                }
                lastFrame = now
            }
        }
    }

    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF202832), Color(0xFF171D25))))
            .border(2.dp, KeyColors.Border, shape)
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
                    .background(if (nubActive) LumaColors.Accent else LumaColors.Tertiary),
            )
            Text(
                text = "鼠标 小红点",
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
                .pointerInput(sensitivity) {
                    val deadZone = 4.dp.toPx()
                    val maxRadius = 28.dp.toPx()
                    val maxCap = 10.dp.toPx()
                    val maxNormPerSec = 0.85f * sensitivity
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        first.consume()
                        val primary = first.id
                        val origin = first.position
                        val downAt = SystemClock.uptimeMillis()
                        val positions = mutableMapOf<PointerId, Offset>(primary to first.position)
                        var moved = 0f
                        var everScrolled = false
                        var scrollMode = false
                        var completed = false
                        nubActive = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { change ->
                                    if (change.pressed && !change.previousPressed) {
                                        positions[change.id] = change.position
                                        change.consume()
                                        if (positions.size >= 2 && !scrollMode) {
                                            scrollMode = true
                                            everScrolled = true
                                            nubVector = Offset.Zero
                                            capOffset = Offset.Zero
                                        }
                                    }
                                }
                                var scrollDy = 0f
                                event.changes.forEach { change ->
                                    val previous = positions[change.id] ?: return@forEach
                                    if (change.pressed) {
                                        val delta = change.position - previous
                                        positions[change.id] = change.position
                                        if (scrollMode) {
                                            scrollDy += delta.y
                                        } else if (change.id == primary) {
                                            val offset = change.position - origin
                                            val distance = offset.getDistance()
                                            moved = maxOf(moved, distance)
                                            if (distance > deadZone) {
                                                val direction = offset / distance
                                                val factor = (
                                                    (distance - deadZone) /
                                                        (maxRadius - deadZone).coerceAtLeast(1f)
                                                    ).coerceIn(0f, 1f)
                                                nubVector = direction * (maxNormPerSec * factor.pow(1.35f))
                                                val visual = (distance.coerceAtMost(maxRadius) / maxRadius) * maxCap
                                                capOffset = direction * visual
                                            } else {
                                                nubVector = Offset.Zero
                                                capOffset = offset * (maxCap / maxRadius)
                                            }
                                        }
                                        change.consume()
                                    }
                                }
                                if (scrollMode && scrollDy != 0f) {
                                    val avgDy = scrollDy / positions.size.coerceAtLeast(1)
                                    session.scroll(0, (avgDy * 2f).roundToInt())
                                }
                                event.changes.forEach { change ->
                                    if (!change.pressed) positions.remove(change.id)
                                }
                                val primaryChange = event.changes.firstOrNull { it.id == primary }
                                if (primaryChange == null || !primaryChange.pressed) {
                                    completed = true
                                    break
                                }
                                if (scrollMode && positions.size < 2) {
                                    scrollMode = false
                                    nubVector = Offset.Zero
                                    capOffset = Offset.Zero
                                }
                            }
                        } finally {
                            val duration = SystemClock.uptimeMillis() - downAt
                            nubActive = false
                            nubVector = Offset.Zero
                            capOffset = Offset.Zero
                            if (
                                completed && !everScrolled &&
                                moved <= viewConfiguration.touchSlop && duration < 320L
                            ) {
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
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF33404E), Color(0xFF1A212A), Color(0xFF10151B)),
                            center = Offset(22f, 16f),
                            radius = 50f,
                        ),
                    )
                    .border(2.dp, Color(0xFF3C4B5C), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            translationX = capAnimated.x
                            translationY = capAnimated.y
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFF8FE2FF), Color(0xFF4CB8E8), Color(0xFF1E79A6)),
                                center = Offset(7f, 5f),
                                radius = 18f,
                            ),
                        )
                        .border(
                            1.5.dp,
                            if (nubActive) LumaColors.FocusRing else Color(0xFFC9F0FF),
                            CircleShape,
                        ),
                )
            }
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
            .border(1.dp, if (pressed) LumaColors.FocusRing else LumaColors.Outline, shape)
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
            color = if (pressed) Color.White else LumaColors.Secondary,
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
